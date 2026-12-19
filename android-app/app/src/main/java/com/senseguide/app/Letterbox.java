package com.senseguide.app;

/** Fits an image into the square model input without changing its aspect ratio. */
public final class Letterbox {
    public final int sourceWidth;
    public final int sourceHeight;
    public final int width;
    public final int height;
    public final int padX;
    public final int padY;

    public Letterbox(int sourceWidth, int sourceHeight, int inputSize) {
        if (sourceWidth <= 0 || sourceHeight <= 0) {
            throw new IllegalArgumentException("Image size must be positive");
        }
        float scale = Math.min((float) inputSize / sourceWidth, (float) inputSize / sourceHeight);
        this.sourceWidth = sourceWidth;
        this.sourceHeight = sourceHeight;
        width = Math.max(1, Math.round(sourceWidth * scale));
        height = Math.max(1, Math.round(sourceHeight * scale));
        padX = (inputSize - width) / 2;
        padY = (inputSize - height) / 2;
    }

    /** Converts a model x value to the source image and keeps it inside the image. */
    public float toSourceX(float x) {
        return clamp((x - padX) * sourceWidth / width, sourceWidth);
    }

    /** Converts a model y value to the source image and keeps it inside the image. */
    public float toSourceY(float y) {
        return clamp((y - padY) * sourceHeight / height, sourceHeight);
    }

    private static float clamp(float value, int max) {
        return Math.max(0f, Math.min(value, max));
    }
}
