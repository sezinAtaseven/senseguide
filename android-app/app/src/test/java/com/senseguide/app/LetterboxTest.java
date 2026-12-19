package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;

import org.junit.Test;

public class LetterboxTest {
    @Test
    public void cameraFrameGetsPaddingAboveAndBelow() {
        Letterbox box = new Letterbox(320, 240, 320);
        assertEquals(320, box.width);
        assertEquals(240, box.height);
        assertEquals(0, box.padX);
        assertEquals(40, box.padY);
        assertEquals(100f, box.toSourceX(100), 0.001f);
        assertEquals(60f, box.toSourceY(100), 0.001f);
    }

    @Test
    public void portraitPhotoIsScaledBack() {
        Letterbox box = new Letterbox(900, 1600, 320);
        assertEquals(180, box.width);
        assertEquals(320, box.height);
        assertEquals(70, box.padX);
        assertEquals(0, box.padY);
        assertEquals(450f, box.toSourceX(160), 0.001f);
        assertEquals(800f, box.toSourceY(160), 0.001f);
    }

    @Test
    public void valuesOutsideTheImageAreLimited() {
        Letterbox box = new Letterbox(320, 240, 320);
        assertEquals(0f, box.toSourceX(-3), 0f);
        assertEquals(320f, box.toSourceX(323), 0f);
        assertEquals(0f, box.toSourceY(10), 0f);
        assertEquals(240f, box.toSourceY(319), 0f);
    }

    @Test
    public void emptyImageIsRejected() {
        assertThrows(IllegalArgumentException.class, () -> new Letterbox(0, 240, 320));
    }
}
