package simpledb;

import java.util.*;
import java.io.*;

public class HeapPage implements Page {

    final HeapPageId pid;
    final TupleDesc td;
    final byte header[];
    final Tuple tuples[];
    final int numSlots;

    byte[] oldData;
    private final Byte oldDataLock = new Byte((byte) 0);
    private TransactionId dirtyTid = null;
    private boolean dirty = false;

    public HeapPage(HeapPageId id, byte[] data) throws IOException {
        this.pid = id;
        this.td = Database.getCatalog().getTupleDesc(id.getTableId());
        this.numSlots = getNumTuples();
        DataInputStream dis = new DataInputStream(new ByteArrayInputStream(data));
        header = new byte[getHeaderSize()];
        for (int i = 0; i < header.length; i++) {
            header[i] = dis.readByte();
        }
        tuples = new Tuple[numSlots];
        try {
            for (int i = 0; i < tuples.length; i++) {
                tuples[i] = readNextTuple(dis, i);
            }
        } catch (NoSuchElementException e) {
            e.printStackTrace();
        }
        dis.close();
        setBeforeImage();
    }

    private int getNumTuples() {
        return (int) Math.floor((BufferPool.getPageSize() * 8.0) / (td.getSize() * 8.0 + 1.0));
    }

    private int getHeaderSize() {
        return (int) Math.ceil(numSlots / 8.0);
    }

    public HeapPage getBeforeImage() {
        try {
            byte[] oldDataRef = null;
            synchronized (oldDataLock) {
                oldDataRef = oldData;
            }
            return new HeapPage(pid, oldDataRef);
        } catch (IOException e) {
            e.printStackTrace();
            System.exit(1);
        }
        return null;
    }

    public void setBeforeImage() {
        synchronized (oldDataLock) {
            oldData = getPageData().clone();
        }
    }

    public HeapPageId getId() {
        return pid;
    }

    private Tuple readNextTuple(DataInputStream dis, int slotId) throws NoSuchElementException {
        if (!isSlotUsed(slotId)) {
            for (int i = 0; i < td.getSize(); i++) {
                try {
                    dis.readByte();
                } catch (IOException e) {
                    throw new NoSuchElementException("error reading empty tuple");
                }
            }
            return null;
        }
        Tuple t = new Tuple(td);
        RecordId rid = new RecordId(pid, slotId);
        t.setRecordId(rid);
        try {
            for (int j = 0; j < td.numFields(); j++) {
                Field f = td.getFieldType(j).parse(dis);
                t.setField(j, f);
            }
        } catch (java.text.ParseException e) {
            e.printStackTrace();
            throw new NoSuchElementException("parsing error!");
        }
        return t;
    }

    public byte[] getPageData() {
        int len = BufferPool.getPageSize();
        ByteArrayOutputStream baos = new ByteArrayOutputStream(len);
        DataOutputStream dos = new DataOutputStream(baos);
        for (int i = 0; i < header.length; i++) {
            try {
                dos.writeByte(header[i]);
            } catch (IOException e) {
                e.printStackTrace();
            }
        }
        for (int i = 0; i < tuples.length; i++) {
            if (!isSlotUsed(i)) {
                for (int j = 0; j < td.getSize(); j++) {
                    try {
                        dos.writeByte(0);
                    } catch (IOException e) {
                        e.printStackTrace();
                    }
                }
                continue;
            }
            for (int j = 0; j < td.numFields(); j++) {
                Field f = tuples[i].getField(j);
                try {
                    f.serialize(dos);
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
        }
        int zerolen = BufferPool.getPageSize() - (header.length + td.getSize() * tuples.length);
        byte[] zeroes = new byte[zerolen];
        try {
            dos.write(zeroes, 0, zerolen);
        } catch (IOException e) {
            e.printStackTrace();
        }
        try {
            dos.flush();
        } catch (IOException e) {
            e.printStackTrace();
        }
        return baos.toByteArray();
    }

    public static byte[] createEmptyPageData() {
        int len = BufferPool.getPageSize();
        return new byte[len];
    }

    public void deleteTuple(Tuple t) throws DbException {
        RecordId rid = t.getRecordId();
        if (rid == null || !pid.equals(rid.getPageId())) {
            throw new DbException("tuple does not belong to this page");
        }
        int slot = rid.getTupleNumber();
        if (slot < 0 || slot >= numSlots || !isSlotUsed(slot)) {
            throw new DbException("tuple is not on this page");
        }
        markSlotUsed(slot, false);
        tuples[slot] = null;
    }

    public void insertTuple(Tuple t) throws DbException {
        if (!t.getTupleDesc().equals(td)) {
            throw new DbException("tuple descriptor mismatch");
        }
        if (getNumEmptySlots() == 0) {
            throw new DbException("page is full");
        }
        for (int i = 0; i < numSlots; i++) {
            if (!isSlotUsed(i)) {
                markSlotUsed(i, true);
                t.setRecordId(new RecordId(pid, i));
                tuples[i] = t;
                return;
            }
        }
        throw new DbException("page is full");
    }

    public void markDirty(boolean dirty, TransactionId tid) {
        this.dirty = dirty;
        this.dirtyTid = dirty ? tid : null;
    }

    public TransactionId isDirty() {
        return dirty ? dirtyTid : null;
    }

    public int getNumEmptySlots() {
        int n = 0;
        for (int i = 0; i < numSlots; i++) {
            if (!isSlotUsed(i)) {
                n++;
            }
        }
        return n;
    }

    public boolean isSlotUsed(int i) {
        int byteIdx = i / 8;
        int bitIdx = i % 8;
        return (header[byteIdx] & (1 << bitIdx)) != 0;
    }

    private void markSlotUsed(int i, boolean value) {
        int byteIdx = i / 8;
        int bitIdx = i % 8;
        if (value) {
            header[byteIdx] |= (1 << bitIdx);
        } else {
            header[byteIdx] &= ~(1 << bitIdx);
        }
    }

    public Iterator<Tuple> iterator() {
        ArrayList<Tuple> list = new ArrayList<Tuple>();
        for (int i = 0; i < numSlots; i++) {
            if (isSlotUsed(i)) {
                list.add(tuples[i]);
            }
        }
        return list.iterator();
    }
}
