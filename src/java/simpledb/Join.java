package simpledb;

import java.util.*;

public class Join extends Operator {

    private static final long serialVersionUID = 1L;

    private final JoinPredicate joinPredicate;
    private final OpIterator child1;
    private final OpIterator child2;
    private Tuple currentLeft = null;

    public Join(JoinPredicate p, OpIterator child1, OpIterator child2) {
        this.joinPredicate = p;
        this.child1 = child1;
        this.child2 = child2;
    }

    public JoinPredicate getJoinPredicate() {
        return joinPredicate;
    }

    public String getJoinField1Name() {
        return child1.getTupleDesc().getFieldName(joinPredicate.getField1());
    }

    public String getJoinField2Name() {
        return child2.getTupleDesc().getFieldName(joinPredicate.getField2());
    }

    public TupleDesc getTupleDesc() {
        return TupleDesc.merge(child1.getTupleDesc(), child2.getTupleDesc());
    }

    public void open() throws DbException, NoSuchElementException, TransactionAbortedException {
        super.open();
        child1.open();
        child2.open();
        currentLeft = null;
    }

    public void close() {
        super.close();
        child1.close();
        child2.close();
        currentLeft = null;
    }

    public void rewind() throws DbException, TransactionAbortedException {
        child1.rewind();
        child2.rewind();
        currentLeft = null;
    }

    protected Tuple fetchNext() throws TransactionAbortedException, DbException {
        TupleDesc td = getTupleDesc();
        while (true) {
            if (currentLeft == null) {
                if (!child1.hasNext()) {
                    return null;
                }
                currentLeft = child1.next();
                child2.rewind();
            }
            while (child2.hasNext()) {
                Tuple right = child2.next();
                if (joinPredicate.filter(currentLeft, right)) {
                    Tuple joined = new Tuple(td);
                    int n1 = child1.getTupleDesc().numFields();
                    int n2 = child2.getTupleDesc().numFields();
                    for (int i = 0; i < n1; i++) {
                        joined.setField(i, currentLeft.getField(i));
                    }
                    for (int i = 0; i < n2; i++) {
                        joined.setField(n1 + i, right.getField(i));
                    }
                    return joined;
                }
            }
            currentLeft = null;
        }
    }

    @Override
    public OpIterator[] getChildren() {
        return new OpIterator[] { child1, child2 };
    }

    @Override
    public void setChildren(OpIterator[] children) {
        throw new UnsupportedOperationException("Join children are fixed");
    }
}
