package simpledb;

import java.util.*;

public class Delete extends Operator {

    private static final long serialVersionUID = 1L;

    private final TransactionId tid;
    private OpIterator child;

    public Delete(TransactionId t, OpIterator child) {
        this.tid = t;
        this.child = child;
    }

    public TupleDesc getTupleDesc() {
        return child.getTupleDesc();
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
            Database.getBufferPool().deleteTuple(tid, t);
        } catch (java.io.IOException e) {
            throw new DbException("delete failed: " + e.getMessage());
        }
        return t;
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
