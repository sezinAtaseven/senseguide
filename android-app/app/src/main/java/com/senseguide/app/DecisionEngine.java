package com.senseguide.app;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns detections into short Turkish alerts.
 * kararVer() checks one frame and is used by the computer prototype. The Android app uses
 * update(), which remembers the last frames, chooses the most important object and does not
 * repeat the same alert all the time. This class does not use Android code.
 */
public class DecisionEngine {
    /** An empty result never means that the way is clear. */
    public static final String TESPIT_YOK =
            "Tanınan bir engel görülmedi. Bu, yolun güvenli olduğu anlamına gelmez.";

    private static final int KARE_GENISLIGI = 320;
    private static final double GUVEN_ESIGI = 0.4;

    private static final int SMALL = 0;
    private static final int OBJECT = 1;
    private static final int PERSON = 2;
    private static final int VEHICLE = 3;

    private static final int MAX_FRAMES = 5;
    private static final long HISTORY_MILLIS = 3000;
    private static final long SLOW_FRAME_MILLIS = 200;
    private static final long VERY_SLOW_FRAME_MILLIS = 500;
    private static final float STRONG_CONFIDENCE = 0.6f;

    /** The way in front of the user is more important, so it counts as near earlier. */
    private static final double CENTER_FACTOR = 0.8;
    private static final double NEAR_WIDTH = 0.7;
    private static final double REGION_MARGIN = 0.04;
    private static final double SAME_OBJECT_DISTANCE = 0.1;

    private static final long ALERT_GAP_MILLIS = 2500;
    private static final long REPEAT_FRONT_MILLIS = 5000;
    private static final long REPEAT_SIDE_MILLIS = 10000;
    private static final long REPEAT_FAR_MILLIS = 15000;

    private static final Map<String, ObjectType> TYPES = new HashMap<>();

    static {
        // Box height / image height from which the object counts as near. These are first
        // values from typical object sizes. They are not a distance in meters.
        TYPES.put("car", new ObjectType("car", "araba", VEHICLE, 0.45));
        TYPES.put("truck", new ObjectType("car", "kamyon", VEHICLE, 0.60));
        TYPES.put("bus", new ObjectType("car", "otobüs", VEHICLE, 0.60));
        TYPES.put("motorcycle", new ObjectType("bike", "motosiklet", VEHICLE, 0.50));
        TYPES.put("bicycle", new ObjectType("bike", "bisiklet", VEHICLE, 0.50));
        TYPES.put("person", new ObjectType("person", "insan", PERSON, 0.75));
        TYPES.put("chair", new ObjectType("seat", "sandalye", OBJECT, 0.50));
        TYPES.put("couch", new ObjectType("seat", "koltuk", OBJECT, 0.45));
        TYPES.put("dining table", new ObjectType("table", "masa", OBJECT, 0.45));
        TYPES.put("bed", new ObjectType("bed", "yatak", OBJECT, 0.45));
        TYPES.put("bench", new ObjectType("seat", "bank", OBJECT, 0.45));
        TYPES.put("potted plant", new ObjectType("plant", "saksı", OBJECT, 0.45));
        TYPES.put("suitcase", new ObjectType("suitcase", "bavul", OBJECT, 0.40));
        TYPES.put("dog", new ObjectType("pet", "köpek", OBJECT, 0.40));
        TYPES.put("cat", new ObjectType("pet", "kedi", OBJECT, 0.35));
        TYPES.put("bottle", new ObjectType("bottle", "şişe", SMALL, 0.40));
    }

    private static final class ObjectType {
        /** The model often mixes similar classes, so a group counts as the same object. */
        private final String group;
        private final String name;
        private final int importance;
        private final double nearHeight;

        private ObjectType(String group, String name, int importance, double nearHeight) {
            this.group = group;
            this.name = name;
            this.importance = importance;
            this.nearHeight = nearHeight;
        }
    }

    /** One alert for the user. */
    public static final class Alert {
        public final String text;
        /** True for a near object in front of the user. */
        public final boolean urgent;

        private Alert(String text, boolean urgent) {
            this.text = text;
            this.urgent = urgent;
        }
    }

    /** One relevant object in one frame. */
    private static final class Seen {
        private final ObjectType type;
        private final String region;
        private final double center;
        private final double height;
        private final boolean near;
        private final float confidence;

        private Seen(ObjectType type, String region, double center, double height,
                boolean near, float confidence) {
            this.type = type;
            this.region = region;
            this.center = center;
            this.height = height;
            this.near = near;
            this.confidence = confidence;
        }

        private String key() {
            return type.group + "/" + region;
        }
    }

    private static final class FrameObjects {
        private final long millis;
        /** For each object group and region, only the largest object. */
        private final Map<String, Seen> objects = new HashMap<>();

        private FrameObjects(long millis) {
            this.millis = millis;
        }
    }

    private final Deque<FrameObjects> frames = new ArrayDeque<>();
    private final Map<String, Long> lastAlert = new HashMap<>();
    private final Map<String, Long> lastNearAlert = new HashMap<>();
    private long lastAlertMillis;
    private boolean lastAlertUrgent;
    private boolean alerted;

    public static String bolgeBul(int konum) {
        if (konum < 107) {
            return "SOL";
        } else if (konum < 213) {
            return "ORTA";
        } else {
            return "SAĞ";
        }
    }

    public static String kararVer(ArrayList<Detection> nesneler) {
        StringBuilder uyari = new StringBuilder();

        for (Detection tespit : nesneler) {
            if (tespit.getGuven() >= GUVEN_ESIGI) {
                if (uyari.length() > 0) {
                    uyari.append("\n");
                }

                String bolge = bolgeBul(tespit.getKonum());
                uyari.append("Dikkat, ").append(bolge)
                     .append(" bölgede ").append(tespit.getNesne())
                     .append(" tespit edildi.");
            }
        }

        if (uyari.length() == 0) {
            return TESPIT_YOK;
        }

        return uyari.toString();
    }

    /**
     * Adds the detections of a new camera frame. Old frames must not be given to this method.
     * Returns the alert to give now, or null if there is nothing new to say.
     */
    public Alert update(Collection<DetectedObject> detections, int width, int height,
            long nowMillis) {
        while (!frames.isEmpty() && (frames.size() >= MAX_FRAMES
                || nowMillis - frames.getFirst().millis > HISTORY_MILLIS)) {
            frames.removeFirst();
        }
        FrameObjects current = new FrameObjects(nowMillis);
        for (DetectedObject detection : detections) {
            ObjectType type = TYPES.get(detection.label);
            if (type == null || detection.confidence < GUVEN_ESIGI) {
                continue;
            }
            Seen seen = measure(detection, type, width, height);
            Seen other = current.objects.get(seen.key());
            if (other == null || seen.height > other.height) {
                current.objects.put(seen.key(), seen);
            }
        }
        frames.addLast(current);

        Seen best = null;
        boolean bestNear = false;
        for (Seen seen : current.objects.values()) {
            List<Seen> recent = confirmed(seen);
            if (recent == null) {
                continue;
            }
            int nearCount = 0;
            for (Seen s : recent) {
                nearCount += s.near ? 1 : 0;
            }
            boolean near = nearCount * 2 >= recent.size();
            if (shouldAlert(seen, near, nowMillis) && (best == null
                    || isMoreImportant(seen, near, best, bestNear))) {
                best = seen;
                bestNear = near;
            }
        }
        if (best == null) {
            return null;
        }
        boolean urgent = bestNear && best.region.equals("ORTA");
        if (alerted && nowMillis - lastAlertMillis < ALERT_GAP_MILLIS
                && (lastAlertUrgent || !urgent)) {
            return null;
        }
        alerted = true;
        lastAlertMillis = nowMillis;
        lastAlertUrgent = urgent;
        lastAlert.put(best.key(), nowMillis);
        if (bestNear) {
            lastNearAlert.put(best.key(), nowMillis);
        }
        return new Alert(describe(best, bestNear), urgent);
    }

    /** Forgets the frames. Used after a lost connection. Repeated alerts stay blocked. */
    public void clearFrames() {
        frames.clear();
    }

    private Seen measure(DetectedObject detection, ObjectType type, int width, int height) {
        double center = (detection.left + detection.right) / 2.0 / width;
        double boxHeight = (detection.bottom - detection.top) / (double) height;
        double boxWidth = (detection.right - detection.left) / (double) width;
        String region = findRegion(type.group, center);
        double factor = region.equals("ORTA") ? CENTER_FACTOR : 1;
        boolean near = boxHeight >= type.nearHeight * factor || boxWidth >= NEAR_WIDTH * factor;
        return new Seen(type, region, center, boxHeight, near,
                detection.confidence);
    }

    /** Keeps the region of an object that moves only a little around a region border. */
    private String findRegion(String group, double center) {
        String region = regionOf(center);
        if (frames.isEmpty() || (regionOf(center - REGION_MARGIN).equals(region)
                && regionOf(center + REGION_MARGIN).equals(region))) {
            return region;
        }
        double smallest = SAME_OBJECT_DISTANCE;
        for (Seen seen : frames.getLast().objects.values()) {
            double distance = Math.abs(seen.center - center);
            if (seen.type.group.equals(group) && distance < smallest) {
                smallest = distance;
                region = seen.region;
            }
        }
        return region;
    }

    private static String regionOf(double center) {
        return bolgeBul((int) (center * KARE_GENISLIGI));
    }

    /**
     * Returns the recent views of an object, or null if it was not seen often enough.
     * Normally an object must be in 3 of the last 5 frames. With a slow camera this would take
     * seconds, so 2 of the last 3 frames are enough. With a very slow camera, one frame is
     * enough if the model is quite sure.
     */
    private List<Seen> confirmed(Seen seen) {
        int count = frames.size();
        long frameMillis = count < 2 ? 0
                : (frames.getLast().millis - frames.getFirst().millis) / (count - 1);
        boolean slow = frameMillis > SLOW_FRAME_MILLIS;
        int window = slow ? 3 : 5;
        int needed = slow ? 2 : 3;
        if (frameMillis > VERY_SLOW_FRAME_MILLIS && seen.confidence >= STRONG_CONFIDENCE) {
            needed = 1;
        }
        List<Seen> recent = new ArrayList<>();
        int skip = Math.max(0, count - window);
        for (FrameObjects frame : frames) {
            if (skip > 0) {
                skip--;
                continue;
            }
            Seen same = frame.objects.get(seen.key());
            if (same != null) {
                recent.add(same);
            }
        }
        return recent.size() >= needed ? recent : null;
    }

    private boolean shouldAlert(Seen seen, boolean near, long nowMillis) {
        boolean front = seen.region.equals("ORTA");
        if (near) {
            if (seen.type.importance == SMALL && !front) {
                return false;
            }
            return isOlder(lastNearAlert.get(seen.key()), nowMillis,
                    front ? REPEAT_FRONT_MILLIS : REPEAT_SIDE_MILLIS);
        }
        if (seen.type.importance == SMALL || (!front && seen.type.importance != VEHICLE)) {
            return false;
        }
        return isOlder(lastAlert.get(seen.key()), nowMillis, REPEAT_FAR_MILLIS);
    }

    private static boolean isOlder(Long millis, long nowMillis, long limit) {
        return millis == null || nowMillis - millis >= limit;
    }

    /** A near object in front comes first, then vehicles, people and other objects. */
    private static boolean isMoreImportant(Seen a, boolean aNear, Seen b, boolean bNear) {
        int difference = priority(a, aNear) - priority(b, bNear);
        return difference > 0 || (difference == 0 && a.height > b.height);
    }

    private static int priority(Seen seen, boolean near) {
        boolean front = seen.region.equals("ORTA");
        return (near && front ? 1000 : 0) + seen.type.importance * 100
                + (near ? 50 : 0) + (front ? 20 : 0);
    }

    private static String describe(Seen seen, boolean near) {
        String place;
        switch (seen.region) {
            case "SOL":
                place = "Solunuzda";
                break;
            case "ORTA":
                place = "Önünüzde";
                break;
            default:
                place = "Sağınızda";
                break;
        }
        String text = place + (near ? " yakın " : " ") + seen.type.name;
        return near && seen.region.equals("ORTA") ? "Dikkat! " + text : text;
    }
}
