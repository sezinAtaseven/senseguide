package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.senseguide.app.CameraMonitor.Message;

import org.junit.Test;

public class CameraMonitorTest {
    private final CameraMonitor monitor = new CameraMonitor();

    private static Frame frame(double receivedSeconds, double cameraSeconds) {
        return new Frame(new byte[0], (long) (receivedSeconds * 1e9), cameraSeconds);
    }

    @Test
    public void lostConnectionIsToldOnceAndThenRepeated() {
        assertEquals(Message.CONNECTED, monitor.connected(0));
        assertEquals(Message.LOST, monitor.disconnected(1000));
        assertFalse(monitor.isLive());
        assertNull(monitor.disconnected(2000));
        assertNull(monitor.check(15900));
        assertEquals(Message.LOST, monitor.check(16000));
        assertNull(monitor.check(16250));
        assertEquals(Message.CONNECTED, monitor.connected(17000));
        assertTrue(monitor.isLive());
    }

    @Test
    public void aCameraThatWasNeverFoundIsUnreachable() {
        assertNull(monitor.check(5000));
        assertEquals(Message.UNREACHABLE, monitor.disconnected(6000));
        assertNull(monitor.disconnected(7000));
        assertEquals(Message.UNREACHABLE, monitor.check(21000));
    }

    @Test
    public void frozenImageIsTold() {
        monitor.connected(0);
        assertNull(monitor.frameProcessed(1000));
        // A short gap is normal.
        assertNull(monitor.check(2900));
        assertEquals(Message.FROZEN, monitor.check(3100));
        assertFalse(monitor.isLive());
        assertNull(monitor.check(3350));
        assertEquals(Message.RESUMED, monitor.frameProcessed(3500));
        assertNull(monitor.frameProcessed(3600));
        assertEquals(Message.FROZEN, monitor.check(6000));
        // The user already knows about the problem, so the next message waits.
        assertNull(monitor.disconnected(6500));
        assertNull(monitor.check(20900));
        assertEquals(Message.LOST, monitor.check(21000));
    }

    @Test
    public void oldFramesAreFound() {
        FrameClock clock = new FrameClock();
        // The camera sends whole seconds, so a normal frame can look 1 second late.
        assertFalse(clock.isOld(frame(100.0, 7), (long) 100.05e9));
        assertFalse(clock.isOld(frame(100.95, 7), (long) 101e9));
        assertTrue(clock.isOld(frame(101.8, 7), (long) 101.85e9));
        assertFalse(clock.isOld(frame(102.0, 9), (long) 102.05e9));
        // The result itself came too late.
        assertTrue(clock.isOld(frame(103.0, 10), (long) 103.6e9));
        // Without a time stamp only the waiting time in the app is known.
        assertFalse(clock.isOld(frame(110.0, -1), (long) 110.1e9));
    }

    @Test
    public void aSlowCameraClockDoesNotMakeAllFramesOld() {
        FrameClock clock = new FrameClock();
        // The camera clock loses 1 second each hour. After 5 hours the frames are still live.
        for (int second = 0; second < 5 * 3600; second++) {
            double camera = Math.floor(second * (1 - 1 / 3600.0));
            assertFalse("second " + second, clock.isOld(frame(100 + second, camera),
                    (long) ((100.05 + second) * 1e9)));
        }
        double camera = Math.floor((5 * 3600 - 3) * (1 - 1 / 3600.0));
        assertTrue(clock.isOld(frame(100 + 5 * 3600, camera), (long) ((100.05 + 5 * 3600) * 1e9)));
    }

    @Test
    public void restartedCameraIsNotOld() {
        FrameClock clock = new FrameClock();
        assertFalse(clock.isOld(frame(100, 500), (long) 100.05e9));
        clock.connectionStarted();
        assertFalse(clock.isOld(frame(130, 3), (long) 130.05e9));
    }
}
