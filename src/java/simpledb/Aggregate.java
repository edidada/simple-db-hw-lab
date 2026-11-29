package simpledb;

import java.util.*;

public class Aggregate extends Operator {

    private static final long serialVersionUID = 1L;

    private OpIterator child;
    private final int afield;
    private final int gfield;
    private final Aggregator.Op aop;
    private Aggregator aggregator;
    private OpIterator iterator;
    private TupleDesc td;

    public Aggregate(OpIterator child, int afield, int gfield, Aggregator.Op aop) {
        this.child = child;
        this.afield = afield;
        this.gfield = gfield;
        this.aop = aop;
        TupleDesc childTd = child.getTupleDesc();
        Type aggType = Type.INT_TYPE;
        if (gfield == Aggregator.NO_GROUPING) {
            this.td = new TupleDesc(new Type[] { aggType },
                    new String[] { aop.toString() + "(" + childTd.getFieldName(afield) + ")" });
        } else {
            this.td = new TupleDesc(new Type[] { childTd.getFieldType(gfield), aggType },
                    new String[] { childTd.getFieldName(gfield), aop.toString() + "(" + childTd.getFieldName(afield) + ")" });
        }
    }

    public int groupField() {
        return gfield;
    }

    public String groupFieldName() {
        return gfield == Aggregator.NO_GROUPING ? null : td.getFieldName(0);
    }

    public int aggregateField() {
        return afield;
    }

    public String aggregateFieldName() {
        return td.getFieldName(gfield == Aggregator.NO_GROUPING ? 0 : 1);
    }

    public Aggregator.Op aggregateOp() {
        return aop;
    }

    public static String nameOfAggregatorOp(Aggregator.Op aop) {
        return aop.toString();
    }

    public void open() throws NoSuchElementException, DbException, TransactionAbortedException {
        super.open();
        child.open();
        Type gbfieldtype = gfield == Aggregator.NO_GROUPING ? null : child.getTupleDesc().getFieldType(gfield);
        if (child.getTupleDesc().getFieldType(afield) == Type.INT_TYPE) {
            aggregator = new IntegerAggregator(gfield, gbfieldtype, afield, aop);
        } else {
            aggregator = new StringAggregator(gfield, gbfieldtype, afield, aop);
        }
        while (child.hasNext()) {
            aggregator.mergeTupleIntoGroup(child.next());
        }
        iterator = aggregator.iterator();
        iterator.open();
    }

    protected Tuple fetchNext() throws TransactionAbortedException, DbException {
        if (iterator != null && iterator.hasNext()) {
            return iterator.next();
        }
        return null;
    }

    public void rewind() throws DbException, TransactionAbortedException {
        close();
        open();
    }

    public TupleDesc getTupleDesc() {
        return td;
    }

    public void close() {
        super.close();
        child.close();
        if (iterator != null) {
            iterator.close();
            iterator = null;
        }
        aggregator = null;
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
