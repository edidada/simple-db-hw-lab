package simpledb;

/** Unique identifier for HeapPage objects. */
public class HeapPageId implements PageId {

    private final int tableId;
    private final int pgNo;

    public HeapPageId(int tableId, int pgNo) {
        this.tableId = tableId;
        this.pgNo = pgNo;
    }

    public int getTableId() {
        return tableId;
    }

    public int getPageNumber() {
        return pgNo;
    }

    public int hashCode() {
        return (tableId << 16) ^ pgNo;
    }

    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof HeapPageId)) {
            return false;
        }
        HeapPageId other = (HeapPageId) o;
        return tableId == other.tableId && pgNo == other.pgNo;
    }

    public int[] serialize() {
        int data[] = new int[2];
        data[0] = getTableId();
        data[1] = getPageNumber();
        return data;
    }

    public String toString() {
        return "HeapPageId(" + tableId + ", " + pgNo + ")";
    }
}
