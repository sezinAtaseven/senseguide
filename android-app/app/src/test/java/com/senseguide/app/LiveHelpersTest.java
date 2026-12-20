package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class LiveHelpersTest {
    private static Frame frame(long receivedMillis) {
        return new Frame(new byte[0], receivedMillis * 1_000_000, -1);
    }

    @Test
    public void onlyTheNewestFrameIsKept() throws InterruptedException {
        LatestFrame latest = new LatestFrame();
        Frame newest = frame(2);
        assertFalse(latest.put(frame(1)));
        assertTrue(latest.put(newest));
        assertSame(newest, latest.take());
        assertFalse(latest.put(frame(3)));
    }

    @Test
    public void cameraAddressIsChecked() {
        assertEquals("http://192.168.1.20:81/stream", CameraAddress.toStreamUrl(" 192.168.1.20 "));
        assertEquals("http://127.0.0.1:8081/stream", CameraAddress.toStreamUrl("127.0.0.1:8081"));
        assertNull(CameraAddress.toStreamUrl(""));
        assertNull(CameraAddress.toStreamUrl("192.168.1"));
        assertNull(CameraAddress.toStreamUrl("192.168.1.256"));
        assertNull(CameraAddress.toStreamUrl("192.168.1.20:0"));
        assertNull(CameraAddress.toStreamUrl("example.com"));
    }

    @Test
    public void statsAreCalculatedForOneInterval() {
        LiveStats stats = new LiveStats(0);
        stats.frameReceived(frame(100), false);
        stats.frameReceived(frame(200), false);
        stats.frameReceived(frame(500), true);
        stats.frameReceived(frame(600), false);
        stats.frameProcessed(30, 40);
        stats.frameProcessed(50, 80);
        LiveStats.Snapshot s = stats.takeSnapshot(2_000_000_000L);
        assertEquals(2, s.receivedFps, 0.001);
        assertEquals(1, s.processedFps, 0.001);
        assertEquals(1, s.dropped);
        assertEquals(40, s.inferenceMillis, 0.001);
        assertEquals(60, s.appDelayMillis, 0.001);
        assertEquals(80, s.maxAppDelayMillis, 0.001);
        assertEquals(300, s.maxGapMillis, 0.001);

        LiveStats.Snapshot empty = stats.takeSnapshot(4_000_000_000L);
        assertEquals(0, empty.receivedFps, 0);
        assertEquals(-1, empty.appDelayMillis, 0);
    }
}
