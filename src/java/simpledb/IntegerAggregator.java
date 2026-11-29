package simpledb;

import java.util.*;

public class IntegerAggregator implements Aggregator {

    private static final long serialVersionUID = 1L;

    private static class State {
        long sum = 0;
        int count = 0;
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
    }

    private final int gbfield;
    private final Type gbfieldtype;
    private final int afield;
    private final Op what;
    private final LinkedHashMap<Object, State> groups = new LinkedHashMap<Object, State>();

    public IntegerAggregator(int gbfield, Type gbfieldtype, int afield, Op what) {
        this.gbfield = gbfield;
        this.gbfieldtype = gbfieldtype;
        this.afield = afield;
        this.what = what;
    }

    private Object groupKey(Tuple tup) {
        if (gbfield == NO_GROUPING) {
            return "";
        }
        if (gbfieldtype == Type.INT_TYPE) {
            return Integer.valueOf(((IntField) tup.getField(gbfield)).getValue());
        }
        return ((StringField) tup.getField(gbfield)).toString();
    }

    public void mergeTupleIntoGroup(Tuple tup) {
        Object key = groupKey(tup);
        Field aggField = tup.getField(afield);
        int value = ((IntField) aggField).getValue();
        State st = groups.get(key);
        if (st == null) {
            st = new State();
            groups.put(key, st);
        }
        st.sum += value;
        st.count++;
        if (value < st.min) {
            st.min = value;
        }
        if (value > st.max) {
            st.max = value;
        }
    }

    public OpIterator iterator() {
        ArrayList<Tuple> tuples = new ArrayList<Tuple>();
        if (gbfield == NO_GROUPING) {
            TupleDesc td = new TupleDesc(new Type[] { Type.INT_TYPE }, new String[] { "aggregate" });
            if (!groups.isEmpty()) {
                Tuple t = new Tuple(td);
                t.setField(0, new IntField(compute(groups.values().iterator().next())));
                tuples.add(t);
            }
            return new TupleIterator(td, tuples);
        }
        TupleDesc td = new TupleDesc(new Type[] { gbfieldtype, Type.INT_TYPE },
                new String[] { "groupVal", "aggregate" });
        for (Map.Entry<Object, State> e : groups.entrySet()) {
            Tuple t = new Tuple(td);
            if (gbfieldtype == Type.INT_TYPE) {
                t.setField(0, new IntField((Integer) e.getKey()));
            } else {
                t.setField(0, new StringField((String) e.getKey(), Type.STRING_LEN));
            }
            t.setField(1, new IntField(compute(e.getValue())));
            tuples.add(t);
        }
        return new TupleIterator(td, tuples);
    }

    private int compute(State st) {
        switch (what) {
        case MIN:
            return st.min;
        case MAX:
            return st.max;
        case SUM:
            return (int) st.sum;
        case AVG:
            return st.count == 0 ? 0 : (int) (st.sum / st.count);
        case COUNT:
            return st.count;
        default:
            throw new IllegalArgumentException("unsupported aggregate " + what);
        }
    }
}
