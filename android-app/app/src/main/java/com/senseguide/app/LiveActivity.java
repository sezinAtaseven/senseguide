package com.senseguide.app;

import android.app.Activity;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.EditText;
import android.widget.TextView;

import java.io.IOException;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/** Shows the live camera stream with detections. */
public final class LiveActivity extends Activity {
    private static final String TAG = "SenseGuideLive";
    private static final String ADDRESS_KEY = "camera_address";
    private static final long STATS_INTERVAL_MILLIS = 2000;
    private static final long LATE_CHECK_MILLIS = 250;
    private static final long LATE_NANOS = 1_000_000_000L;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable showStats = this::showStats;
    private final Runnable checkLateImage = this::checkLateImage;
    private SharedPreferences settings;
    private EditText addressField;
    private Button connectButton;
    private TextView statusText;
    private TextView statsText;
    private DetectionView photoView;
    private Session session;

    /** One connection with its threads. Results of an old session are ignored. */
    private final class Session implements CameraStream.Listener {
        private final LatestFrame latestFrame = new LatestFrame();
        private final LiveStats stats = new LiveStats(System.nanoTime());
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
            Log.i(TAG, "connected");
            post(this::showConnected);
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
                statusText.setText(getString(R.string.live_reconnecting, disconnections));
            });
        }

        private void detect() {
            try (ObjectDetector detector = new ObjectDetector(LiveActivity.this)) {
                while (!stopped) {
                    Frame frame = latestFrame.take();
                    Bitmap image = BitmapFactory.decodeByteArray(frame.jpeg, 0, frame.jpeg.length);
                    if (image == null) {
                        Log.w(TAG, "damaged frame skipped");
                        continue;
                    }
                    List<DetectedObject> detections =
                            detector.detect(image, ObjectDetector.MIN_CONFIDENCE);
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
                        }
                    });
                }
            } catch (InterruptedException e) {
                // The session was stopped.
            } catch (IOException | RuntimeException e) {
                Log.e(TAG, "Detection failed", e);
                post(() -> {
                    disconnect();
                    statusText.setText(getString(R.string.error, e.getMessage()));
                });
            }
        }

        private void showConnected() {
            late = false;
            lastShownNanos = System.nanoTime();
            statusText.setText(getString(R.string.live_connected, disconnections));
        }

        private void checkLateImage() {
            if (connected && !late && System.nanoTime() - lastShownNanos > LATE_NANOS) {
                late = true;
                statusText.setText(R.string.live_late);
            }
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
        settings = getPreferences(MODE_PRIVATE);
        addressField.setText(settings.getString(ADDRESS_KEY, ""));
        connectButton.setOnClickListener(view -> {
            if (session == null) {
                connect();
            } else {
                disconnect();
            }
        });
    }

    /** The camera stops when the app is not visible. */
    @Override
    protected void onStop() {
        disconnect();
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
            addressField.setError(getString(R.string.live_wrong_address));
            return;
        }
        settings.edit().putString(ADDRESS_KEY, address).apply();
        addressField.setEnabled(false);
        connectButton.setText(R.string.live_stop);
        statusText.setText(R.string.live_connecting);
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
    }

    private void checkLateImage() {
        session.checkLateImage();
        handler.postDelayed(checkLateImage, LATE_CHECK_MILLIS);
    }

    private void showStats() {
        LiveStats.Snapshot s = session.stats.takeSnapshot(System.nanoTime());
        statsText.setText(s.appDelayMillis < 0 ? "" : getString(R.string.live_stats,
                s.receivedFps, s.processedFps, s.inferenceMillis, s.appDelayMillis));
        Log.i(TAG, String.format(Locale.US, "STATS received=%.1f processed=%.1f dropped=%d "
                        + "inference=%.1f delay=%.1f maxDelay=%.1f maxGap=%.0f",
                s.receivedFps, s.processedFps, s.dropped, s.inferenceMillis, s.appDelayMillis,
                s.maxAppDelayMillis, s.maxGapMillis));
        handler.postDelayed(showStats, STATS_INTERVAL_MILLIS);
    }
}
