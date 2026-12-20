package com.senseguide.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioFormat;
import android.media.AudioManager;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Handler;
import android.os.Looper;
import android.os.Process;
import android.util.Log;

import java.io.IOException;

/**
 * Plays the recorded Turkish texts of the app. It needs no network and no speech engine.
 *
 * The sound output stays open and plays silence between the texts. Opening it again for each
 * alert takes about 200 ms on our tablet. With an open output, the delay is about 45 ms.
 */
public final class VoiceAlerts {
    public enum State { STARTING, READY, NO_VOICE }

    /** Called on the main thread. */
    public interface Listener {
        void onStateChanged(State state);

        /** Called after a text started. The time is when the first sample left the device. */
        void onSpeechStarted(String text, long nanos);
    }

    private static final String TAG = "SenseGuideVoice";
    private static final int SAMPLE_RATE = 48000;
    private static final int CHUNK_FRAMES = 240;
    private static final int START_BUFFER_FRAMES = 1152;
    private static final int RETRY_MILLIS = 500;
    /** Silence after the last text, so the end is not cut when the output closes. */
    private static final int LAST_SILENT_CHUNKS = 40;

    private static final AudioAttributes AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();

    private final Context context;
    private final Listener listener;
    private final AudioManager audioManager;
    private final AudioFocusRequest focus;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Thread thread = new Thread(this::run, "voice");
    private volatile boolean closed;
    private volatile boolean closing;
    private State state = State.STARTING;

    /** Guarded by this. An empty text stops the sound. */
    private String nextText;

    // The fields below are used only on the voice thread.
    private VoiceFiles.Clip clip;
    private String clipText;
    private double clipPosition;
    private long clipStartFrame;
    private boolean startReported = true;
    private long writtenFrames;
    private int underruns;

    public VoiceAlerts(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        audioManager = context.getSystemService(AudioManager.class);
        // Music becomes quieter during an alert.
        focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
                .setAudioAttributes(AUDIO)
                .setOnAudioFocusChangeListener(change -> { }, handler)
                .build();
        thread.start();
    }

    public State getState() {
        return state;
    }

    /** Speaks now. A text that is still being spoken is stopped, so old alerts never wait. */
    public synchronized void speak(String text) {
        nextText = text;
    }

    public synchronized void stop() {
        nextText = "";
    }

    /** Stops the sound at once. */
    public void close() {
        closed = true;
        thread.interrupt();
    }

    /** Speaks the last text to its end and then closes. */
    public void closeAfterSpeech() {
        closing = true;
    }

    private synchronized String takeNextText() {
        String text = nextText;
        nextText = null;
        return text;
    }

    private void run() {
        Process.setThreadPriority(Process.THREAD_PRIORITY_URGENT_AUDIO);
        VoiceFiles files;
        try {
            files = new VoiceFiles(name -> context.getAssets().open("voice/" + name));
        } catch (IOException e) {
            Log.e(TAG, "could not read the voice files", e);
            setState(State.NO_VOICE);
            return;
        }
        boolean finished = false;
        while (!closed && !finished) {
            AudioTrack track = null;
            try {
                track = openTrack();
                setState(State.READY);
                finished = play(track, files);
            } catch (RuntimeException e) {
                // For example when no sound output is available. Try again later.
                Log.e(TAG, "sound output failed", e);
                setState(State.NO_VOICE);
            } finally {
                if (track != null) {
                    track.release();
                }
            }
            if (!closed && !finished) {
                if (closing) {
                    break;
                }
                try {
                    Thread.sleep(RETRY_MILLIS);
                } catch (InterruptedException e) {
                    break;
                }
            }
        }
        audioManager.abandonAudioFocusRequest(focus);
    }

    private AudioTrack openTrack() {
        AudioTrack track = new AudioTrack.Builder()
                .setAudioAttributes(AUDIO)
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setTransferMode(AudioTrack.MODE_STREAM)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .setBufferSizeInBytes(AudioTrack.getMinBufferSize(SAMPLE_RATE,
                        AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT))
                .build();
        track.setBufferSizeInFrames(START_BUFFER_FRAMES);
        writtenFrames = 0;
        underruns = 0;
        startReported = true;
        endClip();
        track.play();
        return track;
    }

    /** Returns true after the last text, or false if the output must be opened again. */
    private boolean play(AudioTrack track, VoiceFiles files) {
        short[] chunk = new short[CHUNK_FRAMES];
        AudioTimestamp time = new AudioTimestamp();
        int silentChunks = 0;
        while (!closed) {
            String text = takeNextText();
            if (text != null) {
                startClip(text, files);
                silentChunks = 0;
            }
            fill(chunk);
            int written = track.write(chunk, 0, chunk.length);
            if (written < 0) {
                Log.w(TAG, "sound output lost: " + written);
                return false;
            }
            writtenFrames += written;
            if (!startReported) {
                reportStart(track, time);
            }
            if (clip == null && closing && ++silentChunks > LAST_SILENT_CHUNKS) {
                return true;
            }
            if (track.getUnderrunCount() > underruns) {
                // The device is busy. A slightly larger buffer avoids gaps in the sound.
                underruns = track.getUnderrunCount();
                track.setBufferSizeInFrames(track.getBufferSizeInFrames() + CHUNK_FRAMES);
            }
        }
        return true;
    }

    private void startClip(String text, VoiceFiles files) {
        endClip();
        startReported = true;
        if (text.isEmpty()) {
            return;
        }
        clip = files.find(text);
        if (clip == null) {
            Log.e(TAG, "not recorded: " + text);
            return;
        }
        clipText = text;
        clipPosition = 0;
        clipStartFrame = writtenFrames;
        startReported = false;
        audioManager.requestAudioFocus(focus);
    }

    private void endClip() {
        if (clip != null) {
            clip = null;
            audioManager.abandonAudioFocusRequest(focus);
        }
    }

    /** Converts the recording to the sample rate of the output. Without a text it is silent. */
    private void fill(short[] chunk) {
        for (int i = 0; i < chunk.length; i++) {
            if (clip != null && clipPosition >= clip.samples.length - 1) {
                endClip();
            }
            if (clip == null) {
                chunk[i] = 0;
                continue;
            }
            int index = (int) clipPosition;
            double part = clipPosition - index;
            chunk[i] = (short) (clip.samples[index] * (1 - part) + clip.samples[index + 1] * part);
            clipPosition += (double) clip.sampleRate / SAMPLE_RATE;
        }
    }

    private void reportStart(AudioTrack track, AudioTimestamp time) {
        if (track.getTimestamp(time) && time.framePosition > clipStartFrame) {
            startReported = true;
            String text = clipText;
            long nanos = time.nanoTime
                    - (time.framePosition - clipStartFrame) * 1_000_000_000L / SAMPLE_RATE;
            handler.post(() -> {
                if (!closed) {
                    listener.onSpeechStarted(text, nanos);
                }
            });
        }
    }

    private void setState(State newState) {
        handler.post(() -> {
            if (!closed && newState != state) {
                state = newState;
                listener.onStateChanged(newState);
            }
        });
    }
}
