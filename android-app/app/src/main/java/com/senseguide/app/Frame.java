package com.senseguide.app;

/** One JPEG frame from the camera. */
public final class Frame {
    public final byte[] jpeg;
    /** System.nanoTime() when the whole frame arrived. */
    public final long receivedNanos;
    /** Time of the camera clock, or -1 if the camera did not send it. */
    public final double cameraSeconds;

    public Frame(byte[] jpeg, long receivedNanos, double cameraSeconds) {
        this.jpeg = jpeg;
        this.receivedNanos = receivedNanos;
        this.cameraSeconds = cameraSeconds;
    }
}
