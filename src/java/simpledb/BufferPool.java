package simpledb;

import java.io.*;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

public class BufferPool {
    private static final int DEFAULT_PAGE_SIZE = 4096;

    private static int pageSize = DEFAULT_PAGE_SIZE;

    public static final int DEFAULT_PAGES = 50;

    private final ConcurrentHashMap<PageId, Page> pages;
    private final int numPages;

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

    public Page getPage(TransactionId tid, PageId pid, Permissions perm)
            throws TransactionAbortedException, DbException {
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
    }

    public void transactionComplete(TransactionId tid) throws IOException {
    }

    public boolean holdsLock(TransactionId tid, PageId p) {
        return false;
    }

    public void transactionComplete(TransactionId tid, boolean commit) throws IOException {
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
            if (page.isDirty() == tid) {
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
