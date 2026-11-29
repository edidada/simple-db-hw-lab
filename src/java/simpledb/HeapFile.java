package simpledb;

import java.io.*;
import java.util.*;

public class HeapFile implements DbFile {

    private final File file;
    private final TupleDesc td;
    private final int tableId;

    public HeapFile(File f, TupleDesc td) {
        this.file = f;
        this.td = td;
        this.tableId = f.getAbsoluteFile().hashCode();
    }

    public File getFile() {
        return file;
    }

    public int getId() {
        return tableId;
    }

    public TupleDesc getTupleDesc() {
        return td;
    }

    public Page readPage(PageId pid) {
        int pgNo = pid.getPageNumber();
        int tableId = pid.getTableId();
        if (tableId != this.tableId || pgNo < 0) {
            throw new IllegalArgumentException("page not in this heap file: " + pid);
        }
        RandomAccessFile raf = null;
        try {
            raf = new RandomAccessFile(file, "r");
            long offset = (long) pgNo * BufferPool.getPageSize();
            if (offset + BufferPool.getPageSize() > raf.length()) {
                throw new IllegalArgumentException("page not exist: " + pid);
            }
            byte[] data = new byte[BufferPool.getPageSize()];
            raf.seek(offset);
            raf.readFully(data);
            return new HeapPage(new HeapPageId(tableId, pgNo), data);
        } catch (IOException e) {
            throw new IllegalArgumentException("failed to read page " + pid, e);
        } finally {
            try {
                if (raf != null) {
                    raf.close();
                }
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
    }

    public void writePage(Page page) throws IOException {
        PageId pid = page.getId();
        if (pid.getTableId() != tableId) {
            throw new IOException("page does not belong to this file");
        }
        RandomAccessFile raf = new RandomAccessFile(file, "rw");
        try {
            long offset = (long) pid.getPageNumber() * BufferPool.getPageSize();
            raf.seek(offset);
            raf.write(page.getPageData());
        } finally {
            raf.close();
        }
    }

    public int numPages() {
        return (int) (file.length() / BufferPool.getPageSize());
    }

    public ArrayList<Page> insertTuple(TransactionId tid, Tuple t)
            throws DbException, IOException, TransactionAbortedException {
        for (int i = 0; i < numPages(); i++) {
            HeapPage page = (HeapPage) Database.getBufferPool().getPage(tid,
                    new HeapPageId(tableId, i), Permissions.READ_WRITE);
            if (page.getNumEmptySlots() > 0) {
                page.insertTuple(t);
                page.markDirty(true, tid);
                ArrayList<Page> result = new ArrayList<Page>();
                result.add(page);
                return result;
            }
        }
        int newPgNo = numPages();
        RandomAccessFile raf = new RandomAccessFile(file, "rw");
        try {
            raf.seek((long) newPgNo * BufferPool.getPageSize());
            raf.write(HeapPage.createEmptyPageData());
        } finally {
            raf.close();
        }
        HeapPage page = (HeapPage) Database.getBufferPool().getPage(tid,
                new HeapPageId(tableId, newPgNo), Permissions.READ_WRITE);
        page.insertTuple(t);
        page.markDirty(true, tid);
        ArrayList<Page> result = new ArrayList<Page>();
        result.add(page);
        return result;
    }

    public ArrayList<Page> deleteTuple(TransactionId tid, Tuple t)
            throws DbException, TransactionAbortedException {
        RecordId rid = t.getRecordId();
        if (rid == null || rid.getPageId().getTableId() != tableId) {
            throw new DbException("tuple does not belong to this table");
        }
        HeapPage page = (HeapPage) Database.getBufferPool().getPage(tid,
                rid.getPageId(), Permissions.READ_WRITE);
        page.deleteTuple(t);
        page.markDirty(true, tid);
        ArrayList<Page> result = new ArrayList<Page>();
        result.add(page);
        return result;
    }

    public DbFileIterator iterator(TransactionId tid) {
        return new HeapFileIterator(tid);
    }

    private class HeapFileIterator extends AbstractDbFileIterator {

        private final TransactionId tid;
        private int nextPageNo = 0;
        private Iterator<Tuple> tupleIterator = null;
        private Page currentPage = null;
        private boolean opened = false;

        HeapFileIterator(TransactionId tid) {
            this.tid = tid;
        }

        protected Tuple readNext() throws DbException, TransactionAbortedException {
            if (!opened) {
                return null;
            }
            while (true) {
                if (tupleIterator != null && tupleIterator.hasNext()) {
                    return tupleIterator.next();
                }
                if (nextPageNo >= numPages()) {
                    return null;
                }
                currentPage = Database.getBufferPool().getPage(tid,
                        new HeapPageId(tableId, nextPageNo), Permissions.READ_ONLY);
                nextPageNo++;
                tupleIterator = ((HeapPage) currentPage).iterator();
            }
        }

        public void open() throws DbException, TransactionAbortedException {
            opened = true;
            nextPageNo = 0;
            tupleIterator = null;
            currentPage = null;
        }

        public void rewind() throws DbException, TransactionAbortedException {
            close();
            open();
        }

        public void close() {
            super.close();
            opened = false;
            tupleIterator = null;
            currentPage = null;
            nextPageNo = 0;
        }
    }
}
