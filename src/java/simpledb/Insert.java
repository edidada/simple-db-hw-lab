package simpledb;

import java.util.*;

public class Insert extends Operator {

    private static final long serialVersionUID = 1L;

    private final TransactionId tid;
    private OpIterator child;
    private final int tableId;
    private int insertCount = 0;
    private boolean drained = false;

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
        drained = false;
        insertCount = 0;
    }

    public void rewind() throws DbException, TransactionAbortedException {
        child.rewind();
        drained = false;
        insertCount = 0;
    }

    protected Tuple fetchNext() throws TransactionAbortedException, DbException {
        if (drained) {
            return null;
        }
        drained = true;
        insertCount = 0;
        try {
            while (child.hasNext()) {
                Tuple t = child.next();
                Database.getBufferPool().insertTuple(tid, tableId, t);
                insertCount++;
            }
        } catch (java.io.IOException e) {
            throw new DbException("insert failed: " + e.getMessage());
        }
        Tuple result = new Tuple(getTupleDesc());
        result.setField(0, new IntField(insertCount));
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
