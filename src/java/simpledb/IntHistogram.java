package simpledb;

/** A class to represent a fixed-width histogram over a single integer-based field.
 */
public class IntHistogram {

    private final int buckets;
    private final int min;
    private final int max;
    private final double width;
    private final int[] counts;
    private long total;

    /**
     * Create a new IntHistogram.
     *
     * @param buckets The number of buckets to split the input value into.
     * @param min The minimum integer value that will ever be passed to this class for histogramming
     * @param max The maximum integer value that will ever be passed to this class for histogramming
     */
    public IntHistogram(int buckets, int min, int max) {
        this.buckets = buckets;
        this.min = min;
        this.max = max;
        double w = (max - min) / (double) buckets;
        if (w <= 0) {
            w = 1.0;
        }
        this.width = w;
        this.counts = new int[buckets];
        this.total = 0;
    }

    private int bucketOf(int v) {
        if (v < min) {
            return 0;
        }
        if (v > max) {
            return buckets - 1;
        }
        int b = (int) ((v - min) / width);
        if (b < 0) {
            b = 0;
        }
        if (b >= buckets) {
            b = buckets - 1;
        }
        return b;
    }

    /** Add a value to the set of values that you are keeping a histogram of. */
    public void addValue(int v) {
        counts[bucketOf(v)]++;
        total++;
    }

    /**
     * Estimate the selectivity of a particular predicate and operand on this table.
     */
    public double estimateSelectivity(Predicate.Op op, int v) {
        if (total == 0) {
            return 0.0;
        }
        double t = (double) total;
        switch (op) {
        case EQUALS: {
            if (v < min || v >= max) {
                return 0.0;
            }
            double perValue = 1.0 / Math.max(1.0, width);
            double eq = (counts[bucketOf(v)] / t) * perValue;
            return eq > 1.0 ? 1.0 : eq;
        }
        case NOT_EQUALS: {
            double eq = estimateSelectivity(Predicate.Op.EQUALS, v);
            return eq > 1.0 ? 0.0 : 1.0 - eq;
        }
        case GREATER_THAN:
            return greaterThan(v);
        case LESS_THAN:
            return lessThan(v);
        case GREATER_THAN_OR_EQ: {
            double eq = estimateSelectivity(Predicate.Op.EQUALS, v);
            double s = greaterThan(v) + eq;
            return s > 1.0 ? 1.0 : s;
        }
        case LESS_THAN_OR_EQ: {
            double eq = estimateSelectivity(Predicate.Op.EQUALS, v);
            double s = lessThan(v) + eq;
            return s > 1.0 ? 1.0 : s;
        }
        case LIKE:
            throw new UnsupportedOperationException("LIKE not supported for integers");
        default:
            return 0.0;
        }
    }

    private double greaterThan(int v) {
        double t = (double) total;
        if (v < min) {
            return 1.0;
        }
        if (v > max) {
            return 0.0;
        }
        int b = bucketOf(v);
        double bucketLo = min + b * width;
        double bucketHi = bucketLo + width;
        double frac = (bucketHi - v) / width;
        if (frac < 0) {
            frac = 0;
        }
        if (frac > 1) {
            frac = 1;
        }
        double sel = (counts[b] / t) * frac;
        for (int i = b + 1; i < buckets; i++) {
            sel += counts[i] / t;
        }
        return sel > 1.0 ? 1.0 : sel;
    }

    private double lessThan(int v) {
        double t = (double) total;
        if (v <= min) {
            return 0.0;
        }
        if (v > max) {
            return 1.0;
        }
        int b = bucketOf(v);
        double bucketLo = min + b * width;
        double frac = (v - bucketLo) / width;
        if (frac < 0) {
            frac = 0;
        }
        if (frac > 1) {
            frac = 1;
        }
        double sel = (counts[b] / t) * frac;
        for (int i = 0; i < b; i++) {
            sel += counts[i] / t;
        }
        return sel > 1.0 ? 1.0 : sel;
    }

    /** @return the average selectivity of this histogram. */
    public double avgSelectivity() {
        if (total == 0) {
            return 0.0;
        }
        double s = 0.0;
        for (int c : counts) {
            double f = c / (double) total;
            s += f * f;
        }
        return s;
    }

    /** @return A string describing this histogram, for debugging purposes */
    public String toString() {
        StringBuilder sb = new StringBuilder("IntHistogram[min=" + min + ",max=" + max
                + ",buckets=" + buckets + "]");
        for (int i = 0; i < buckets; i++) {
            sb.append(" ").append(counts[i]);
        }
        return sb.toString();
    }
}
