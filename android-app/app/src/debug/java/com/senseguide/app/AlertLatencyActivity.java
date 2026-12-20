package com.senseguide.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Measures the delay until the voice alert starts. Only in debug builds.
 * Point the ESP32-CAM at the middle of this screen. The screen is gray and then shows an
 * object. The test measures the time until the first frame with a detection arrives and is
 * processed, until the decision engine gives an alert and until the voice starts.
 */
public final class AlertLatencyActivity extends Activity implements CameraStream.Listener {
    private static final String TAG = "SenseGuideLatency";
    private static final int DEFAULT_TESTS = 14;
    private static final long EMPTY_MILLIS = 2000;
    private static final long OBJECT_MILLIS = 2500;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LatestFrame latestFrame = new LatestFrame();
    private CameraStream stream;
    private Thread detectionThread;
    private VoiceAlerts voice;
    private ObjectView view;
    private volatile boolean stopped;
    private int tests;
    private int maxTests;
    // Guarded by this.
    private DecisionEngine engine = new DecisionEngine();
    private boolean objectShown;
    private long shownNanos;
    private long arrivedNanos;
    private long detectedNanos;
    private long alertNanos;

    private final class ObjectView extends View {
        private final Bitmap photo;
        private final Rect part = new Rect();
        private final Rect place = new Rect();
        private boolean visible;

        private ObjectView(Context context, Bitmap photo) {
            super(context);
            this.photo = photo;
            // The armchair of the test photo.
            part.set(photo.getWidth() * 30 / 100, photo.getHeight() * 13 / 100,
                    photo.getWidth() * 85 / 100, photo.getHeight() * 41 / 100);
        }

        private void setVisible(boolean visible) {
            this.visible = visible;
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            canvas.drawColor(Color.rgb(90, 90, 85));
            if (!visible) {
                return;
            }
            int height = getHeight();
            int width = height * part.width() / part.height();
            int left = (getWidth() - width) / 2;
            place.set(left, 0, left + width, height);
            canvas.drawBitmap(photo, part, place, null);
            synchronized (AlertLatencyActivity.this) {
                if (shownNanos == 0) {
                    shownNanos = System.nanoTime();
                    objectShown = true;
                }
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        // Full brightness only for this screen. The setting of the device does not change.
        WindowManager.LayoutParams window = getWindow().getAttributes();
        window.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_FULL;
        getWindow().setAttributes(window);
        maxTests = getIntent().getIntExtra("tests", DEFAULT_TESTS);
        String address = getIntent().getStringExtra("camera");
        String url = address == null ? null : CameraAddress.toStreamUrl(address);
        Bitmap photo = null;
        try (InputStream input = getAssets().open("photo.jpg")) {
            photo = BitmapFactory.decodeStream(input);
        } catch (IOException e) {
            Log.e(TAG, "No test photo", e);
        }
        if (url == null || photo == null) {
            Log.e(TAG, "Start with: --es camera <address>");
            finish();
            return;
        }
        view = new ObjectView(this, photo);
        setContentView(view);
        voice = new VoiceAlerts(this, new VoiceAlerts.Listener() {
            @Override
            public void onStateChanged(VoiceAlerts.State state) {
                Log.i(TAG, "voice " + state);
            }

            @Override
            public void onSpeechStarted(String text, long nanos) {
                report(nanos);
            }
        });
        stream = new CameraStream(url, latestFrame, this);
        detectionThread = new Thread(this::detect, "detection");
        detectionThread.start();
        stream.start();
        handler.postDelayed(this::showEmpty, 3000);
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopped = true;
        handler.removeCallbacksAndMessages(null);
        if (stream != null) {
            stream.stop();
            detectionThread.interrupt();
            voice.close();
        }
        finish();
    }

    private void showEmpty() {
        synchronized (this) {
            if (objectShown && alertNanos == 0) {
                Log.w(TAG, "MISSED object " + tests + (detectedNanos == 0
                        ? ", not detected" : ", detected but no alert"));
            }
            objectShown = false;
            shownNanos = 0;
            detectedNanos = 0;
            alertNanos = 0;
        }
        view.setVisible(false);
        if (++tests > maxTests) {
            Log.i(TAG, "DONE");
            finish();
            return;
        }
        // A changing interval avoids a fixed rhythm with the camera frames.
        handler.postDelayed(this::showObject, EMPTY_MILLIS + (tests * 37) % 200);
    }

    private void showObject() {
        synchronized (this) {
            // A new engine, so the alert is not stopped as a repeated one. It must not start
            // earlier, because late frames can still show the last object.
            engine = new DecisionEngine();
        }
        view.setVisible(true);
        handler.postDelayed(this::showEmpty, OBJECT_MILLIS);
    }

    private void detect() {
        try (ObjectDetector detector = new ObjectDetector(this)) {
            while (!stopped) {
                Frame frame = latestFrame.take();
                Bitmap image = CameraImage.decode(frame.jpeg);
                if (image == null) {
                    continue;
                }
                // Other objects near the tablet must not change the result.
                List<DetectedObject> detections = new ArrayList<>(
                        detector.detect(image, DecisionEngine.WEAK_CONFIDENCE));
                detections.removeIf(d -> !d.label.equals("couch") && !d.label.equals("chair"));
                decide(frame, image, detections);
            }
        } catch (InterruptedException e) {
            // The test was stopped.
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Test failed", e);
        }
    }

    private synchronized void decide(Frame frame, Bitmap image, List<DetectedObject> detections) {
        DecisionEngine.Alert alert = engine.update(detections, image.getWidth(),
                image.getHeight(), frame.receivedNanos / 1_000_000);
        if (!objectShown || frame.receivedNanos < shownNanos) {
            return;
        }
        StringBuilder found = new StringBuilder();
        for (DetectedObject d : detections) {
            found.append(String.format(Locale.US, " %s %.2f height %.2f", d.label, d.confidence,
                    (d.bottom - d.top) / image.getHeight()));
        }
        Log.d(TAG, String.format(Locale.US, "FRAME %.0f%s",
                (frame.receivedNanos - shownNanos) / 1e6, found));
        if (detectedNanos == 0 && detections.stream().anyMatch(
                d -> d.confidence >= ObjectDetector.MIN_CONFIDENCE)) {
            arrivedNanos = frame.receivedNanos;
            detectedNanos = System.nanoTime();
        }
        if (alert != null && alertNanos == 0) {
            alertNanos = System.nanoTime();
            Log.i(TAG, String.format(Locale.US, "ALERT detected=%.0f alert=%.0f %s",
                    (detectedNanos - shownNanos) / 1e6, (alertNanos - shownNanos) / 1e6,
                    alert.text));
            handler.post(() -> voice.speak(alert.text));
        }
    }

    private synchronized void report(long speechNanos) {
        if (alertNanos != 0) {
            Log.i(TAG, String.format(Locale.US, "VOICE arrived=%.0f detected=%.0f alert=%.0f "
                            + "speech=%.0f", (arrivedNanos - shownNanos) / 1e6,
                    (detectedNanos - shownNanos) / 1e6, (alertNanos - shownNanos) / 1e6,
                    (speechNanos - shownNanos) / 1e6));
        }
    }

    @Override
    public void onConnected() {
        Log.i(TAG, "connected");
    }

    @Override
    public void onFrame(Frame frame, boolean droppedOlder) {
        // The detection thread takes the newest frame.
    }

    @Override
    public void onDisconnected(String reason) {
        Log.w(TAG, "disconnected: " + reason);
    }
}
