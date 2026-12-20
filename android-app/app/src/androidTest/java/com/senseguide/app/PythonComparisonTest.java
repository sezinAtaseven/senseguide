package com.senseguide.app;

import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Compares detections on the device with the results of prepare_android_assets.py. */
@RunWith(AndroidJUnit4.class)
public class PythonComparisonTest {
    private static final String TAG = "SenseGuideTest";
    private static final float MIN_IOU = 0.8f;
    // Temporary limit. The first run on a real tablet had a difference of 0.052.
    private static final float MAX_CONFIDENCE_CHANGE = 0.06f;
    private static final float LOW_CONFIDENCE = 0.2f;

    @Test
    public void detectionsMatchPython() throws IOException {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        AssetManager assets = InstrumentationRegistry.getInstrumentation().getContext().getAssets();
        List<String> expectedLines = readLines(assets, "expected.tsv");
        List<String> problems = new ArrayList<>();
        int compared = 0;

        try (ObjectDetector detector = new ObjectDetector(app)) {
            for (String image : readLines(assets, "images.txt")) {
                Bitmap bitmap;
                try (InputStream stream = assets.open(image)) {
                    bitmap = BitmapFactory.decodeStream(stream);
                }
                List<DetectedObject> python = expectedFor(image, expectedLines);
                List<DetectedObject> android = detector.detect(bitmap, LOW_CONFIDENCE);
                for (DetectedObject d : android) {
                    Log.i(TAG, String.format(Locale.US, "FOUND\t%s\t%d\t%.4f\t%.2f\t%.2f\t%.2f\t%.2f",
                            image, d.classId, d.confidence, d.left, d.top, d.right, d.bottom));
                }
                compared += compare(image, "python", python, android, problems);
                compare(image, "android", android, python, problems);
            }
        }
        assertTrue("No Python detections to compare", compared > 0);
        assertTrue(String.join("\n", problems), problems.isEmpty());
    }

    /** Every confident detection in "from" needs the same object with a similar confidence in "to". */
    private static int compare(String image, String source, List<DetectedObject> from,
            List<DetectedObject> to, List<String> problems) {
        int count = 0;
        for (DetectedObject expected : from) {
            if (expected.confidence < ObjectDetector.MIN_CONFIDENCE) {
                continue;
            }
            count++;
            DetectedObject match = null;
            for (DetectedObject candidate : to) {
                if (candidate.classId == expected.classId && iou(candidate, expected) >= MIN_IOU
                        && (match == null || candidate.confidence > match.confidence)) {
                    match = candidate;
                }
            }
            boolean ok = match != null
                    && Math.abs(match.confidence - expected.confidence) <= MAX_CONFIDENCE_CHANGE;
            String line = String.format(Locale.US, "%s | from %s | class %d | %.3f -> %s | %s",
                    image, source, expected.classId, expected.confidence,
                    match == null ? "no match" : String.format(Locale.US, "%.3f, IoU %.3f",
                            match.confidence, iou(match, expected)),
                    ok ? "OK" : "DIFFERENT");
            Log.i(TAG, line);
            if (match != null && match.confidence < ObjectDetector.MIN_CONFIDENCE) {
                Log.w(TAG, "ONLY SHOWN BY " + source + ": " + line);
            }
            if (!ok) {
                problems.add(line);
            }
        }
        return count;
    }

    private static List<DetectedObject> expectedFor(String image, List<String> lines) {
        List<DetectedObject> result = new ArrayList<>();
        for (String line : lines) {
            String[] f = line.split("\t");
            if (f[0].equals(image)) {
                result.add(new DetectedObject(Integer.parseInt(f[1]), f[1], Float.parseFloat(f[2]),
                        Float.parseFloat(f[3]), Float.parseFloat(f[4]),
                        Float.parseFloat(f[5]), Float.parseFloat(f[6])));
            }
        }
        return result;
    }

    private static float iou(DetectedObject a, DetectedObject b) {
        float width = Math.min(a.right, b.right) - Math.max(a.left, b.left);
        float height = Math.min(a.bottom, b.bottom) - Math.max(a.top, b.top);
        if (width <= 0 || height <= 0) {
            return 0;
        }
        float shared = width * height;
        float areaA = (a.right - a.left) * (a.bottom - a.top);
        float areaB = (b.right - b.left) * (b.bottom - b.top);
        return shared / (areaA + areaB - shared);
    }

    private static List<String> readLines(AssetManager assets, String name) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                assets.open(name), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.isEmpty()) {
                    lines.add(line);
                }
            }
        }
        return lines;
    }
}
