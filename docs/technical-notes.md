# Technical Notes

This page explains how the Android app works inside.

## From the Camera to the Voice

| Step | Class | What it does |
| --- | --- | --- |
| 1 | `CameraSettings` | Sets the camera clock to 16 MHz and the image direction before the stream starts |
| 2 | `CameraStream` | Reads JPEG frames from `http://<camera>:81/stream` and connects again after an error |
| 3 | `LatestFrame` | Keeps only the newest frame, so old frames do not pile up |
| 4 | `CameraImage` | Opens the JPEG and turns the mirrored image back |
| 5 | `ObjectDetector` | Runs YOLO26n with LiteRT on a 320x320 image |
| 6 | `FrameClock` | Finds frames that arrive too late. They do not create alerts |
| 7 | `DecisionEngine` | Chooses the most important object and the text of the alert |
| 8 | `VoiceAlerts` | Plays the sound file for the text |

`CameraMonitor` decides when to tell the user about a lost connection or a frozen image. `LiveActivity` connects all parts and shows the screen.

The camera, the model, and the sound each have their own thread. The decisions and the screen use the main thread.

## Decision Rules

- The normal confidence limit is 0.4. Detections from 0.25 to 0.4 can only support a normal detection in another frame. They cannot start an alert, and the screen does not show them.
- The engine looks at the last 5 frames. An object needs 3 views, or 2 views in a row. The confidence values of these views must add up to at least 1.2.
- If the camera sends fewer than 5 frames per second, 2 of the last 3 frames are enough. Below 2 frames per second, one frame with a confidence of at least 0.6 is enough.
- The image has three parts: left, middle, and right. The center of the object chooses the part. An object that covers at least 60% of the middle part counts as in front.
- An object is close if its box is high or wide enough. Each object type has its own height limit. The limits are 20% lower for objects in front.
- Similar types, such as a chair and a couch, count as the same object. This stops double alerts when the model changes its mind.
- An urgent alert can interrupt a normal one. Other alerts wait at least 2.5 seconds.

## Sound

Android needs time to start a new sound. For this reason, `VoiceAlerts` keeps one audio stream open and plays silence between alerts. This uses a little more battery. The stream closes when the app is not on the screen.

Each alert text has its own WAV file. `texts.tsv` connects the texts to the files, and a unit test checks that every possible alert has a file.

## Where the Delay Comes From

These are typical values from the final test with the real camera.

| Part | Time |
| --- | ---: |
| Camera, Wi-Fi, and first detection in the image | about 270 ms |
| Model and image preparation (part of the time above) | about 36 ms |
| More frames to confirm the object | about 90 ms |
| Start of the voice | about 45 ms |

Most of the delay comes from the camera and the Wi-Fi connection. Better software on the Android device can change only a small part of it.

## Tests

- Unit tests check the decision rules, the camera messages, the frame times, the sound files, and the camera settings. They run on a computer.
- `PythonComparisonTest` compares the model results with Python on a device.
- `LiveLayoutTest` checks the screen with large text and different screen sizes.
- `AlertLatencyActivity` in the debug app measures the time from an object on the screen to the voice. Point the camera at the device before you start it.

```powershell
adb shell am start -n com.senseguide.app/.AlertLatencyActivity --es camera <camera-ip> --ei tests 10
```
