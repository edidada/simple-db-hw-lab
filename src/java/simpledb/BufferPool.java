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
    /** pages written by each live transaction, used to refresh before images on commit */
    private final Map<TransactionId, Set<PageId>> touched = new HashMap<TransactionId, Set<PageId>>();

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

    /** Per-page read/write locking with blocking acquisition and wait-for-graph
        deadlock detection. Only a transaction that would close a cycle is aborted,
        so ordinary queuing behind a hot page never causes a spurious rollback. */
    private static class LockManager {
        private final Map<PageId, Set<TransactionId>> readers = new HashMap<PageId, Set<TransactionId>>();
        private final Map<PageId, TransactionId> writers = new HashMap<PageId, TransactionId>();
        /** page each transaction is currently blocked on */
        private final Map<TransactionId, PageId> waitingFor = new HashMap<TransactionId, PageId>();
        /** birth order of transactions; the older transaction always wins a conflict */
        private final Map<TransactionId, Long> birth = new HashMap<TransactionId, Long>();
        private long clock = 0;

        private long birthOf(TransactionId tid) {
            Long b = birth.get(tid);
            if (b == null) {
                b = ++clock;
                birth.put(tid, b);
            }
            return b;
        }

        synchronized boolean holdsLock(TransactionId tid, PageId pid) {
            TransactionId w = writers.get(pid);
            if (w != null && w.equals(tid)) {
                return true;
            }
            Set<TransactionId> r = readers.get(pid);
            return r != null && r.contains(tid);
        }

        /** whether some transaction currently holds the page for writing, i.e. it
            may be restructuring the page's on-disk layout right now */
        synchronized boolean isWriteLocked(PageId pid) {
            return writers.get(pid) != null;
        }

        /** Every transaction currently holding the page in any mode. */
        private void holdersOf(PageId pid, Collection<TransactionId> out) {
            TransactionId w = writers.get(pid);
            if (w != null) {
                out.add(w);
            }
            Set<TransactionId> r = readers.get(pid);
            if (r != null) {
                out.addAll(r);
            }
        }

        /** wait-die: a younger requester aborts, an older requester waits, so the
            wait-for graph can never contain a cycle and the oldest transaction always
            makes progress instead of every waiter dying together. */
        private boolean youngerThanAnyHolder(TransactionId tid, PageId pid) {
            long me = birthOf(tid);
            List<TransactionId> holders = new ArrayList<TransactionId>();
            holdersOf(pid, holders);
            for (TransactionId h : holders) {
                if (h.equals(tid)) {
                    continue;
                }
                if (birthOf(h) < me) {
                    return true;
                }
            }
            return false;
        }

        synchronized void acquire(TransactionId tid, PageId pid, Permissions perm)
                throws TransactionAbortedException {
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
                        waitingFor.remove(tid);
                        return;
                    }
                } else {
                    TransactionId w = writers.get(pid);
                    if (w != null && w.equals(tid)) {
                        waitingFor.remove(tid);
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
                        waitingFor.remove(tid);
                        return;
                    }
                }
                if (youngerThanAnyHolder(tid, pid)) {
                    waitingFor.remove(tid);
                    throw new TransactionAbortedException();
                }
                waitingFor.put(tid, pid);
                try {
                    this.wait(LOCK_TIMEOUT_MS / 4);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    waitingFor.remove(tid);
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
            waitingFor.remove(tid);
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
            waitingFor.remove(tid);
            birth.remove(tid);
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
        Set<PageId> pagesTouched;
        synchronized (this) {
            pagesTouched = touched.remove(tid);
        }
        if (pagesTouched == null) {
            pagesTouched = new HashSet<PageId>();
        }
        // pick up pages that are still dirty for this transaction
        for (PageId pid : new ArrayList<PageId>(pages.keySet())) {
            Page page = pages.get(pid);
            if (page != null && page.isDirty() != null && page.isDirty().equals(tid)) {
                pagesTouched.add(pid);
            }
        }
        if (commit) {
            flushPages(tid);
            // the committed state becomes the new before image, so a later
            // abort can never undo an update that was already committed
            for (PageId pid : pagesTouched) {
                Page page = pages.get(pid);
                if (page != null) {
                    page.setBeforeImage();
                }
            }
        } else {
            // roll back: drop the pages this transaction dirtied so that the
            // next reader reloads the previous on-disk image
            for (PageId pid : new ArrayList<PageId>(pagesTouched)) {
                pages.remove(pid);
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
            recordTouched(tid, page.getId());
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
            recordTouched(tid, page.getId());
        }
    }

    /** Remember that this transaction has written the given page, so that its
        before image can be refreshed when the transaction commits. */
    private void recordTouched(TransactionId tid, PageId pid) {
        synchronized (this) {
            Set<PageId> s = touched.get(tid);
            if (s == null) {
                s = Collections.synchronizedSet(new HashSet<PageId>());
                touched.put(tid, s);
            }
            s.add(pid);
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

    /** Pages that a structural operation is mutating in memory right now: a
        B+ tree split or merge touches several pages before it reports them back
        to the buffer pool, and an eviction in that window would leave a detached
        copy whose edits are silently lost. */
    private final Set<PageId> pinned = Collections.synchronizedSet(new HashSet<PageId>());

    /** Keep a page resident until the operation that pinned it finishes. */
    public void pinPage(PageId pid) {
        pinned.add(pid);
    }

    /** Release the pages pinned by a finished operation. */
    public void unpinPages(Collection<PageId> pids) {
        pinned.removeAll(pids);
    }

    private boolean isPinned(PageId pid) {
        return pinned.contains(pid);
    }

    private synchronized void flushPage(PageId pid) throws IOException {
        Page page = pages.get(pid);
        if (page == null) {
            return;
        }
        TransactionId dirtier = page.isDirty();
        if (dirtier != null) {
            recordTouched(dirtier, pid);
            // write-ahead logging: the before/after images must reach stable
            // storage before the page itself does
            Database.getLogFile().logWrite(dirtier, page.getBeforeImage(), page);
            Database.getLogFile().force();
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
        PageId cleanFree = null;   // clean and not being written: the ideal victim
        PageId cleanLocked = null; // clean but write locked, still evictable
        PageId flushable = null;   // dirty but nobody is writing it: flush, then drop
        PageId lastResort = null;  // dirty and pinned by an in-flight tree operation
        for (PageId pid : pages.keySet()) {
            Page page = pages.get(pid);
            boolean writeLocked = lockManager.isWriteLocked(pid);
            boolean inTreeOp = isPinned(pid);
            boolean busy = writeLocked || inTreeOp;
            if (page.isDirty() == null) {
                if (!busy) {
                    cleanFree = pid;
                    break;
                }
                if (cleanLocked == null) {
                    cleanLocked = pid;
                }
            } else if (!writeLocked && !inTreeOp) {
                if (flushable == null) {
                    flushable = pid;
                }
            } else if (inTreeOp && lastResort == null) {
                lastResort = pid;
            }
        }
        if (cleanFree != null) {
            pages.remove(cleanFree);
            return;
        }
        if (cleanLocked != null) {
            pages.remove(cleanLocked);
            return;
        }
        if (flushable != null) {
            // a page that is still dirty but no longer under modification can be
            // written through and dropped, so a batch of dirty pages never starves
            // the pool; a page being restructured is write locked and never lands here
            flushAndDrop(flushable);
            return;
        }
        if (lastResort != null) {
            // a B+ tree transaction bigger than the whole pool: write one of its own
            // in-flight pages through and release the slot, otherwise that operation
            // dead-ends on the very pages it is entitled to keep
            flushAndDrop(lastResort);
            return;
        }
        throw new DbException("all pages in the buffer pool are dirty");
    }

    private void flushAndDrop(PageId pid) throws DbException {
        try {
            flushPage(pid);
        } catch (IOException e) {
            throw new DbException("could not flush page " + pid + " during eviction: " + e.getMessage());
        }
        pages.remove(pid);
    }
}
