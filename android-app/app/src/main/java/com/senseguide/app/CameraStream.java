package com.senseguide.app;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Reads the camera stream on its own thread and connects again after a failure. */
public final class CameraStream {
    /** Called from the stream thread. */
    public interface Listener {
        void onConnected();

        void onFrame(Frame frame, boolean droppedOlder);

        void onDisconnected(String reason);
    }

    private static final int TIMEOUT_MILLIS = 3000;
    private static final int RETRY_MILLIS = 1000;

    private final String url;
    private final LatestFrame latestFrame;
    private final Listener listener;
    private final Thread thread = new Thread(this::run, "camera-stream");
    private volatile boolean stopped;

    public CameraStream(String url, LatestFrame latestFrame, Listener listener) {
        this.url = url;
        this.latestFrame = latestFrame;
        this.listener = listener;
    }

    public void start() {
        thread.start();
    }

    public void stop() {
        stopped = true;
        thread.interrupt();
    }

    private void run() {
        while (!stopped) {
            try {
                readFrames();
            } catch (IOException e) {
                latestFrame.clear();
                if (!stopped) {
                    listener.onDisconnected(e.toString());
                }
            }
            try {
                if (!stopped) {
                    Thread.sleep(RETRY_MILLIS);
                }
            } catch (InterruptedException e) {
                return;
            }
        }
    }

    private void readFrames() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Connection", "close");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + status);
            }
            MjpegReader reader = new MjpegReader(connection.getInputStream());
            boolean connected = false;
            while (!stopped) {
                Frame frame = reader.next();
                if (stopped) {
                    return;
                }
                if (!connected) {
                    connected = true;
                    listener.onConnected();
                }
                listener.onFrame(frame, latestFrame.put(frame));
            }
        } finally {
            connection.disconnect();
        }
    }
}
