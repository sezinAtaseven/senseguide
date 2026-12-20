package com.senseguide.app;

import android.content.Context;
import android.os.VibrationEffect;
import android.os.Vibrator;

/** Vibration patterns. It does nothing on a device without a vibration motor. */
public final class VibrationAlerts {
    private static final long[] URGENT = {0, 800};
    private static final long[] OBSTACLE = {0, 150, 120, 150};
    private static final long[] CAMERA_PROBLEM = {0, 100, 100, 100, 100, 100};

    private final Vibrator vibrator;

    public VibrationAlerts(Context context) {
        vibrator = context.getSystemService(Vibrator.class);
    }

    public boolean isSupported() {
        return vibrator != null && vibrator.hasVibrator();
    }

    public void obstacle(boolean urgent) {
        vibrate(urgent ? URGENT : OBSTACLE);
    }

    public void cameraProblem() {
        vibrate(CAMERA_PROBLEM);
    }

    public void stop() {
        if (isSupported()) {
            vibrator.cancel();
        }
    }

    private void vibrate(long[] pattern) {
        if (isSupported()) {
            vibrator.vibrate(VibrationEffect.createWaveform(pattern, -1));
        }
    }
}
