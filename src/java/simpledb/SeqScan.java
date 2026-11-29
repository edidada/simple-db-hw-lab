package simpledb;

import java.util.*;

public class SeqScan implements OpIterator {

    private static final long serialVersionUID = 1L;

    private final TransactionId tid;
    private int tableId;
    private String tableAlias;
    private DbFileIterator iterator;

    public SeqScan(TransactionId tid, int tableid, String tableAlias) {
        this.tid = tid;
        this.tableId = tableid;
        this.tableAlias = tableAlias;
        this.iterator = null;
    }

    public String getTableName() {
        return Database.getCatalog().getTableName(tableId);
    }

    public String getAlias() {
        return tableAlias;
    }

    public void reset(int tableid, String tableAlias) {
        this.tableId = tableid;
        this.tableAlias = tableAlias;
    }

    public SeqScan(TransactionId tid, int tableId) {
        this(tid, tableId, Database.getCatalog().getTableName(tableId));
    }

    public void open() throws DbException, TransactionAbortedException {
        iterator = Database.getCatalog().getDatabaseFile(tableId).iterator(tid);
        iterator.open();
    }

    public TupleDesc getTupleDesc() {
        TupleDesc base = Database.getCatalog().getTupleDesc(tableId);
        int n = base.numFields();
        Type[] types = new Type[n];
        String[] names = new String[n];
        for (int i = 0; i < n; i++) {
            types[i] = base.getFieldType(i);
            names[i] = tableAlias + "." + base.getFieldName(i);
        }
        return new TupleDesc(types, names);
    }

    public boolean hasNext() throws TransactionAbortedException, DbException {
        if (iterator == null) {
            return false;
        }
        return iterator.hasNext();
    }

    public Tuple next() throws NoSuchElementException, TransactionAbortedException, DbException {
        if (iterator == null) {
            throw new NoSuchElementException("seq scan not open");
        }
        return iterator.next();
    }

    public void close() {
        if (iterator != null) {
            iterator.close();
            iterator = null;
        }
    }

    public void rewind() throws DbException, NoSuchElementException, TransactionAbortedException {
        if (iterator != null) {
            iterator.rewind();
        }
    }
}
