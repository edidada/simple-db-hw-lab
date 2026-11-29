package simpledb;

import java.io.Serializable;

public class Predicate implements Serializable {

    private static final long serialVersionUID = 1L;

    public enum Op implements Serializable {
        EQUALS, GREATER_THAN, LESS_THAN, LESS_THAN_OR_EQ, GREATER_THAN_OR_EQ, LIKE, NOT_EQUALS;

        public static Op getOp(int i) {
            return values()[i];
        }

        public String toString() {
            if (this == EQUALS) return "=";
            if (this == GREATER_THAN) return ">";
            if (this == LESS_THAN) return "<";
            if (this == LESS_THAN_OR_EQ) return "<=";
            if (this == GREATER_THAN_OR_EQ) return ">=";
            if (this == LIKE) return "LIKE";
            if (this == NOT_EQUALS) return "<>";
            throw new IllegalStateException("impossible to reach here");
        }
    }

    private final int field;
    private final Op op;
    private final Field operand;

    public Predicate(int field, Op op, Field operand) {
        this.field = field;
        this.op = op;
        this.operand = operand;
    }

    public int getField() {
        return field;
    }

    public Op getOp() {
        return op;
    }

    public Field getOperand() {
        return operand;
    }

    public boolean filter(Tuple t) {
        return t.getField(field).compare(op, operand);
    }

    public String toString() {
        return "field " + field + " " + op.toString() + " " + operand;
    }
}
