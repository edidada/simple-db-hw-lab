package simpledb;

import java.io.Serializable;

public class JoinPredicate implements Serializable {

    private static final long serialVersionUID = 1L;

    private final int field1;
    private final Predicate.Op op;
    private final int field2;

    public JoinPredicate(int field1, Predicate.Op op, int field2) {
        this.field1 = field1;
        this.op = op;
        this.field2 = field2;
    }

    public boolean filter(Tuple t1, Tuple t2) {
        return t1.getField(field1).compare(op, t2.getField(field2));
    }

    public int getField1() {
        return field1;
    }

    public int getField2() {
        return field2;
    }

    public Predicate.Op getOperator() {
        return op;
    }
}
