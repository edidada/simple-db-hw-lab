package simpledb;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * TableStats represents statistics (e.g., histograms) about base tables in a
 * query.
 */
public class TableStats {

    private static final ConcurrentHashMap<String, TableStats> statsMap = new ConcurrentHashMap<String, TableStats>();

    static final int IOCOSTPERPAGE = 1000;

    public static TableStats getTableStats(String tablename) {
        return statsMap.get(tablename);
    }

    public static void setTableStats(String tablename, TableStats stats) {
        statsMap.put(tablename, stats);
    }

    public static void setStatsMap(HashMap<String, TableStats> s) {
        try {
            java.lang.reflect.Field statsMapF = TableStats.class.getDeclaredField("statsMap");
            statsMapF.setAccessible(true);
            statsMapF.set(null, s);
        } catch (NoSuchFieldException e) {
            e.printStackTrace();
        } catch (SecurityException e) {
            e.printStackTrace();
        } catch (IllegalArgumentException e) {
            e.printStackTrace();
        } catch (IllegalAccessException e) {
            e.printStackTrace();
        }
    }

    public static Map<String, TableStats> getStatsMap() {
        return statsMap;
    }

    public static void computeStatistics() {
        Iterator<Integer> tableIt = Database.getCatalog().tableIdIterator();

        System.out.println("Computing table stats.");
        while (tableIt.hasNext()) {
            int tableid = tableIt.next();
            TableStats s = new TableStats(tableid, IOCOSTPERPAGE);
            setTableStats(Database.getCatalog().getTableName(tableid), s);
        }
        System.out.println("Done.");
    }

    /**
     * Number of bins for the histogram.
     */
    static final int NUM_HIST_BINS = 100;

    private int numTuples;
    private int numPages;
    private final int ioCostPerPage;
    private IntHistogram[] intHists;
    private StringHistogram[] stringHists;

    /**
     * Create a new TableStats object, that keeps track of statistics on each
     * column of a table
     */
    public TableStats(int tableid, int ioCostPerPage) {
        this.ioCostPerPage = ioCostPerPage;
        DbFile f = Database.getCatalog().getDatabaseFile(tableid);
        TupleDesc td = f.getTupleDesc();
        int n = td.numFields();
        intHists = new IntHistogram[n];
        stringHists = new StringHistogram[n];
        int[] mins = new int[n];
        int[] maxs = new int[n];
        for (int i = 0; i < n; i++) {
            mins[i] = Integer.MAX_VALUE;
            maxs[i] = Integer.MIN_VALUE;
        }

        TransactionId tid = new TransactionId();
        numTuples = 0;
        int maxPageNo = -1;
        try {
            DbFileIterator it = f.iterator(tid);
            it.open();
            while (it.hasNext()) {
                Tuple t = it.next();
                numTuples++;
                RecordId rid = t.getRecordId();
                if (rid != null && rid.getPageId() != null) {
                    int p = rid.getPageId().getPageNumber();
                    if (p > maxPageNo) {
                        maxPageNo = p;
                    }
                }
                for (int i = 0; i < n; i++) {
                    if (td.getFieldType(i) == Type.INT_TYPE) {
                        int v = ((IntField) t.getField(i)).getValue();
                        if (v < mins[i]) {
                            mins[i] = v;
                        }
                        if (v > maxs[i]) {
                            maxs[i] = v;
                        }
                    }
                }
            }
            it.close();

            for (int i = 0; i < n; i++) {
                if (td.getFieldType(i) == Type.INT_TYPE) {
                    if (mins[i] > maxs[i]) {
                        mins[i] = 0;
                        maxs[i] = 1;
                    }
                    intHists[i] = new IntHistogram(NUM_HIST_BINS, mins[i], maxs[i]);
                } else {
                    stringHists[i] = new StringHistogram(NUM_HIST_BINS);
                }
            }

            it = f.iterator(tid);
            it.open();
            while (it.hasNext()) {
                Tuple t = it.next();
                for (int i = 0; i < n; i++) {
                    if (intHists[i] != null) {
                        intHists[i].addValue(((IntField) t.getField(i)).getValue());
                    } else {
                        stringHists[i].addValue(((StringField) t.getField(i)).getValue());
                    }
                }
            }
            it.close();
        } catch (DbException e) {
            throw new RuntimeException(e);
        } catch (TransactionAbortedException e) {
            throw new RuntimeException(e);
        }
        numPages = maxPageNo + 1;
    }

    /**
     * Estimates the cost of sequentially scanning the file.
     */
    public double estimateScanCost() {
        return ((double) numPages) * ioCostPerPage;
    }

    /**
     * This method returns the number of tuples in the relation, given that a
     * predicate with selectivity selectivityFactor is applied.
     */
    public int estimateTableCardinality(double selectivityFactor) {
        return (int) (numTuples * selectivityFactor);
    }

    /**
     * The average selectivity of the field under op.
     */
    public double avgSelectivity(int field, Predicate.Op op) {
        if (intHists[field] != null) {
            return intHists[field].avgSelectivity();
        }
        return stringHists[field].avgSelectivity();
    }

    /**
     * Estimate the selectivity of predicate <tt>field op constant</tt> on the
     * table.
     */
    public double estimateSelectivity(int field, Predicate.Op op, Field constant) {
        if (intHists[field] != null) {
            if (!(constant instanceof IntField)) {
                return 1.0;
            }
            return intHists[field].estimateSelectivity(op, ((IntField) constant).getValue());
        }
        if (!(constant instanceof StringField)) {
            return 1.0;
        }
        return stringHists[field].estimateSelectivity(op, ((StringField) constant).getValue());
    }

    /**
     * return the total number of tuples in this table
     */
    public int totalTuples() {
        return numTuples;
    }
}
