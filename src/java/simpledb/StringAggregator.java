package simpledb;

import java.util.*;

public class StringAggregator implements Aggregator {

    private static final long serialVersionUID = 1L;

    private final int gbfield;
    private final Type gbfieldtype;
    private final int afield;
    private final Op what;
    private final LinkedHashMap<Object, Integer> counts = new LinkedHashMap<Object, Integer>();

    public StringAggregator(int gbfield, Type gbfieldtype, int afield, Op what) {
        if (what != Op.COUNT) {
            throw new IllegalArgumentException("string aggregate only supports COUNT");
        }
        this.gbfield = gbfield;
        this.gbfieldtype = gbfieldtype;
        this.afield = afield;
        this.what = what;
    }

    public void mergeTupleIntoGroup(Tuple tup) {
        Object key;
        if (gbfield == NO_GROUPING) {
            key = "";
        } else if (gbfieldtype == Type.INT_TYPE) {
            key = Integer.valueOf(((IntField) tup.getField(gbfield)).getValue());
        } else {
            key = ((StringField) tup.getField(gbfield)).toString();
        }
        Integer c = counts.get(key);
        counts.put(key, c == null ? 1 : c + 1);
    }

    public OpIterator iterator() {
        ArrayList<Tuple> tuples = new ArrayList<Tuple>();
        if (gbfield == NO_GROUPING) {
            TupleDesc td = new TupleDesc(new Type[] { Type.INT_TYPE }, new String[] { "aggregate" });
            if (!counts.isEmpty()) {
                Tuple t = new Tuple(td);
                t.setField(0, new IntField(counts.values().iterator().next()));
                tuples.add(t);
            }
            return new TupleIterator(td, tuples);
        }
        TupleDesc td = new TupleDesc(new Type[] { gbfieldtype, Type.INT_TYPE },
                new String[] { "groupVal", "aggregate" });
        for (Map.Entry<Object, Integer> e : counts.entrySet()) {
            Tuple t = new Tuple(td);
            if (gbfieldtype == Type.INT_TYPE) {
                t.setField(0, new IntField((Integer) e.getKey()));
            } else {
                t.setField(0, new StringField((String) e.getKey(), Type.STRING_LEN));
            }
            t.setField(1, new IntField(e.getValue()));
            tuples.add(t);
        }
        return new TupleIterator(td, tuples);
    }
}
