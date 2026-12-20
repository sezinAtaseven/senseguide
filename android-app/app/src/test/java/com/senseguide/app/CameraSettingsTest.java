package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class CameraSettingsTest {
    @Test
    public void onlyWrongSettingsAreChanged() {
        assertEquals(Arrays.asList("/xclk?xclk=16", "/control?var=hmirror&val=0"),
                CameraSettings.neededChanges(
                        "{\"xclk\":20,\"pixformat\":3,\"hmirror\":1,\"vflip\":0}"));
        assertEquals(Collections.emptyList(), CameraSettings.neededChanges(
                "{\"xclk\":16,\"pixformat\":3,\"hmirror\":0,\"vflip\":0}"));
    }

    @Test
    public void unknownStatusChangesNothing() {
        assertEquals(Collections.emptyList(), CameraSettings.neededChanges("<html>hello</html>"));
    }

    @Test
    public void settingsAreOnlyUsedWithTheNormalStreamPort() {
        assertEquals("192.168.1.20",
                CameraAddress.toSettingsHost(CameraAddress.toStreamUrl("192.168.1.20")));
        assertNull(CameraAddress.toSettingsHost(CameraAddress.toStreamUrl("192.168.1.20:8081")));
    }
}
