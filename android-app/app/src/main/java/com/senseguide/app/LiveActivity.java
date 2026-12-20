package com.senseguide.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Shows the live camera stream with detections and warns the user about obstacles. */
public final class LiveActivity extends Activity {
    private static final String TAG = "SenseGuideLive";
    private static final String ADDRESS_KEY = "camera_address";
    private static final String RUNNING_KEY = "running";
    private static final String MUTED_KEY = "muted";
    private static final long STATS_INTERVAL_MILLIS = 2000;
    private static final long LATE_CHECK_MILLIS = 250;
    private static final long LATE_NANOS = 1_000_000_000L;
    private static final long ALERT_SHOWN_MILLIS = 3000;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable showStats = this::showStats;
    private final Runnable checkLateImage = this::checkLateImage;
    private final Runnable clearAlert = this::clearAlert;
    private SharedPreferences settings;
    private EditText addressField;
    private Button connectButton;
    private TextView statusText;
    private TextView statsText;
    private DetectionView photoView;
    private TextView alertText;
    private TextView soundText;
    private Button muteButton;
    private VoiceAlerts voice;
    private boolean muted;
    /** True while the user wants to use the camera, also when the app is in the background. */
    private boolean running;
    private Session session;

    /** One connection with its threads. Results of an old session are ignored. */
    private final class Session implements CameraStream.Listener {
        private final LatestFrame latestFrame = new LatestFrame();
        private final LiveStats stats = new LiveStats(System.nanoTime());
        private final FrameClock frameClock = new FrameClock();
        private final DecisionEngine decisionEngine = new DecisionEngine();
        private final CameraMonitor monitor = new CameraMonitor();
        private final CameraStream stream;
        private final Thread detectionThread = new Thread(this::detect, "detection");
        private volatile boolean stopped;
        private volatile boolean connected;
        // The fields below are used only on the main thread.
        private int disconnections;
        private long lastShownNanos;
        private boolean late;

        private Session(String url) {
            stream = new CameraStream(url, latestFrame, this);
        }

        private void start() {
            detectionThread.start();
            stream.start();
        }

        private void stop() {
            stopped = true;
            stream.stop();
            detectionThread.interrupt();
        }

        @Override
        public void onConnected() {
            connected = true;
            stats.connectionStarted();
            frameClock.connectionStarted();
            Log.i(TAG, "connected");
            post(() -> {
                showConnected();
                tell(monitor.connected(nowMillis()));
            });
        }

        @Override
        public void onFrame(Frame frame, boolean droppedOlder) {
            stats.frameReceived(frame, droppedOlder);
        }

        @Override
        public void onDisconnected(String reason) {
            boolean wasConnected = connected;
            connected = false;
            Log.w(TAG, (wasConnected ? "disconnected: " : "no connection: ") + reason);
            post(() -> {
                if (wasConnected) {
                    disconnections++;
                }
                // An old image must not look like a live one.
                photoView.show(null, Collections.emptyList());
                statusText.setText(R.string.live_reconnecting);
                decisionEngine.clearFrames();
                tell(monitor.disconnected(nowMillis()));
            });
        }

        private void detect() {
            try (ObjectDetector detector = new ObjectDetector(LiveActivity.this)) {
                while (!stopped) {
                    Frame frame = latestFrame.take();
                    Bitmap image = CameraImage.decode(frame.jpeg);
                    if (image == null) {
                        Log.w(TAG, "damaged frame skipped");
                        continue;
                    }
                    // The decision engine also uses weak detections. The screen does not.
                    List<DetectedObject> all =
                            detector.detect(image, DecisionEngine.WEAK_CONFIDENCE);
                    List<DetectedObject> detections = new ArrayList<>(all);
                    detections.removeIf(d -> d.confidence < ObjectDetector.MIN_CONFIDENCE);
                    double inference = detector.getInferenceMillis();
                    Log.d(TAG, describe(detections));
                    post(() -> {
                        if (connected) {
                            photoView.show(image, detections);
                            lastShownNanos = System.nanoTime();
                            if (late) {
                                showConnected();
                            }
                            stats.frameProcessed(inference,
                                    (System.nanoTime() - frame.receivedNanos) / 1e6);
                            if (frameClock.isOld(frame, System.nanoTime())) {
                                // If only old frames come, the monitor says that the image froze.
                                Log.w(TAG, "old frame, no decision");
                            } else {
                                tell(monitor.frameProcessed(nowMillis()));
                                decide(frame, image, all);
                            }
                        }
                    });
                }
            } catch (InterruptedException e) {
                // The session was stopped.
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Detection failed", e);
                post(() -> {
                    running = false;
                    disconnect();
                    statusText.setText(getString(R.string.error, e.getMessage()));
                    say(getString(R.string.speech_error));
                });
            }
        }

        private void decide(Frame frame, Bitmap image, List<DetectedObject> detections) {
            DecisionEngine.Alert alert = decisionEngine.update(detections,
                    image.getWidth(), image.getHeight(), frame.receivedNanos / 1_000_000);
            if (alert != null) {
                Log.i(TAG, String.format(Locale.US, "ALERT %s (urgent=%b, %.0f ms after the frame)",
                        alert.text, alert.urgent,
                        (System.nanoTime() - frame.receivedNanos) / 1e6));
                showAlert(alert);
                say(alert.text);
            }
        }

        /** Tells the user about a change of the camera connection. */
        private void tell(CameraMonitor.Message message) {
            if (message == null) {
                return;
            }
            Log.i(TAG, "CAMERA " + message);
            int text;
            switch (message) {
                case CONNECTED:
                    text = R.string.speech_connected;
                    break;
                case RESUMED:
                    text = R.string.speech_resumed;
                    break;
                case FROZEN:
                    text = R.string.speech_frozen;
                    break;
                case LOST:
                    text = R.string.speech_lost;
                    break;
                default:
                    text = R.string.speech_unreachable;
                    break;
            }
            say(getString(text));
            handler.removeCallbacks(clearAlert);
            if (monitor.isLive()) {
                clearAlert();
            } else {
                showNoImage(true);
            }
        }

        private void showConnected() {
            late = false;
            lastShownNanos = System.nanoTime();
            statusText.setText(R.string.live_connected);
        }

        private void checkLateImage() {
            if (connected && !late && System.nanoTime() - lastShownNanos > LATE_NANOS) {
                late = true;
                statusText.setText(R.string.live_late);
            }
            tell(monitor.check(nowMillis()));
        }

        private void post(Runnable action) {
            handler.post(() -> {
                if (session == this) {
                    action.run();
                }
            });
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_live);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        addressField = findViewById(R.id.address);
        connectButton = findViewById(R.id.connect);
        statusText = findViewById(R.id.status);
        statsText = findViewById(R.id.stats);
        photoView = findViewById(R.id.camera);
        alertText = findViewById(R.id.alert);
        soundText = findViewById(R.id.sound);
        muteButton = findViewById(R.id.mute);
        muteButton.setOnClickListener(view -> setMuted(!muted));
        // The volume keys change the volume of the alerts.
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        settings = getPreferences(MODE_PRIVATE);
        addressField.setText(settings.getString(ADDRESS_KEY, ""));
        connectButton.setOnClickListener(view -> {
            running = session == null;
            if (running) {
                connect();
            } else {
                disconnect();
                say(getString(R.string.speech_stopped));
            }
        });
        if (savedInstanceState == null) {
            // Nobody should have to find a button first, so the app starts with the last address.
            running = settings.contains(ADDRESS_KEY);
        } else {
            running = savedInstanceState.getBoolean(RUNNING_KEY);
            muted = savedInstanceState.getBoolean(MUTED_KEY);
        }
        showMuteButton();
        arrange(getResources().getConfiguration());
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        arrange(configuration);
    }

    /** Puts the controls and the picture side by side on a wide screen. */
    private void arrange(Configuration configuration) {
        boolean wide = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE;
        this.<LinearLayout>findViewById(R.id.root)
                .setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        arrange(findViewById(R.id.controls), wide, wide ? 1 : 2);
        arrange(findViewById(R.id.preview), wide, 1);
    }

    private static void arrange(View part, boolean wide, float weight) {
        int full = ViewGroup.LayoutParams.MATCH_PARENT;
        part.setLayoutParams(new LinearLayout.LayoutParams(
                wide ? 0 : full, wide ? full : 0, weight));
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean(RUNNING_KEY, running);
        state.putBoolean(MUTED_KEY, muted);
    }

    @Override
    protected void onStart() {
        super.onStart();
        voice = new VoiceAlerts(this, new VoiceAlerts.Listener() {
            @Override
            public void onStateChanged(VoiceAlerts.State state) {
                showSound();
            }

            @Override
            public void onSpeechStarted(String text, long nanos) {
                Log.i(TAG, "SPEECH started: " + text);
            }
        });
        showSound();
        if (running) {
            connect();
        }
    }

    /**
     * The camera stops when the app is not visible, for example after the screen is locked.
     * The user must know this, because there are no alerts until the app is open again.
     */
    @Override
    protected void onStop() {
        if (session != null && !isChangingConfigurations()) {
            disconnect();
            say(getString(R.string.speech_stopped));
            voice.closeAfterSpeech();
        } else {
            disconnect();
            voice.close();
        }
        super.onStop();
    }

    private static String describe(List<DetectedObject> detections) {
        StringBuilder text = new StringBuilder("OBJECTS");
        for (DetectedObject d : detections) {
            text.append(String.format(Locale.US, " [%s %.2f]", d.label, d.confidence));
        }
        return text.toString();
    }

    private void connect() {
        String address = addressField.getText().toString().trim();
        String url = CameraAddress.toStreamUrl(address);
        if (url == null) {
            running = false;
            addressField.setError(getString(R.string.live_wrong_address));
            addressField.requestFocus();
            say(getString(R.string.speech_address));
            return;
        }
        settings.edit().putString(ADDRESS_KEY, address).apply();
        // The keyboard would cover the camera image.
        getSystemService(InputMethodManager.class)
                .hideSoftInputFromWindow(addressField.getWindowToken(), 0);
        addressField.setEnabled(false);
        connectButton.setText(R.string.live_stop);
        statusText.setText(R.string.live_connecting);
        say(getString(R.string.speech_connecting));
        session = new Session(url);
        session.start();
        handler.postDelayed(showStats, STATS_INTERVAL_MILLIS);
        handler.postDelayed(checkLateImage, LATE_CHECK_MILLIS);
    }

    private void disconnect() {
        if (session == null) {
            return;
        }
        session.stop();
        session = null;
        handler.removeCallbacks(showStats);
        handler.removeCallbacks(checkLateImage);
        photoView.show(null, Collections.emptyList());
        addressField.setEnabled(true);
        connectButton.setText(R.string.live_connect);
        statusText.setText(R.string.live_stopped);
        statsText.setText("");
        handler.removeCallbacks(clearAlert);
        showNoImage(false);
        voice.stop();
    }

    private void setMuted(boolean newMuted) {
        muted = newMuted;
        voice.speak(getString(muted ? R.string.speech_muted : R.string.speech_unmuted));
        showMuteButton();
        showSound();
    }

    private void showMuteButton() {
        muteButton.setText(muted ? R.string.alert_unmute : R.string.alert_mute);
    }

    private void say(String text) {
        if (!muted) {
            voice.speak(text);
        }
    }

    private void showAlert(DecisionEngine.Alert alert) {
        alertText.setText(alert.text);
        setAlertColors(alert.urgent ? R.color.card_urgent : R.color.card, R.color.text);
        handler.removeCallbacks(clearAlert);
        handler.postDelayed(clearAlert, ALERT_SHOWN_MILLIS);
    }

    private void clearAlert() {
        alertText.setText(R.string.alert_none);
        setAlertColors(R.color.card, R.color.text);
    }

    private void showNoImage(boolean problem) {
        alertText.setText(R.string.alert_no_image);
        setAlertColors(problem ? R.color.card_problem : R.color.card,
                problem ? R.color.text_dark : R.color.text);
    }

    private void setAlertColors(int card, int text) {
        alertText.setBackgroundTintList(getColorStateList(card));
        alertText.setTextColor(getColor(text));
    }

    /** Shows why the user may not hear an alert. */
    private void showSound() {
        int text;
        if (voice.getState() == VoiceAlerts.State.STARTING) {
            text = R.string.sound_starting;
        } else if (voice.getState() == VoiceAlerts.State.NO_VOICE) {
            text = R.string.sound_missing;
        } else if (muted) {
            text = R.string.sound_muted;
        } else if (getSystemService(AudioManager.class)
                .getStreamVolume(AudioManager.STREAM_MUSIC) == 0) {
            text = R.string.sound_zero;
        } else {
            text = R.string.sound_ready;
        }
        String message = getString(text);
        if (!message.contentEquals(soundText.getText())) {
            soundText.setText(message);
        }
    }

    private static long nowMillis() {
        return System.nanoTime() / 1_000_000;
    }

    private void checkLateImage() {
        session.checkLateImage();
        handler.postDelayed(checkLateImage, LATE_CHECK_MILLIS);
    }

    private void showStats() {
        showSound();
        LiveStats.Snapshot s = session.stats.takeSnapshot(System.nanoTime());
        statsText.setText(s.appDelayMillis < 0 ? "" : getString(R.string.live_stats,
                s.processedFps, s.inferenceMillis, s.appDelayMillis, session.disconnections));
        Log.i(TAG, String.format(Locale.US, "STATS received=%.1f processed=%.1f dropped=%d "
                        + "inference=%.1f delay=%.1f maxDelay=%.1f maxGap=%.0f",
                s.receivedFps, s.processedFps, s.dropped, s.inferenceMillis, s.appDelayMillis,
                s.maxAppDelayMillis, s.maxGapMillis));
        handler.postDelayed(showStats, STATS_INTERVAL_MILLIS);
    }
}
