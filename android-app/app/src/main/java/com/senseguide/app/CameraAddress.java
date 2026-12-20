package com.senseguide.app;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Checks the camera address and creates the stream URL. */
public final class CameraAddress {
    private static final int STREAM_PORT = 81;
    private static final Pattern IPV4 = Pattern.compile(
            "(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})(?::(\\d{1,5}))?");

    private CameraAddress() {
    }

    /** The settings are only available on the normal ports of the ESP32-CAM. */
    public static String toSettingsHost(String streamUrl) {
        String end = ":" + STREAM_PORT + "/stream";
        return streamUrl.endsWith(end)
                ? streamUrl.substring("http://".length(), streamUrl.length() - end.length()) : null;
    }

    /** Accepts "192.168.1.20" or "192.168.1.20:81". Returns null for a wrong address. */
    public static String toStreamUrl(String text) {
        Matcher matcher = IPV4.matcher(text.trim());
        if (!matcher.matches()) {
            return null;
        }
        StringBuilder host = new StringBuilder();
        for (int i = 1; i <= 4; i++) {
            int part = Integer.parseInt(matcher.group(i));
            if (part > 255) {
                return null;
            }
            host.append(i == 1 ? "" : ".").append(part);
        }
        int port = matcher.group(5) == null ? STREAM_PORT : Integer.parseInt(matcher.group(5));
        if (port < 1 || port > 65535) {
            return null;
        }
        return "http://" + host + ":" + port + "/stream";
    }
}
