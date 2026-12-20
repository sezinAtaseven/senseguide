package com.senseguide.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;

import org.junit.Before;
import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class VoiceFilesTest {
    private static final Path FOLDER = Paths.get("src/main/voice-assets/voice");
    private static final Path STRINGS = Paths.get("src/main/res/values/strings.xml");
    private static final Path LABELS = Paths.get("../../labels.txt");

    private VoiceFiles files;

    @Before
    public void readFiles() throws IOException {
        files = new VoiceFiles(name -> Files.newInputStream(FOLDER.resolve(name)));
    }

    /** Shows every model class in many places and sizes. Every possible alert must be recorded. */
    @Test
    public void everyAlertIsRecorded() throws IOException {
        Set<String> texts = new TreeSet<>();
        for (String label : Files.readAllLines(LABELS, StandardCharsets.UTF_8)) {
            for (int center = 10; center < 320; center += 10) {
                for (int height = 10; height <= 240; height += 10) {
                    String text = alertFor(label.trim(), center, height);
                    if (text != null) {
                        texts.add(text);
                    }
                }
            }
        }
        // 16 near in front, 15 near on each side, 15 far in front, 5 vehicles far on each side.
        assertEquals(71, texts.size());
        for (String text : texts) {
            assertNotNull("not recorded: " + text, files.find(text));
        }
    }

    @Test
    public void everyMessageIsRecorded() throws IOException {
        String xml = new String(Files.readAllBytes(STRINGS), StandardCharsets.UTF_8);
        Matcher matcher = Pattern.compile("name=\"speech_\\w+\">([^<]+)<").matcher(xml);
        int count = 0;
        while (matcher.find()) {
            count++;
            assertNotNull("not recorded: " + matcher.group(1), files.find(matcher.group(1)));
        }
        assertEquals(8, count);
    }

    @Test
    public void recordingIsShortAndStartsWithoutSilence() {
        VoiceFiles.Clip clip = files.find("Dikkat! Önünüzde yakın sandalye");
        double seconds = clip.samples.length / 2.0 / clip.sampleRate;
        assertTrue("seconds: " + seconds, seconds > 1 && seconds < 3);
        int first = Math.abs((short) ((clip.samples[0] & 0xff) | clip.samples[1] << 8));
        assertTrue("first sample: " + first, first > 0);
    }

    @Test
    public void unknownTextIsNotFound() {
        assertNull(files.find("Önünüzde uçak"));
    }

    @Test
    public void damagedFileIsAnError() {
        assertThrows(IOException.class, () ->
                VoiceFiles.readWav(new ByteArrayInputStream(new byte[100])));
        assertThrows(IOException.class, () ->
                VoiceFiles.readWav(new ByteArrayInputStream(new byte[10])));
    }

    private static String alertFor(String label, int center, int height) {
        DecisionEngine engine = new DecisionEngine();
        DecisionEngine.Alert alert = null;
        for (int frame = 0; frame < 3; frame++) {
            alert = engine.update(Collections.singletonList(new DetectedObject(0,
                    label, 0.9f, center - 10, 240 - height, center + 10, 240)),
                    320, 240, 1000 + frame * 100);
        }
        return alert == null ? null : alert.text;
    }
}
