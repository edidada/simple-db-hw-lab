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
    private final LinkedHashMap<Integer, State> groups = new LinkedHashMap<Integer, State>();

    public IntegerAggregator(int gbfield, Type gbfieldtype, int afield, Op what) {
        this.gbfield = gbfield;
        this.gbfieldtype = gbfieldtype;
        this.afield = afield;
        this.what = what;
    }

    public void mergeTupleIntoGroup(Tuple tup) {
        int groupKey;
        if (gbfield == NO_GROUPING) {
            groupKey = 0;
        } else {
            ((IntField) tup.getField(gbfield)).getValue();
            groupKey = ((IntField) tup.getField(gbfield)).getValue();
        }
        Field aggField = tup.getField(afield);
        if (aggField == null) {
            return;
        }
        int value;
        if (aggField instanceof IntField) {
            value = ((IntField) aggField).getValue();
        } else {
            return;
        }
        State st = groups.get(groupKey);
        if (st == null) {
            st = new State();
            groups.put(groupKey, st);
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
        int n = groups.size();
        if (gbfield == NO_GROUPING) {
            TupleDesc td = new TupleDesc(new Type[] { Type.INT_TYPE }, new String[] { "aggregate" });
            ArrayList<Tuple> tuples = new ArrayList<Tuple>();
            if (n > 0) {
                State st = groups.values().iterator().next();
                Tuple t = new Tuple(td);
                t.setField(0, new IntField(compute(st)));
                tuples.add(t);
            }
            return new TupleIterator(td, tuples);
        }
        TupleDesc td = new TupleDesc(new Type[] { gbfieldtype, Type.INT_TYPE }, new String[] { "groupVal", "aggregate" });
        ArrayList<Tuple> tuples = new ArrayList<Tuple>();
        for (Map.Entry<Integer, State> e : groups.entrySet()) {
            Tuple t = new Tuple(td);
            if (gbfieldtype == Type.INT_TYPE) {
                t.setField(0, new IntField(e.getKey()));
            } else if (gbfieldtype == Type.STRING_TYPE) {
                t.setField(0, new StringField(String.valueOf(e.getKey()), Type.STRING_LEN));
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
