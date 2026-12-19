package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

public class DetectionParserTest {
    private static final List<String> LABELS = Arrays.asList("person", "bicycle", "car");
    private static final Letterbox FRAME = new Letterbox(320, 240, 320);

    private static List<DetectedObject> parse(float[]... rows) {
        return DetectionParser.parse(rows, LABELS, FRAME, 0.4f);
    }

    @Test
    public void rowIsConvertedToFrameCoordinates() {
        List<DetectedObject> result = parse(new float[] {10, 50, 110, 250, 0.9f, 2});
        assertEquals(1, result.size());
        DetectedObject car = result.get(0);
        assertEquals("car", car.label);
        assertEquals(2, car.classId);
        assertEquals(0.9f, car.confidence, 0f);
        assertEquals(10f, car.left, 0.001f);
        assertEquals(10f, car.top, 0.001f);
        assertEquals(110f, car.right, 0.001f);
        assertEquals(210f, car.bottom, 0.001f);
    }

    @Test
    public void confidenceLimitIsInclusive() {
        List<DetectedObject> result = parse(
                new float[] {10, 50, 110, 250, 0.4f, 0},
                new float[] {10, 50, 110, 250, 0.399f, 0});
        assertEquals(1, result.size());
    }

    @Test
    public void invalidRowsAreSkipped() {
        assertTrue(parse(
                new float[] {10, 50, 110, 250, Float.NaN, 0},
                new float[] {10, 50, 110, 250, 0.9f, 3},
                new float[] {10, 50, 110, 250, 0.9f, -1},
                new float[] {110, 50, 10, 250, 0.9f, 0},
                new float[] {10, 5, 110, 30, 0.9f, 0}).isEmpty());
    }

    @Test
    public void emptyOutputGivesNoDetections() {
        assertTrue(parse().isEmpty());
    }
}
