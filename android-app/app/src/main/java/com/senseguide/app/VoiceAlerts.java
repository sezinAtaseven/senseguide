package com.senseguide.app;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTimestamp;
import android.media.AudioTrack;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.util.Log;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Speaks Turkish texts without a network. It uses a Turkish voice of the device if one is
 * installed. If not, it plays the recorded texts of the app.
 * Use this class only on the main thread.
 */
public final class VoiceAlerts {
    public enum State { STARTING, READY, NO_VOICE }

    public interface Listener {
        void onStateChanged(State state);

        /** Called after a text started. The time is the start of the sound if it is known. */
        void onSpeechStarted(String text, long nanos);
    }

    private static final String TAG = "SenseGuideVoice";
    private static final String WARM_UP = "warm-up";
    private static final long START_CHECK_MILLIS = 5;
    private static final int MAX_START_CHECKS = 200;

    private static final AudioAttributes AUDIO = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ASSISTANCE_NAVIGATION_GUIDANCE)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build();

    private final Context context;
    private final Listener listener;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final List<String> triedEngines = new ArrayList<>();
    private TextToSpeech speech;
    private boolean speechReady;
    private boolean speechMissing;
    private VoiceFiles files;
    private boolean filesMissing;
    private AudioTrack track;
    private State state = State.STARTING;
    private boolean closed;

    public VoiceAlerts(Context context, Listener listener) {
        this.context = context.getApplicationContext();
        this.listener = listener;
        open(null);
        new Thread(this::loadFiles, "voice-files").start();
    }

    public State getState() {
        return state;
    }

    /** Speaks now. A text that is still being spoken is stopped, so old alerts never wait. */
    public void speak(String text) {
        stop();
        if (speechReady) {
            speak(text, text, 1);
        } else if (files != null) {
            play(text);
        }
    }

    public void stop() {
        speech.stop();
        if (track != null) {
            track.release();
            track = null;
        }
    }

    public void close() {
        closed = true;
        stop();
        speech.shutdown();
    }

    private void loadFiles() {
        VoiceFiles loaded = null;
        try {
            loaded = new VoiceFiles(name -> context.getAssets().open("voice/" + name));
        } catch (IOException e) {
            Log.e(TAG, "could not read the recorded texts", e);
        }
        VoiceFiles result = loaded;
        handler.post(() -> {
            files = result;
            filesMissing = result == null;
            updateState();
        });
    }

    private void play(String text) {
        VoiceFiles.Clip clip = files.find(text);
        if (clip == null) {
            Log.e(TAG, "not recorded: " + text);
            return;
        }
        AudioTrack created = new AudioTrack.Builder()
                .setAudioAttributes(AUDIO)
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(clip.sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(clip.samples.length)
                .build();
        track = created;
        if (created.write(clip.samples, 0, clip.samples.length) != clip.samples.length) {
            Log.e(TAG, "could not play: " + text);
            stop();
            return;
        }
        created.play();
        checkStart(created, text, MAX_START_CHECKS);
    }

    /** Finds the time when the first sample left the device. */
    private void checkStart(AudioTrack playing, String text, int checksLeft) {
        if (closed || track != playing) {
            return;
        }
        AudioTimestamp time = new AudioTimestamp();
        if (playing.getTimestamp(time) && time.framePosition > 0) {
            listener.onSpeechStarted(text, time.nanoTime
                    - time.framePosition * 1_000_000_000L / playing.getSampleRate());
        } else if (checksLeft > 0) {
            handler.postDelayed(() -> checkStart(playing, text, checksLeft - 1),
                    START_CHECK_MILLIS);
        } else {
            Log.w(TAG, "start time not known: " + text);
        }
    }

    private void open(String engine) {
        TextToSpeech[] created = new TextToSpeech[1];
        created[0] = new TextToSpeech(context, status -> handler.post(() -> {
            if (!closed && speech == created[0]) {
                onEngineReady(status);
            }
        }), engine);
        speech = created[0];
    }

    private void onEngineReady(int status) {
        Voice voice = status == TextToSpeech.SUCCESS ? findOfflineTurkishVoice() : null;
        if (voice == null || speech.setVoice(voice) != TextToSpeech.SUCCESS) {
            tryNextEngine();
            return;
        }
        Log.i(TAG, "voice " + voice.getName());
        speech.setAudioAttributes(AUDIO);
        speech.setOnUtteranceProgressListener(new UtteranceProgressListener() {
            @Override
            public void onStart(String id) {
                long nanos = System.nanoTime();
                handler.post(() -> {
                    if (!closed && !id.equals(WARM_UP)) {
                        listener.onSpeechStarted(id, nanos);
                    }
                });
            }

            @Override
            public void onDone(String id) {
                // Nothing to do.
            }

            @Override
            public void onError(String id) {
                Log.e(TAG, "could not speak: " + id);
            }
        });
        // The first text is slow because the engine loads the voice. This one is silent.
        speak("Hazır", WARM_UP, 0);
        speechReady = true;
        updateState();
    }

    /**
     * An engine can say that it supports Turkish even when the voice was never downloaded.
     * So the voice itself must be checked.
     */
    private Voice findOfflineTurkishVoice() {
        Set<Voice> voices = speech.getVoices();
        Voice best = null;
        if (voices != null) {
            for (Voice voice : voices) {
                Set<String> features = voice.getFeatures();
                if (voice.getLocale().getLanguage().equals("tr")
                        && !voice.isNetworkConnectionRequired()
                        && (features == null || !features.contains(
                                TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED))
                        && (best == null || voice.getName().compareTo(best.getName()) < 0)) {
                    best = voice;
                }
            }
        }
        return best;
    }

    private void tryNextEngine() {
        triedEngines.add(speech.getDefaultEngine());
        for (TextToSpeech.EngineInfo info : speech.getEngines()) {
            if (!triedEngines.contains(info.name)) {
                triedEngines.add(info.name);
                speech.shutdown();
                open(info.name);
                return;
            }
        }
        Log.i(TAG, "no Turkish voice on the device, using the recorded texts");
        speechMissing = true;
        updateState();
    }

    private void speak(String text, String id, float volume) {
        Bundle settings = new Bundle();
        settings.putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, volume);
        speech.speak(text, TextToSpeech.QUEUE_FLUSH, settings, id);
    }

    private void updateState() {
        State newState = speechReady || files != null ? State.READY
                : speechMissing && filesMissing ? State.NO_VOICE : State.STARTING;
        if (!closed && newState != state) {
            state = newState;
            listener.onStateChanged(newState);
        }
    }
}
