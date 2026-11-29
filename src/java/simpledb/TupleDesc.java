package simpledb;

import java.io.Serializable;
import java.util.*;

/**
 * TupleDesc describes the schema of a tuple.
 */
public class TupleDesc implements Serializable {

    private static final long serialVersionUID = 1L;

    /**
     * A help class to facilitate organizing the information of each field
     */
    public static class TDItem implements Serializable {

        private static final long serialVersionUID = 1L;

        public final Type fieldType;
        public final String fieldName;

        public TDItem(Type t, String n) {
            this.fieldName = n;
            this.fieldType = t;
        }

        public String toString() {
            return fieldName + "(" + fieldType + ")";
        }
    }

    private TDItem[] items;

    public Iterator<TDItem> iterator() {
        return Arrays.asList(items).iterator();
    }

    public TupleDesc(Type[] typeAr, String[] fieldAr) {
        items = new TDItem[typeAr.length];
        for (int i = 0; i < typeAr.length; i++) {
            items[i] = new TDItem(typeAr[i], fieldAr == null ? null : fieldAr[i]);
        }
    }

    public TupleDesc(Type[] typeAr) {
        this(typeAr, new String[typeAr.length]);
    }

    public int numFields() {
        return items.length;
    }

    public String getFieldName(int i) throws NoSuchElementException {
        if (i < 0 || i >= items.length) {
            throw new NoSuchElementException("field index " + i + " out of range");
        }
        return items[i].fieldName;
    }

    public Type getFieldType(int i) throws NoSuchElementException {
        if (i < 0 || i >= items.length) {
            throw new NoSuchElementException("field index " + i + " out of range");
        }
        return items[i].fieldType;
    }

    public int fieldNameToIndex(String name) throws NoSuchElementException {
        for (int i = 0; i < items.length; i++) {
            String n = items[i].fieldName;
            if (n == null ? name == null : n.equals(name)) {
                return i;
            }
        }
        throw new NoSuchElementException("no field named " + name);
    }

    public int getSize() {
        int size = 0;
        for (TDItem item : items) {
            size += item.fieldType.getLen();
        }
        return size;
    }

    public static TupleDesc merge(TupleDesc td1, TupleDesc td2) {
        int n1 = td1.numFields();
        int n2 = td2.numFields();
        Type[] types = new Type[n1 + n2];
        String[] names = new String[n1 + n2];
        for (int i = 0; i < n1; i++) {
            types[i] = td1.getFieldType(i);
            names[i] = td1.getFieldName(i);
        }
        for (int i = 0; i < n2; i++) {
            types[n1 + i] = td2.getFieldType(i);
            names[n1 + i] = td2.getFieldName(i);
        }
        return new TupleDesc(types, names);
    }

    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof TupleDesc)) {
            return false;
        }
        TupleDesc other = (TupleDesc) o;
        if (items.length != other.items.length) {
            return false;
        }
        for (int i = 0; i < items.length; i++) {
            if (!items[i].fieldType.equals(other.items[i].fieldType)) {
                return false;
            }
        }
        return true;
    }

    public int hashCode() {
        int h = 0;
        for (TDItem item : items) {
            h = 31 * h + item.fieldType.hashCode();
        }
        return h;
    }

    public String toString() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < items.length; i++) {
            if (i > 0) {
                sb.append(", ");
            }
            sb.append(items[i].toString());
        }
        return sb.toString();
    }
}
