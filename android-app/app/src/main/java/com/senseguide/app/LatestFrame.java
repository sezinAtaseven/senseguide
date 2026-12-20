package com.senseguide.app;

/** Keeps only the newest frame, so old frames cannot pile up. */
public final class LatestFrame {
    private Frame frame;

    /** Returns true if an older frame was still waiting and is now dropped. */
    public synchronized boolean put(Frame newFrame) {
        boolean dropped = frame != null;
        frame = newFrame;
        notifyAll();
        return dropped;
    }

    /** Waits for a frame and removes it. */
    public synchronized Frame take() throws InterruptedException {
        while (frame == null) {
            wait();
        }
        Frame result = frame;
        frame = null;
        return result;
    }

    public synchronized void clear() {
        frame = null;
    }
}
