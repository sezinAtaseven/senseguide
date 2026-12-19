package com.senseguide.app;

import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;

import org.tensorflow.lite.Interpreter;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Runs the YOLO26n LiteRT model. Use one instance from one thread at a time. */
public final class ObjectDetector implements AutoCloseable {
    public static final float MIN_CONFIDENCE = 0.4f;

    private static final String MODEL_FILE = "yolo26n_w8a32.tflite";
    private static final String LABEL_FILE = "labels.txt";
    private static final int INPUT_SIZE = 320;
    private static final int PIXELS = INPUT_SIZE * INPUT_SIZE;
    private static final int PADDING_COLOR = Color.rgb(114, 114, 114);

    private final Interpreter interpreter;
    private final List<String> labels;
    private final Bitmap inputBitmap =
            Bitmap.createBitmap(INPUT_SIZE, INPUT_SIZE, Bitmap.Config.ARGB_8888);
    private final Canvas inputCanvas = new Canvas(inputBitmap);
    private final Paint scalePaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final int[] pixels = new int[PIXELS];
    private final float[] values = new float[3 * PIXELS];
    private final FloatBuffer inputValues;
    private final ByteBuffer input;
    private final float[][][] output;
    private double preprocessMillis;
    private double inferenceMillis;

    public ObjectDetector(Context context) throws IOException {
        labels = readLabels(context);
        Interpreter.Options options = new Interpreter.Options();
        options.setNumThreads(4);
        interpreter = new Interpreter(loadModel(context), options);

        int[] inputShape = interpreter.getInputTensor(0).shape();
        int[] outputShape = interpreter.getOutputTensor(0).shape();
        if (!Arrays.equals(inputShape, new int[] {1, 3, INPUT_SIZE, INPUT_SIZE})
                || outputShape.length != 3 || outputShape[2] != 6) {
            interpreter.close();
            throw new IOException("Unexpected model shape: " + Arrays.toString(inputShape)
                    + " -> " + Arrays.toString(outputShape));
        }
        input = ByteBuffer.allocateDirect(values.length * Float.BYTES).order(ByteOrder.nativeOrder());
        inputValues = input.asFloatBuffer();
        output = new float[1][outputShape[1]][outputShape[2]];
    }

    public List<DetectedObject> detect(Bitmap image, float minConfidence) {
        long start = System.nanoTime();
        Letterbox letterbox = new Letterbox(image.getWidth(), image.getHeight(), INPUT_SIZE);
        fillInput(image, letterbox);
        long ready = System.nanoTime();
        interpreter.run(input, output);
        long end = System.nanoTime();
        preprocessMillis = (ready - start) / 1e6;
        inferenceMillis = (end - ready) / 1e6;
        return DetectionParser.parse(output[0], labels, letterbox, minConfidence);
    }

    public double getPreprocessMillis() {
        return preprocessMillis;
    }

    public double getInferenceMillis() {
        return inferenceMillis;
    }

    @Override
    public void close() {
        interpreter.close();
    }

    /** Writes RGB values from 0 to 1 in NCHW order: all red, then green, then blue. */
    private void fillInput(Bitmap image, Letterbox letterbox) {
        inputCanvas.drawColor(PADDING_COLOR);
        Rect target = new Rect(letterbox.padX, letterbox.padY,
                letterbox.padX + letterbox.width, letterbox.padY + letterbox.height);
        inputCanvas.drawBitmap(image, null, target, scalePaint);
        inputBitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);
        for (int i = 0; i < PIXELS; i++) {
            int pixel = pixels[i];
            values[i] = Color.red(pixel) / 255f;
            values[PIXELS + i] = Color.green(pixel) / 255f;
            values[2 * PIXELS + i] = Color.blue(pixel) / 255f;
        }
        inputValues.rewind();
        inputValues.put(values);
        input.rewind();
    }

    private static MappedByteBuffer loadModel(Context context) throws IOException {
        try (AssetFileDescriptor file = context.getAssets().openFd(MODEL_FILE);
                FileInputStream stream = new FileInputStream(file.getFileDescriptor())) {
            return stream.getChannel().map(FileChannel.MapMode.READ_ONLY,
                    file.getStartOffset(), file.getDeclaredLength());
        }
    }

    private static List<String> readLabels(Context context) throws IOException {
        List<String> result = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                context.getAssets().open(LABEL_FILE), StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (!line.trim().isEmpty()) {
                    result.add(line.trim());
                }
            }
        }
        return result;
    }
}
