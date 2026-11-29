package net.runharu.rankings;

/** Fixed-size, allocation-free rolling window of real tick intervals. */
public final class TickTelemetry {
    private final long[] ends = new long[101];
    private int next, size;
    public void record(long now) {
        ends[next] = now; next = (next + 1) % ends.length;
        size = Math.min(ends.length, size + 1);
    }
    public void reset() { next = size = 0; }
    public double tps() {
        if (size < 2) return 20;
        long first = ends[(next - size + ends.length) % ends.length];
        long last = ends[(next - 1 + ends.length) % ends.length];
        return last <= first ? 20 : Math.min(20, (size - 1) * 1_000_000_000.0 / (last - first));
    }
    public static double mspt(long[] tickNanos) {
        double total = 0; int count = 0;
        for (long nanos : tickNanos) if (nanos > 0) { total += nanos; count++; }
        return count == 0 ? 0 : total / count / 1_000_000;
    }
}
