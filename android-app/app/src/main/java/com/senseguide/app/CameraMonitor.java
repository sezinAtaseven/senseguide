package com.senseguide.app;

/**
 * Decides when to tell the user about the camera connection.
 * Without a live image the app cannot warn about obstacles, so the user must know it.
 */
public final class CameraMonitor {
    public enum Message { CONNECTED, RESUMED, FROZEN, LOST, UNREACHABLE }

    /** Short gaps are normal with the ESP32-CAM, so they are only shown on the screen. */
    private static final long FROZEN_MILLIS = 2000;
    private static final long REMINDER_MILLIS = 15000;

    private Message state;
    private long lastFrameMillis;
    private long lastMessageMillis;

    public Message connected(long nowMillis) {
        lastFrameMillis = nowMillis;
        return change(Message.CONNECTED, nowMillis);
    }

    /** Call this only for a frame that is not old. */
    public Message frameProcessed(long nowMillis) {
        lastFrameMillis = nowMillis;
        return state == Message.FROZEN ? change(Message.RESUMED, nowMillis) : null;
    }

    public Message disconnected(long nowMillis) {
        if (state == Message.LOST || state == Message.UNREACHABLE) {
            return null;
        }
        if (state == Message.FROZEN) {
            // The user already knows that there is no live image.
            state = Message.LOST;
            return null;
        }
        return change(state == null ? Message.UNREACHABLE : Message.LOST, nowMillis);
    }

    /** Call this regularly. It finds a frozen image and repeats a problem from time to time. */
    public Message check(long nowMillis) {
        if (isLive()) {
            return nowMillis - lastFrameMillis > FROZEN_MILLIS
                    ? change(Message.FROZEN, nowMillis) : null;
        }
        return state != null && nowMillis - lastMessageMillis >= REMINDER_MILLIS
                ? change(state, nowMillis) : null;
    }

    public boolean isLive() {
        return state == Message.CONNECTED || state == Message.RESUMED;
    }

    private Message change(Message message, long nowMillis) {
        state = message;
        lastMessageMillis = nowMillis;
        return message;
    }
}
