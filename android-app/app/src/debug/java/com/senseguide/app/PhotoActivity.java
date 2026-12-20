package com.senseguide.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Bundle;
import android.util.Log;
import android.widget.TextView;

import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Runs the model on one fixed photo and shows the result. */
public final class PhotoActivity extends Activity {
    private static final String TAG = "SenseGuide";
    private static final String PHOTO_FILE = "photo.jpg";
    private static final int WARM_UP_RUNS = 3;
    private static final int TIMED_RUNS = 20;

    private final ExecutorService worker = Executors.newSingleThreadExecutor();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_photo);
        findViewById(R.id.open_live).setOnClickListener(
                view -> startActivity(new Intent(this, LiveActivity.class)));
        worker.execute(this::detectPhoto);
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private void detectPhoto() {
        try (ObjectDetector detector = new ObjectDetector(this)) {
            Bitmap photo = loadPhoto();
            for (int i = 0; i < WARM_UP_RUNS; i++) {
                detector.detect(photo, ObjectDetector.MIN_CONFIDENCE);
            }
            double[] preprocess = new double[TIMED_RUNS];
            double[] inference = new double[TIMED_RUNS];
            List<DetectedObject> detections = null;
            for (int i = 0; i < TIMED_RUNS; i++) {
                detections = detector.detect(photo, ObjectDetector.MIN_CONFIDENCE);
                preprocess[i] = detector.getPreprocessMillis();
                inference[i] = detector.getInferenceMillis();
            }
            String text = describe(detections, median(preprocess), median(inference));
            Log.i(TAG, text);
            List<DetectedObject> result = detections;
            runOnUiThread(() -> {
                this.<DetectionView>findViewById(R.id.photo).show(photo, result);
                this.<TextView>findViewById(R.id.result).setText(text);
            });
        } catch (IOException | RuntimeException e) {
            Log.e(TAG, "Detection failed", e);
            runOnUiThread(() -> this.<TextView>findViewById(R.id.result)
                    .setText(getString(R.string.error, e.getMessage())));
        }
    }

    private Bitmap loadPhoto() throws IOException {
        try (InputStream stream = getAssets().open(PHOTO_FILE)) {
            Bitmap photo = BitmapFactory.decodeStream(stream);
            if (photo == null) {
                throw new IOException("Could not read " + PHOTO_FILE);
            }
            return photo;
        }
    }

    private String describe(List<DetectedObject> detections, double preprocess, double inference) {
        StringBuilder text = new StringBuilder(
                getString(R.string.timing, preprocess, inference, TIMED_RUNS));
        if (detections.isEmpty()) {
            text.append('\n').append(getString(R.string.no_detection));
        }
        for (DetectedObject d : detections) {
            text.append('\n').append(getString(R.string.detection_row,
                    d.label, d.confidence, d.left, d.top, d.right, d.bottom));
        }
        return text.toString();
    }

    private static double median(double[] values) {
        double[] sorted = values.clone();
        Arrays.sort(sorted);
        int middle = sorted.length / 2;
        return sorted.length % 2 == 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
    }
}
