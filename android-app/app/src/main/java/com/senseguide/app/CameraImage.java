package com.senseguide.app;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

/**
 * Opens a JPEG image of the ESP32-CAM. With its default settings, the camera sends a mirrored
 * image. Without this correction, the app would mix up left and right.
 */
public final class CameraImage {
    private CameraImage() {
    }

    /** Returns null if the image is damaged. */
    public static Bitmap decode(byte[] jpeg) {
        Bitmap mirrored = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.length);
        if (mirrored == null) {
            return null;
        }
        Matrix flip = new Matrix();
        flip.setScale(-1, 1);
        Bitmap image = Bitmap.createBitmap(mirrored, 0, 0, mirrored.getWidth(),
                mirrored.getHeight(), flip, false);
        // About 10 images are opened each second, so the memory is returned at once.
        mirrored.recycle();
        return image;
    }
}
