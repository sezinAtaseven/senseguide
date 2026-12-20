package com.senseguide.app;

/** One JPEG frame from the camera. */
public final class Frame {
    public final byte[] jpeg;
    /** System.nanoTime() when the whole frame arrived. */
    public final long receivedNanos;

    public Frame(byte[] jpeg, long receivedNanos) {
        this.jpeg = jpeg;
        this.receivedNanos = receivedNanos;
    }
}
