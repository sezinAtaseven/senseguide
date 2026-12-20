package com.senseguide.app;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;

/** Reads JPEG frames from the multipart stream of the ESP32-CAM web server. */
public final class MjpegReader {
    private static final int MAX_FRAME_BYTES = 2 * 1024 * 1024;
    private static final int MAX_LINE_BYTES = 1024;
    private static final int MAX_LINES = 100;

    private final InputStream input;

    public MjpegReader(InputStream input) {
        this.input = new BufferedInputStream(input, 16 * 1024);
    }

    /** Waits for the next complete frame. */
    public Frame next() throws IOException {
        int length = -1;
        double cameraSeconds = -1;
        for (int i = 0; i < MAX_LINES; i++) {
            String line = readLine();
            int colon = line.indexOf(':');
            if (colon > 0) {
                String name = line.substring(0, colon).trim();
                String value = line.substring(colon + 1).trim();
                if (name.equalsIgnoreCase("Content-Length")) {
                    length = parseLength(value);
                } else if (name.equalsIgnoreCase("X-Timestamp")) {
                    cameraSeconds = parseSeconds(value);
                }
            } else if (line.isEmpty() && length > 0) {
                byte[] jpeg = readBytes(length);
                return new Frame(jpeg, System.nanoTime(), cameraSeconds);
            }
        }
        throw new IOException("No frame found in the stream");
    }

    private static int parseLength(String value) throws IOException {
        try {
            int length = Integer.parseInt(value);
            if (length > 0 && length <= MAX_FRAME_BYTES) {
                return length;
            }
        } catch (NumberFormatException ignored) {
            // Reported below.
        }
        throw new IOException("Wrong frame length: " + value);
    }

    /** The time is only a help, so a wrong value is not an error. */
    private static double parseSeconds(String value) {
        try {
            return Double.parseDouble(value);
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private String readLine() throws IOException {
        StringBuilder line = new StringBuilder();
        while (line.length() < MAX_LINE_BYTES) {
            int value = input.read();
            if (value < 0) {
                throw new EOFException("The camera closed the stream");
            }
            if (value == '\n') {
                return line.toString().trim();
            }
            line.append((char) value);
        }
        throw new IOException("The stream is not a camera stream");
    }

    private byte[] readBytes(int length) throws IOException {
        byte[] data = new byte[length];
        int position = 0;
        while (position < length) {
            int count = input.read(data, position, length - position);
            if (count < 0) {
                throw new EOFException("The camera closed the stream");
            }
            position += count;
        }
        return data;
    }
}
