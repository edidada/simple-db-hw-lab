package simpledb;

import java.io.Serializable;
import java.util.Arrays;
import java.util.Iterator;
import java.util.NoSuchElementException;

/**
 * Tuple maintains information about the contents of a tuple.
 */
public class Tuple implements Serializable {

    private static final long serialVersionUID = 1L;

    private TupleDesc td;
    private Field[] fields;
    private RecordId rid;

    public Tuple(TupleDesc td) {
        this.td = td;
        this.fields = new Field[td.numFields()];
    }

    public TupleDesc getTupleDesc() {
        return td;
    }

    public RecordId getRecordId() {
        return rid;
    }

    public void setRecordId(RecordId rid) {
        this.rid = rid;
    }

    public void setField(int i, Field f) {
        if (i < 0 || i >= fields.length) {
            throw new NoSuchElementException("field index " + i + " out of range");
        }
        fields[i] = f;
    }

    public Field getField(int i) {
        if (i < 0 || i >= fields.length) {
            throw new NoSuchElementException("field index " + i + " out of range");
        }
        return fields[i];
    }

    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < fields.length; i++) {
            if (i > 0) {
                sb.append("\t");
            }
            sb.append(fields[i] == null ? "null" : fields[i].toString());
        }
        return sb.toString();
    }

    public Iterator<Field> fields() {
        return Arrays.asList(fields).iterator();
    }

    public void resetTupleDesc(TupleDesc td) {
        this.td = td;
        this.fields = new Field[td.numFields()];
    }
}
