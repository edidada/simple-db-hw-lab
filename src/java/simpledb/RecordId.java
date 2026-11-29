package simpledb;

import java.io.Serializable;

/**
 * A RecordId is a reference to a specific tuple on a specific page of a
 * specific table.
 */
public class RecordId implements Serializable {

    private static final long serialVersionUID = 1L;

    private final PageId pid;
    private final int tupleno;

    public RecordId(PageId pid, int tupleno) {
        this.pid = pid;
        this.tupleno = tupleno;
    }

    public int getTupleNumber() {
        return tupleno;
    }

    public PageId getPageId() {
        return pid;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof RecordId)) {
            return false;
        }
        RecordId other = (RecordId) o;
        return tupleno == other.tupleno && pid.equals(other.pid);
    }

    @Override
    public int hashCode() {
        return 31 * pid.hashCode() + tupleno;
    }

    public String toString() {
        return "RecordId(" + pid + ", " + tupleno + ")";
    }
}
