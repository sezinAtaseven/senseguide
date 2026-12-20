package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DecisionEngineTest {
    private static final int WIDTH = 320;
    private static final int HEIGHT = 240;

    private final DecisionEngine engine = new DecisionEngine();
    private long now = 10_000;

    /** The center and the height are parts of the image, from 0 to 1. */
    private static DetectedObject object(String label, double center, double height,
            double confidence) {
        float x = (float) (center * WIDTH);
        return new DetectedObject(0, label, (float) confidence,
                x - 20, 0, x + 20, (float) (height * HEIGHT));
    }

    private static DetectedObject object(String label, double center, double height) {
        return object(label, center, height, 0.55);
    }

    private DecisionEngine.Alert frame(long millisLater, DetectedObject... objects) {
        now += millisLater;
        return engine.update(Arrays.asList(objects), WIDTH, HEIGHT, now);
    }

    /** Sends frames at 10 FPS and returns all alerts. */
    private List<String> play(int frames, DetectedObject... objects) {
        List<String> alerts = new ArrayList<>();
        for (int i = 0; i < frames; i++) {
            DecisionEngine.Alert alert = frame(100, objects);
            if (alert != null) {
                alerts.add(alert.text);
            }
        }
        return alerts;
    }

    @Test
    public void regionAndDistanceAreInTheText() {
        assertEquals(Arrays.asList("Solunuzda yakın sandalye"),
                play(5, object("chair", 0.15, 0.6)));
        play(30);
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın sandalye"),
                play(5, object("chair", 0.5, 0.6)));
        play(30);
        assertEquals(Arrays.asList("Sağınızda yakın insan"),
                play(5, object("person", 0.85, 0.9)));
        play(30);
        assertEquals(Arrays.asList("Önünüzde insan"), play(5, object("person", 0.5, 0.3)));
    }

    @Test
    public void onlyNearObjectsInFrontAreUrgent() {
        frame(100, object("chair", 0.5, 0.6));
        frame(100, object("chair", 0.5, 0.6));
        assertTrue(frame(100, object("chair", 0.5, 0.6)).urgent);
        DecisionEngine other = new DecisionEngine();
        DecisionEngine.Alert alert = null;
        for (int i = 0; i < 3; i++) {
            alert = other.update(Arrays.asList(object("chair", 0.1, 0.6)), WIDTH, HEIGHT, i * 100);
        }
        assertFalse(alert.urgent);
    }

    @Test
    public void objectsInFrontCountAsNearEarlier() {
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın sandalye"),
                play(5, object("chair", 0.5, 0.42)));
        assertEquals(0, play(60, object("chair", 0.1, 0.42)).size());
    }

    @Test
    public void oneWrongDetectionGivesNoAlert() {
        play(5);
        assertNull(frame(100, object("person", 0.5, 0.9, 0.95)));
        assertEquals(0, play(5).size());
        assertNull(frame(100, object("person", 0.5, 0.9, 0.95)));
        assertNull(frame(100));
        assertNull(frame(100, object("person", 0.5, 0.9, 0.95)));
        assertNull(frame(100));
        assertNull(frame(100));
    }

    @Test
    public void fastCameraNeedsThreeOfFiveFrames() {
        DetectedObject chair = object("chair", 0.5, 0.6);
        play(5);
        assertNull(frame(100, chair));
        assertNull(frame(100));
        assertNull(frame(100, chair));
        assertNull(frame(100));
        assertNotNull(frame(100, chair));
    }

    @Test
    public void twoFramesInARowAreEnoughIfTheModelIsSure() {
        DetectedObject person = object("person", 0.5, 0.9, 0.8);
        play(5);
        assertNull(frame(100, person));
        assertNotNull(frame(100, person));
    }

    @Test
    public void weakDetectionsOnlyConfirmANormalOne() {
        DetectedObject weak = object("chair", 0.5, 0.6, 0.35);
        assertEquals(0, play(30, weak).size());
        // The normal detection comes after enough weak ones.
        assertNotNull(frame(100, object("chair", 0.5, 0.6, 0.5)));
    }

    @Test
    public void tooWeakDetectionsAreIgnored() {
        play(10, object("chair", 0.5, 0.6, 0.2));
        assertNull(frame(100, object("chair", 0.5, 0.6, 0.5)));
    }

    @Test
    public void aWeakDetectionDoesNotHideANormalOne() {
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın sandalye"),
                play(5, object("chair", 0.5, 0.6), object("chair", 0.55, 0.9, 0.3)));
    }

    @Test
    public void anObjectThatBlocksTheMiddleIsInFront() {
        // The center is at the left side, but the object covers most of the middle.
        DetectedObject person = new DetectedObject(0, "person", 0.55f, 0, 20, 205, 240);
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın insan"), play(5, person));
        play(100);
        DetectedObject aside = new DetectedObject(0, "person", 0.55f, 0, 20, 150, 240);
        assertEquals(Arrays.asList("Solunuzda yakın insan"), play(5, aside));
    }

    @Test
    public void slowCameraNeedsTwoFrames() {
        DetectedObject chair = object("chair", 0.5, 0.6);
        for (int i = 0; i < 5; i++) {
            assertNull(frame(400));
        }
        assertNull(frame(400, chair));
        assertNotNull(frame(400, chair));
    }

    @Test
    public void verySlowCameraNeedsOneStrongFrame() {
        frame(1000);
        frame(1000);
        assertNull(frame(1000, object("chair", 0.5, 0.6, 0.45)));
        frame(1000);
        frame(1000);
        assertNotNull(frame(1000, object("chair", 0.5, 0.6, 0.8)));
    }

    @Test
    public void framesBeforeALongGapAreForgotten() {
        DetectedObject chair = object("chair", 0.5, 0.6);
        assertNull(frame(100, chair));
        assertNull(frame(100, chair));
        assertNull(frame(5000, chair));
        engine.clearFrames();
        assertNull(frame(100, chair));
        assertNull(frame(100, chair));
        assertNotNull(frame(100, chair));
    }

    @Test
    public void sameAlertIsNotRepeatedAllTheTime() {
        // 10 seconds: once at the start and once after 5 seconds.
        assertEquals(2, play(100, object("chair", 0.5, 0.6)).size());
        play(200);
        // An object at the side is repeated only after 10 seconds.
        assertEquals(1, play(100, object("chair", 0.1, 0.6)).size());
        play(200);
        // A far object is not repeated for 15 seconds.
        assertEquals(1, play(150, object("person", 0.5, 0.3)).size());
    }

    @Test
    public void anObjectThatComesNearIsToldAgain() {
        assertEquals(1, play(30, object("person", 0.5, 0.3)).size());
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın insan"),
                play(10, object("person", 0.5, 0.8)));
    }

    @Test
    public void similarClassesCountAsTheSameObject() {
        int alerts = 0;
        for (int i = 0; i < 48; i++) {
            DecisionEngine.Alert alert =
                    frame(100, object(i % 2 == 0 ? "chair" : "couch", 0.5, 0.6));
            alerts += alert == null ? 0 : 1;
        }
        assertEquals(1, alerts);
    }

    @Test
    public void unstableDetectionGivesNoExtraAlerts() {
        int alerts = 0;
        for (int i = 0; i < 48; i++) {
            DetectedObject[] objects = i % 3 == 2 ? new DetectedObject[0]
                    : new DetectedObject[] {object("chair", 0.5, 0.6)};
            alerts += frame(100, objects) == null ? 0 : 1;
        }
        assertEquals(1, alerts);
    }

    @Test
    public void smallMovementAtARegionBorderDoesNotChangeTheRegion() {
        List<String> alerts = new ArrayList<>();
        for (int i = 0; i < 48; i++) {
            DecisionEngine.Alert alert =
                    frame(100, object("chair", i % 2 == 0 ? 0.325 : 0.345, 0.6));
            if (alert != null) {
                alerts.add(alert.text);
            }
        }
        assertEquals(Arrays.asList("Solunuzda yakın sandalye"), alerts);
        // A real movement changes the region.
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın sandalye"),
                play(10, object("chair", 0.45, 0.6)));
    }

    @Test
    public void theMostImportantObjectIsToldFirst() {
        DetectedObject nearChairInFront = object("chair", 0.5, 0.6);
        DetectedObject car = object("car", 0.1, 0.5);
        DetectedObject person = object("person", 0.9, 0.9);
        DetectedObject chair = object("chair", 0.1, 0.6);
        assertEquals("Dikkat! Önünüzde yakın sandalye",
                play(4, chair, person, car, nearChairInFront).get(0));
        // The others follow one by one.
        assertEquals(Arrays.asList("Solunuzda yakın araba", "Sağınızda yakın insan"),
                play(51, chair, person, car).subList(0, 2));
    }

    @Test
    public void urgentAlertDoesNotWaitForANormalOne() {
        DetectedObject person = object("person", 0.1, 0.9);
        assertEquals(1, play(3, person).size());
        assertEquals(Arrays.asList("Dikkat! Önünüzde yakın araba"),
                play(3, person, object("car", 0.5, 0.6)));
    }

    @Test
    public void normalAlertsWaitForEachOther() {
        assertEquals(1, play(3, object("person", 0.1, 0.9)).size());
        assertEquals(0, play(20, object("chair", 0.9, 0.6)).size());
        assertEquals(1, play(10, object("chair", 0.9, 0.6)).size());
    }

    @Test
    public void otherObjectsAndLowConfidenceAreIgnored() {
        assertEquals(0, play(20, object("tv", 0.5, 0.9), object("wine glass", 0.5, 0.9),
                object("chair", 0.5, 0.9, 0.39)).size());
        // A far bottle and a bottle at the side are not important.
        assertEquals(0, play(20, object("bottle", 0.5, 0.2), object("bottle", 0.1, 0.9)).size());
        assertEquals(1, play(5, object("bottle", 0.5, 0.5)).size());
    }

    @Test
    public void farObjectsAtTheSideAreOnlyToldForVehicles() {
        assertEquals(0, play(20, object("chair", 0.1, 0.2), object("person", 0.9, 0.3)).size());
        assertEquals(Arrays.asList("Solunuzda araba"), play(5, object("car", 0.1, 0.2)));
    }

    @Test
    public void noDetectionIsNeverCalledSafe() {
        assertEquals(0, play(50).size());
        String text = DecisionEngine.kararVer(new ArrayList<>());
        assertEquals(DecisionEngine.TESPIT_YOK, text);
        assertTrue(text.contains("güvenli olduğu anlamına gelmez"));
    }
}
