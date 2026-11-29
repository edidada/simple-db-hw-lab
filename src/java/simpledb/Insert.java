package simpledb;

import java.util.*;

public class Insert extends Operator {

    private static final long serialVersionUID = 1L;

    private final TransactionId tid;
    private OpIterator child;
    private final int tableId;

    public Insert(TransactionId t, OpIterator child, int tableId) {
        this.tid = t;
        this.child = child;
        this.tableId = tableId;
    }

    public TupleDesc getTupleDesc() {
        return new TupleDesc(new Type[] { Type.INT_TYPE }, new String[] { null });
    }

    public void open() throws DbException, TransactionAbortedException {
        super.open();
        child.open();
    }

    public void close() {
        super.close();
        child.close();
    }

    public void rewind() throws DbException, TransactionAbortedException {
        child.rewind();
    }

    protected Tuple fetchNext() throws TransactionAbortedException, DbException {
        if (!child.hasNext()) {
            return null;
        }
        Tuple t = child.next();
        try {
            Database.getBufferPool().insertTuple(tid, tableId, t);
        } catch (java.io.IOException e) {
            throw new DbException("insert failed: " + e.getMessage());
        }
        Tuple result = new Tuple(getTupleDesc());
        result.setField(0, new IntField(1));
        return result;
    }

    @Override
    public OpIterator[] getChildren() {
        return new OpIterator[] { child };
    }

    @Override
    public void setChildren(OpIterator[] children) {
        this.child = children[0];
    }
}
