package com.senseguide.app;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Collects live measurements for one short interval. */
public final class LiveStats {
    /** Results of one interval. Times are in milliseconds and are -1 without data. */
    public static final class Snapshot {
        public final double receivedFps;
        public final double processedFps;
        public final int dropped;
        public final double inferenceMillis;
        public final double appDelayMillis;
        public final double maxAppDelayMillis;
        public final double maxGapMillis;

        private Snapshot(double receivedFps, double processedFps, int dropped,
                double inferenceMillis, double appDelayMillis, double maxAppDelayMillis,
                double maxGapMillis) {
            this.receivedFps = receivedFps;
            this.processedFps = processedFps;
            this.dropped = dropped;
            this.inferenceMillis = inferenceMillis;
            this.appDelayMillis = appDelayMillis;
            this.maxAppDelayMillis = maxAppDelayMillis;
            this.maxGapMillis = maxGapMillis;
        }
    }

    private final List<Double> inference = new ArrayList<>();
    private final List<Double> appDelays = new ArrayList<>();
    private long intervalStart;
    private long lastReceived;
    private int received;
    private int dropped;
    private double maxGap;

    public LiveStats(long nowNanos) {
        intervalStart = nowNanos;
    }

    /** The time without a connection is not a gap between frames. */
    public synchronized void connectionStarted() {
        lastReceived = 0;
    }

    public synchronized void frameReceived(Frame frame, boolean droppedOlder) {
        received++;
        if (droppedOlder) {
            dropped++;
        }
        if (lastReceived != 0) {
            maxGap = Math.max(maxGap, (frame.receivedNanos - lastReceived) / 1e6);
        }
        lastReceived = frame.receivedNanos;
    }

    /** The app delay is from the full arrival of a frame until its result goes to the screen. */
    public synchronized void frameProcessed(double inferenceMillis, double appDelayMillis) {
        inference.add(inferenceMillis);
        appDelays.add(appDelayMillis);
    }

    /** Returns the results since the last call and starts a new interval. */
    public synchronized Snapshot takeSnapshot(long nowNanos) {
        double seconds = Math.max(1e-3, (nowNanos - intervalStart) / 1e9);
        Snapshot snapshot = new Snapshot(received / seconds, appDelays.size() / seconds, dropped,
                median(inference), median(appDelays),
                appDelays.isEmpty() ? -1 : Collections.max(appDelays),
                received == 0 ? -1 : maxGap);
        intervalStart = nowNanos;
        received = 0;
        dropped = 0;
        maxGap = 0;
        inference.clear();
        appDelays.clear();
        return snapshot;
    }

    private static double median(List<Double> values) {
        if (values.isEmpty()) {
            return -1;
        }
        List<Double> sorted = new ArrayList<>(values);
        Collections.sort(sorted);
        int middle = sorted.size() / 2;
        return sorted.size() % 2 == 1 ? sorted.get(middle)
                : (sorted.get(middle - 1) + sorted.get(middle)) / 2;
    }
}
