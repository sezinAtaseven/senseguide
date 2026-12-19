package com.senseguide.app;

/** One detection. The box is in pixels of the original photo or camera frame. */
public final class DetectedObject {
    public final int classId;
    public final String label;
    public final float confidence;
    public final float left;
    public final float top;
    public final float right;
    public final float bottom;

    public DetectedObject(int classId, String label, float confidence,
            float left, float top, float right, float bottom) {
        this.classId = classId;
        this.label = label;
        this.confidence = confidence;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }
}
