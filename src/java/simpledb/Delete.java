package simpledb;

import java.util.*;

public class Delete extends Operator {

    private static final long serialVersionUID = 1L;

    private final TransactionId tid;
    private OpIterator child;
    private int deleteCount = 0;
    private boolean drained = false;

    public Delete(TransactionId t, OpIterator child) {
        this.tid = t;
        this.child = child;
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
        drained = false;
        deleteCount = 0;
    }

    public void rewind() throws DbException, TransactionAbortedException {
        child.rewind();
        drained = false;
        deleteCount = 0;
    }

    protected Tuple fetchNext() throws TransactionAbortedException, DbException {
        if (drained) {
            return null;
        }
        drained = true;
        deleteCount = 0;
        try {
            while (child.hasNext()) {
                Tuple t = child.next();
                Database.getBufferPool().deleteTuple(tid, t);
                deleteCount++;
            }
        } catch (java.io.IOException e) {
            throw new DbException("delete failed: " + e.getMessage());
        }
        Tuple result = new Tuple(getTupleDesc());
        result.setField(0, new IntField(deleteCount));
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
