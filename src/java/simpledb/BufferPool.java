package simpledb;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BufferPool {
    private static final int DEFAULT_PAGE_SIZE = 4096;

    private static int pageSize = DEFAULT_PAGE_SIZE;

    public static final int DEFAULT_PAGES = 50;

    /** Time a transaction waits before its request is considered a deadlock */
    private static final long LOCK_TIMEOUT_MS = 2000;

    private final ConcurrentHashMap<PageId, Page> pages;
    private final int numPages;
    private final LockManager lockManager = new LockManager();

    public BufferPool(int numPages) {
        this.numPages = numPages;
        this.pages = new ConcurrentHashMap<PageId, Page>();
    }

    public static int getPageSize() {
        return pageSize;
    }

    public static void setPageSize(int pageSize) {
        BufferPool.pageSize = pageSize;
    }

    public static void resetPageSize() {
        BufferPool.pageSize = DEFAULT_PAGE_SIZE;
    }

    /** Per-page read/write locking with blocking acquisition and deadlock abort. */
    private static class LockManager {
        private final Map<PageId, Set<TransactionId>> readers = new HashMap<PageId, Set<TransactionId>>();
        private final Map<PageId, TransactionId> writers = new HashMap<PageId, TransactionId>();

        synchronized boolean holdsLock(TransactionId tid, PageId pid) {
            TransactionId w = writers.get(pid);
            if (w != null && w.equals(tid)) {
                return true;
            }
            Set<TransactionId> r = readers.get(pid);
            return r != null && r.contains(tid);
        }

        synchronized void acquire(TransactionId tid, PageId pid, Permissions perm)
                throws TransactionAbortedException {
            long deadline = System.currentTimeMillis() + LOCK_TIMEOUT_MS;
            while (true) {
                if (perm == Permissions.READ_ONLY) {
                    TransactionId w = writers.get(pid);
                    if (w == null || w.equals(tid)) {
                        Set<TransactionId> r = readers.get(pid);
                        if (r == null) {
                            r = new HashSet<TransactionId>();
                            readers.put(pid, r);
                        }
                        r.add(tid);
                        return;
                    }
                } else {
                    TransactionId w = writers.get(pid);
                    if (w != null && w.equals(tid)) {
                        return;
                    }
                    Set<TransactionId> r = readers.get(pid);
                    boolean onlyMe = (w == null || w.equals(tid))
                            && (r == null || r.isEmpty() || (r.size() == 1 && r.contains(tid)));
                    if (onlyMe) {
                        writers.put(pid, tid);
                        if (r != null) {
                            r.remove(tid);
                            if (r.isEmpty()) {
                                readers.remove(pid);
                            }
                        }
                        return;
                    }
                }
                long now = System.currentTimeMillis();
                if (now >= deadline) {
                    throw new TransactionAbortedException();
                }
                try {
                    this.wait(deadline - now);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new TransactionAbortedException();
                }
            }
        }

        synchronized void release(TransactionId tid, PageId pid) {
            TransactionId w = writers.get(pid);
            if (w != null && w.equals(tid)) {
                writers.remove(pid);
            }
            Set<TransactionId> r = readers.get(pid);
            if (r != null) {
                r.remove(tid);
                if (r.isEmpty()) {
                    readers.remove(pid);
                }
            }
            notifyAll();
        }

        synchronized void releaseAll(TransactionId tid) {
            List<PageId> owned = new ArrayList<PageId>();
            for (Map.Entry<PageId, TransactionId> e : writers.entrySet()) {
                if (e.getValue().equals(tid)) {
                    owned.add(e.getKey());
                }
            }
            for (PageId pid : owned) {
                writers.remove(pid);
            }
            for (Map.Entry<PageId, Set<TransactionId>> e : readers.entrySet()) {
                e.getValue().remove(tid);
            }
            for (Iterator<Map.Entry<PageId, Set<TransactionId>>> it = readers.entrySet().iterator(); it.hasNext();) {
                if (it.next().getValue().isEmpty()) {
                    it.remove();
                }
            }
            notifyAll();
        }
    }

    public Page getPage(TransactionId tid, PageId pid, Permissions perm)
            throws TransactionAbortedException, DbException {
        lockManager.acquire(tid, pid, perm);
        Page page = pages.get(pid);
        if (page != null) {
            return page;
        }
        synchronized (this) {
            page = pages.get(pid);
            if (page != null) {
                return page;
            }
            if (pages.size() >= numPages) {
                evictPage();
            }
            DbFile file = Database.getCatalog().getDatabaseFile(pid.getTableId());
            page = file.readPage(pid);
            pages.put(pid, page);
            return page;
        }
    }

    public void releasePage(TransactionId tid, PageId pid) {
        lockManager.release(tid, pid);
    }

    public void transactionComplete(TransactionId tid) throws IOException {
        transactionComplete(tid, true);
    }

    public boolean holdsLock(TransactionId tid, PageId p) {
        return lockManager.holdsLock(tid, p);
    }

    public void transactionComplete(TransactionId tid, boolean commit) throws IOException {
        if (commit) {
            flushPages(tid);
        } else {
            // roll back: drop the pages this transaction dirtied so that the
            // next reader reloads the previous on-disk image
            for (PageId pid : new ArrayList<PageId>(pages.keySet())) {
                Page page = pages.get(pid);
                if (page != null && page.isDirty() != null && page.isDirty().equals(tid)) {
                    pages.remove(pid);
                }
            }
        }
        lockManager.releaseAll(tid);
    }

    public void insertTuple(TransactionId tid, int tableId, Tuple t)
            throws DbException, IOException, TransactionAbortedException {
        DbFile file = Database.getCatalog().getDatabaseFile(tableId);
        ArrayList<Page> affected = file.insertTuple(tid, t);
        for (Page page : affected) {
            page.markDirty(true, tid);
            pages.put(page.getId(), page);
        }
    }

    public void deleteTuple(TransactionId tid, Tuple t)
            throws DbException, IOException, TransactionAbortedException {
        PageId pid = t.getRecordId().getPageId();
        DbFile file = Database.getCatalog().getDatabaseFile(pid.getTableId());
        ArrayList<Page> affected = file.deleteTuple(tid, t);
        for (Page page : affected) {
            page.markDirty(true, tid);
            pages.put(page.getId(), page);
        }
    }

    public synchronized void flushAllPages() throws IOException {
        for (PageId pid : pages.keySet()) {
            flushPage(pid);
        }
    }

    public synchronized void discardPage(PageId pid) {
        pages.remove(pid);
    }

    private synchronized void flushPage(PageId pid) throws IOException {
        Page page = pages.get(pid);
        if (page == null) {
            return;
        }
        if (page.isDirty() != null) {
            Database.getCatalog().getDatabaseFile(pid.getTableId()).writePage(page);
            page.markDirty(false, null);
        }
    }

    public synchronized void flushPages(TransactionId tid) throws IOException {
        for (PageId pid : pages.keySet()) {
            Page page = pages.get(pid);
            if (page.isDirty() != null && page.isDirty().equals(tid)) {
                flushPage(pid);
            }
        }
    }

    private synchronized void evictPage() throws DbException {
        for (PageId pid : pages.keySet()) {
            Page page = pages.get(pid);
            if (page.isDirty() == null) {
                pages.remove(pid);
                return;
            }
        }
        throw new DbException("all pages in the buffer pool are dirty");
    }
}
