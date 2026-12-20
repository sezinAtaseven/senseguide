package com.senseguide.app;

/**
 * Estimates how late a frame is, from the time stamps of the camera.
 * The two clocks are not synchronized, so a frame is compared with the fastest frame of the
 * same connection. The ESP32-CAM sends whole seconds, so the result can be up to 1 second too
 * high. It is only good for finding frames that are clearly old.
 */
public final class FrameClock {
    private static final double MAX_LATE_SECONDS = 1.5;
    private static final long MAX_WAIT_NANOS = 500_000_000L;
    /**
     * One clock can run slightly faster than the other. Without this allowance, all frames
     * would look old after some hours.
     */
    private static final double MAX_CLOCK_DRIFT = 0.0005;

    private double smallestOffset = Double.MAX_VALUE;
    private long lastNanos;

    /** True if an alert from this frame could be about an old situation. */
    public synchronized boolean isOld(Frame frame, long nowNanos) {
        boolean old = nowNanos - frame.receivedNanos > MAX_WAIT_NANOS;
        if (frame.cameraSeconds < 0) {
            return old;
        }
        double offset = frame.receivedNanos / 1e9 - frame.cameraSeconds;
        if (smallestOffset != Double.MAX_VALUE) {
            smallestOffset += (frame.receivedNanos - lastNanos) / 1e9 * MAX_CLOCK_DRIFT;
        }
        lastNanos = frame.receivedNanos;
        smallestOffset = Math.min(smallestOffset, offset);
        return old || offset - smallestOffset > MAX_LATE_SECONDS;
    }

    /** A restarted camera starts its clock again. */
    public synchronized void connectionStarted() {
        smallestOffset = Double.MAX_VALUE;
    }
}
