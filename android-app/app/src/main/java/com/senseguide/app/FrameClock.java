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

    private double smallestOffset = Double.MAX_VALUE;

    /** True if an alert from this frame could be about an old situation. */
    public synchronized boolean isOld(Frame frame, long nowNanos) {
        if (nowNanos - frame.receivedNanos > MAX_WAIT_NANOS) {
            return true;
        }
        if (frame.cameraSeconds < 0) {
            return false;
        }
        double offset = frame.receivedNanos / 1e9 - frame.cameraSeconds;
        smallestOffset = Math.min(smallestOffset, offset);
        return offset - smallestOffset > MAX_LATE_SECONDS;
    }

    /** A restarted camera starts its clock again. */
    public synchronized void connectionStarted() {
        smallestOffset = Double.MAX_VALUE;
    }
}
