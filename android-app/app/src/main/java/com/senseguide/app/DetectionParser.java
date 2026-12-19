package com.senseguide.app;

import java.util.ArrayList;
import java.util.List;

/** Reads the NMS-free YOLO26 output: rows of x1, y1, x2, y2, confidence, class id. */
public final class DetectionParser {
    private DetectionParser() {
    }

    public static List<DetectedObject> parse(float[][] rows, List<String> labels,
            Letterbox letterbox, float minConfidence) {
        List<DetectedObject> detections = new ArrayList<>();
        for (float[] row : rows) {
            float confidence = row[4];
            int classId = Math.round(row[5]);
            // The negated check also drops NaN values.
            if (!(confidence >= minConfidence) || classId < 0 || classId >= labels.size()) {
                continue;
            }
            float left = letterbox.toSourceX(row[0]);
            float top = letterbox.toSourceY(row[1]);
            float right = letterbox.toSourceX(row[2]);
            float bottom = letterbox.toSourceY(row[3]);
            if (right > left && bottom > top) {
                detections.add(new DetectedObject(classId, labels.get(classId), confidence,
                        left, top, right, bottom));
            }
        }
        return detections;
    }
}
