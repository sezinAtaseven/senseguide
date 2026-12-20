package com.senseguide.app;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.WindowManager;

import java.io.IOException;
import java.util.Locale;

/**
 * Measures the real end-to-end delay. Only in debug builds.
 * Point the ESP32-CAM at this screen. One half of the screen is black and the other half
 * is white. The halves change places, and the test waits until the change is visible in a
 * processed camera frame. The total brightness stays the same, so the automatic exposure
 * of the camera does not hide the change.
 */
public final class LatencyActivity extends Activity implements CameraStream.Listener {
    private static final String TAG = "SenseGuideLatency";
    private static final int FIRST_CHANGES = 4;
    private static final int CHANGES = 34;
    private static final long CHANGE_MILLIS = 2000;
    private static final int GRID = 16;
    private static final double MIN_DIFFERENCE = 12;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final LatestFrame latestFrame = new LatestFrame();
    private CameraStream stream;
    private Thread detectionThread;
    private volatile boolean stopped;
    private HalvesView view;

    private int changes;
    // Guarded by this.
    private boolean swapped;
    private boolean waiting;
    private long changedNanos;
    private double[] currentImage;
    private double[] normalImage;
    private double[] swappedImage;

    private final class HalvesView extends View {
        private final Paint paint = new Paint();
        private boolean showsSwapped;

        private HalvesView(Context context) {
            super(context);
        }

        @Override
        protected void onDraw(Canvas canvas) {
            boolean target;
            synchronized (LatencyActivity.this) {
                target = swapped;
            }
            canvas.drawColor(target ? Color.WHITE : Color.BLACK);
            paint.setColor(target ? Color.BLACK : Color.WHITE);
            canvas.drawRect(0, 0, getWidth() / 2f, getHeight(), paint);
            if (target != showsSwapped) {
                showsSwapped = target;
                synchronized (LatencyActivity.this) {
                    changedNanos = System.nanoTime();
                    waiting = changes > FIRST_CHANGES;
                }
            }
        }
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        view = new HalvesView(this);
        setContentView(view);
        String address = getIntent().getStringExtra("camera");
        String url = address == null ? null : CameraAddress.toStreamUrl(address);
        if (url == null) {
            Log.e(TAG, "Start with: --es camera <address>");
            finish();
            return;
        }
        stream = new CameraStream(url, latestFrame, this);
        detectionThread = new Thread(this::detect, "detection");
        detectionThread.start();
        stream.start();
        handler.postDelayed(this::swapHalves, 3000);
    }

    @Override
    protected void onStop() {
        super.onStop();
        stopped = true;
        handler.removeCallbacksAndMessages(null);
        if (stream != null) {
            stream.stop();
            detectionThread.interrupt();
        }
        finish();
    }

    private void swapHalves() {
        synchronized (this) {
            if (waiting) {
                Log.w(TAG, "MISSED change " + changes);
            }
            waiting = false;
            // The last frame before a change shows how each state looks to the camera.
            if (swapped) {
                swappedImage = currentImage;
            } else {
                normalImage = currentImage;
            }
            swapped = !swapped;
        }
        if (++changes > CHANGES) {
            Log.i(TAG, "DONE");
            finish();
            return;
        }
        view.invalidate();
        // A changing interval avoids a fixed rhythm with the camera frames.
        handler.postDelayed(this::swapHalves, CHANGE_MILLIS + (changes * 37) % 200);
    }

    private void detect() {
        try (ObjectDetector detector = new ObjectDetector(this)) {
            while (!stopped) {
                Frame frame = latestFrame.take();
                Bitmap image = BitmapFactory.decodeByteArray(frame.jpeg, 0, frame.jpeg.length);
                if (image == null) {
                    continue;
                }
                detector.detect(image, ObjectDetector.MIN_CONFIDENCE);
                long ready = System.nanoTime();
                checkChange(frame, shrink(image), ready);
            }
        } catch (InterruptedException e) {
            // The test was stopped.
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Test failed", e);
        }
    }

    private synchronized void checkChange(Frame frame, double[] image, long readyNanos) {
        currentImage = image;
        if (!waiting || frame.receivedNanos < changedNanos) {
            return;
        }
        if (normalImage == null || swappedImage == null
                || difference(normalImage, swappedImage) < MIN_DIFFERENCE) {
            waiting = false;
            Log.w(TAG, "The camera does not see the screen clearly");
            return;
        }
        boolean looksSwapped = difference(image, swappedImage) < difference(image, normalImage);
        if (looksSwapped == swapped) {
            waiting = false;
            Log.i(TAG, String.format(Locale.US, "LATENCY arrived=%.0f ready=%.0f",
                    (frame.receivedNanos - changedNanos) / 1e6,
                    (readyNanos - changedNanos) / 1e6));
        }
    }

    /** Brightness of a small grid of points. */
    private static double[] shrink(Bitmap image) {
        double[] result = new double[GRID * GRID];
        for (int i = 0; i < result.length; i++) {
            int x = (2 * (i % GRID) + 1) * image.getWidth() / (2 * GRID);
            int y = (2 * (i / GRID) + 1) * image.getHeight() / (2 * GRID);
            int pixel = image.getPixel(x, y);
            result[i] = (Color.red(pixel) + Color.green(pixel) + Color.blue(pixel)) / 3.0;
        }
        return result;
    }

    private static double difference(double[] a, double[] b) {
        double sum = 0;
        for (int i = 0; i < a.length; i++) {
            sum += Math.abs(a[i] - b[i]);
        }
        return sum / a.length;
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
