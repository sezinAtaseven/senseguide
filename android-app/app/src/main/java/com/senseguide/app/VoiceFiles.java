package com.senseguide.app;

import java.io.BufferedReader;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The recorded Turkish alerts of the app. They were made with python/make_voice_files.py.
 * This class does not use Android code.
 */
public final class VoiceFiles {
    public interface Source {
        InputStream open(String name) throws IOException;
    }

    /** One recorded text as 16-bit mono sound. */
    public static final class Clip {
        public final int sampleRate;
        public final short[] samples;

        private Clip(int sampleRate, short[] samples) {
            this.sampleRate = sampleRate;
            this.samples = samples;
        }
    }

    private static final int HEADER_BYTES = 44;

    private final Map<String, Clip> clips = new HashMap<>();

    /** Reads all files, so an alert does not have to wait for the storage later. */
    public VoiceFiles(Source source) throws IOException {
        try (BufferedReader index = new BufferedReader(new InputStreamReader(
                source.open("texts.tsv"), StandardCharsets.UTF_8))) {
            String line;
            while ((line = index.readLine()) != null) {
                String[] parts = line.split("\t");
                if (parts.length != 2) {
                    throw new IOException("Wrong line in texts.tsv: " + line);
                }
                try (InputStream input = source.open(parts[0])) {
                    clips.put(parts[1], readWav(input));
                }
            }
        }
    }

    /** Returns null if the text was not recorded. */
    public Clip find(String text) {
        return clips.get(text);
    }

    /** Reads only the simple WAV format that the Python script writes. */
    static Clip readWav(InputStream input) throws IOException {
        DataInputStream data = new DataInputStream(input);
        byte[] bytes = new byte[HEADER_BYTES];
        data.readFully(bytes);
        ByteBuffer header = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        boolean simple = header.getInt(0) == 0x46464952 // RIFF
                && header.getInt(36) == 0x61746164 // data
                && header.getShort(20) == 1
                && header.getShort(22) == 1
                && header.getShort(34) == 16;
        int size = header.getInt(40);
        if (!simple || size <= 0 || size > 1_000_000) {
            throw new IOException("Unexpected WAV format");
        }
        byte[] sound = new byte[size];
        data.readFully(sound);
        short[] samples = new short[size / 2];
        ByteBuffer.wrap(sound).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples);
        return new Clip(header.getInt(24), samples);
    }
}
