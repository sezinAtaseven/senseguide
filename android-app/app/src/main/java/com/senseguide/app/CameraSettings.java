package com.senseguide.app;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Prepares the ESP32-CAM before the stream starts. The camera forgets its settings after a
 * restart, so the app checks them for each connection.
 */
public final class CameraSettings {
    private static final String TAG = "SenseGuideCamera";
    private static final int TIMEOUT_MILLIS = 1500;
    private static final int CLOCK_MHZ = 16;
    private static final int MAX_STATUS_BYTES = 10_000;

    private CameraSettings() {
    }

    /** The stream can also work without these settings, so a failure is not an error. */
    public static void prepare(String host) {
        try {
            for (String path : neededChanges(get("http://" + host + "/status"))) {
                get("http://" + host + path);
                Log.i(TAG, "changed " + path);
            }
        } catch (IOException e) {
            Log.w(TAG, "settings not checked: " + e);
        }
    }

    /** Returns the requests that change wrong settings. */
    static List<String> neededChanges(String status) {
        List<String> changes = new ArrayList<>();
        // In our tests, 16 MHz gave 18 stable frames per second. With 10 MHz there were 9 frames
        // and long gaps, and with the default of 20 MHz the stream often stopped.
        if (isDifferent(status, "xclk", CLOCK_MHZ)) {
            changes.add("/xclk?xclk=" + CLOCK_MHZ);
        }
        // CameraImage expects the default direction of the image.
        if (isDifferent(status, "hmirror", 0)) {
            changes.add("/control?var=hmirror&val=0");
        }
        if (isDifferent(status, "vflip", 0)) {
            changes.add("/control?var=vflip&val=0");
        }
        return changes;
    }

    private static boolean isDifferent(String status, String name, int wanted) {
        Matcher matcher = Pattern.compile("\"" + name + "\":(-?\\d{1,9})").matcher(status);
        return matcher.find() && Integer.parseInt(matcher.group(1)) != wanted;
    }

    private static String get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        try {
            connection.setConnectTimeout(TIMEOUT_MILLIS);
            connection.setReadTimeout(TIMEOUT_MILLIS);
            connection.setUseCaches(false);
            connection.setRequestProperty("Connection", "close");
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) {
                throw new IOException("HTTP " + connection.getResponseCode() + " for " + url);
            }
            ByteArrayOutputStream result = new ByteArrayOutputStream();
            byte[] buffer = new byte[1024];
            try (InputStream input = connection.getInputStream()) {
                int count;
                while ((count = input.read(buffer)) >= 0 && result.size() < MAX_STATUS_BYTES) {
                    result.write(buffer, 0, count);
                }
            }
            return new String(result.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            connection.disconnect();
        }
    }
}
