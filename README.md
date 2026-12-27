# SenseGuide AI

**Wearable computer vision · Android / Java · ESP32-CAM · YOLO26n / LiteRT**

SenseGuide explores a question for blind and low-vision users. Can a small wearable camera and an Android device describe nearby objects in Turkish without sending video to a cloud service? The prototype filters repeated detections and speaks one short cue at a time.

> **Research prototype.** Alerts can be wrong, late or absent. Silence does not mean the path is clear. SenseGuide has not been validated for navigation or obstacle avoidance.

[Architecture](#architecture) · [Measurements](#measurements) · [Setup](#setup-on-a-new-computer) · [Development log](docs/development.md) · [Limitations](#limitations)

## Project images

| Android connection screen | Desktop YOLO26n predictions |
| :---: | :---: |
| <img src="docs/android.png" width="225" alt="Turkish Android interface with a camera disconnected warning and start and mute controls"> | <img src="docs/detection.jpg" width="335" alt="YOLO boxes around a bottle, chairs and devices on a cafe table"> |
| Debug app on an emulator, camera disconnected | Local test photo cropped before inference, confidence threshold 0.40 |

The detector labels the tablet as a laptop. The image illustrates why a class prediction alone cannot establish what is in the user's path.

## Architecture

```mermaid
flowchart TD
    A[AI Thinker ESP32-CAM] -->|MJPEG over local Wi-Fi| B[Java stream reader]
    B --> C[Latest frame buffer]
    C --> D[Mirror correction and letterbox]
    D --> E[YOLO26n via LiteRT on Android]
    E --> F[Box mapping and frame age check]
    F --> G[Java DecisionEngine]
    G --> H[Turkish WAV playback]
    B --> I[CameraMonitor]
    I -->|Freeze or disconnect| H
    A -. Alternative desktop client .-> J[OpenCV and Python YOLO]
    J -->|Single frame TSV| K[Java LiveTest]
```

### From pixels to speech

1. **Capture.** The [firmware](cameratest/cameratest.ino) streams JPEGs over HTTP on port 81. Android sets the camera clock to 16 MHz. The reader replaces pending frames so a slow detector can skip ahead.
2. **Inference.** Android corrects the mirrored view and pads the image to 320 x 320. LiteRT runs the W8A32 model locally. Each of up to 300 rows contains four box coordinates, confidence and class ID. The parser removes padding and maps the boxes to the source frame. Stale frames cannot trigger object alerts.
3. **Confirmation.** At normal frame rates, the engine looks for three observations in five frames or two consecutive observations, with combined confidence of at least 1.2. Scores from 0.25 to below 0.40 can support a stronger observation. At low frame rates the rules relax.
4. **Priority.** Box position determines left, front or right. A box spanning at least 60% of the center region counts as front. Class-specific box dimensions approximate proximity. Similar labels share a group to reduce repeated cues.
5. **Speech.** An urgent cue can interrupt a normal cue. Other cues wait at least 2.5 seconds. A persistent audio stream plays bundled Turkish WAV files. Camera failures have their own warnings.

See the [technical notes](docs/technical-notes.md) for thread ownership, slow-stream thresholds and timing.

## Measurements

These are historical v1.0 project measurements. The [experiment log](docs/development.md) records earlier versions, test conditions and failed checks.

### Physical ESP32-CAM and Samsung Galaxy Tab S9 FE

The camera viewed an armchair photograph on a screen. Each version had 20 trials with a 2.5-second deadline. Timing ends at Android's reported audio start. Acoustic output was not measured.

| Metric | Earlier build | Final build |
| --- | ---: | ---: |
| Alerts within deadline | 16/20 | 19/20 |
| Median time to speech for successful trials | 729 ms | 409 ms |
| Range | 636-1,848 ms | 306-1,841 ms |
| Delivered alerts over one second | 3 | 3 |

In a separate 45-second run, the stream averaged 14 FPS with five stalls of 1.3-2.7 seconds. The measured 36 ms inside the app excludes camera transport and the wait for confirmation. Neither test measures navigation safety or general detection accuracy.

### Simulated camera

A synthetic 25 FPS stream ran for ten minutes without a crash. Fault injection covered damaged frames, disconnects and bursts at 110 FPS. These tests exercise recovery and buffering. They do not measure ESP32-CAM throughput.

### Recorded frames and fixed images

- Replaying 1,721 room frames produced 13 alerts with the earlier rules and 17 with the final rules. Both produced the same two false alerts. The recording also informed tuning, so this was not independent validation.
- On four fixed images, the tablet and Python matched 13 detections with minimum IoU 0.98. The largest score difference was 0.052, exceeding the original 0.05 tolerance. The comparison passed after the tolerance changed to 0.06. This measures agreement between implementations.

## Development milestones

| December 2026 | Change |
| --- | --- |
| 1 | Initial Java decision logic, boundary checks and camera firmware |
| 2-3 | Live desktop detection and a single-frame Python-to-Java bridge |
| 19 | LiteRT conversion and fixed-image Android inference |
| 20 | Tablet comparison, live streaming, Turkish audio, interface and latency revisions, v1.0 documentation |

## Technologies

- **ESP32-CAM and Arduino C++** for camera capture, Wi-Fi connectivity, and HTTP video streaming.
- **Python** for running the detection scripts in a virtual environment.
- **OpenCV** for reading the live stream and displaying camera frames.
- **Ultralytics and YOLO26n** for object detection with a pre-trained model.
- **Java** for detection records, decision logic, and automated tests.
- **Android (Java) and LiteRT 2.5.0** for running the model on the phone without an internet connection.
- **UTF-8 TSV** for transferring detections from one frame between Python and Java.
- **Google Colab and LiteRT** for converting the model to the `.tflite` format for Android.

## Setup on a New Computer

If you only want to use the app, you need the APK file and a camera. Go to [Using the Android App](#using-the-android-app).

To build everything from the source code, follow these steps in order. We use Windows PowerShell.

1. Install [Git](https://git-scm.com/), [Python 3.12](https://www.python.org/), [JDK 17](https://adoptium.net/), and [Android Studio](https://developer.android.com/studio) with the Android SDK platform 36.
2. Download the project and install the Python packages.
3. Get the two model files. See [Getting the Model Files](#getting-the-model-files).
4. Prepare the camera. See [Prepare the Camera](#prepare-the-camera).
5. Build the app. See [Building the Android App](#building-the-android-app).

The setup needs an internet connection. The finished app does not.

```powershell
git clone https://github.com/sezinAtaseven/senseguide.git
cd senseguide
python -m venv .venv
.\.venv\Scripts\python.exe -m pip install -r requirements.txt
```

Run all other commands from the project root, unless the text says something else.

These files are not in the repository, because they are large, private, or made on your computer:

| File | Where it comes from |
| --- | --- |
| `yolo26n.pt` | Download, see below |
| `yolo26n_w8a32.tflite` | You create it in Google Colab, see below |
| `python/test.jpeg` | Any photo that you choose |
| `cameratest/secrets.h` | Your Wi-Fi name and password |

## Getting the Model Files

1. Download [`yolo26n.pt`](https://github.com/ultralytics/assets/releases/download/v8.4.0/yolo26n.pt) from the official Ultralytics release (5.3 MB) and put it in the project root.
2. Check the file. The result must be `9B09CC8BF347F0FC8A5F7657480587F25DB09B34BF33B0652110FB03A8AD4FEF`.

   ```powershell
   (Get-FileHash yolo26n.pt).Hash
   ```

3. Follow the steps in [Model Conversion](docs/model-conversion.md) to create `yolo26n_w8a32.tflite`. This step runs in Google Colab, which is free but needs a Google account. The conversion tool does not work on Windows.
4. Put `yolo26n_w8a32.tflite` in the project root. `labels.txt` is already in the repository.

The page about the conversion also explains the input and output format of the model.

## Running the Computer Prototype

The detection scripts use `yolo26n.pt` in the project root. For a live preview, connect the computer and ESP32-CAM to the same local network, run the following command, and enter the camera's IP address when prompted. Press `Q` to close the preview.

```powershell
.\.venv\Scripts\python.exe python/live_detection.py
```

To export detections, run `detection_data.py` and press `S` in the preview. The script writes the current frame's detections to `detections.tsv` and exits.

```powershell
.\.venv\Scripts\python.exe python/detection_data.py
```

For a static image test, place a local test image at `python/test.jpeg` and run `.\.venv\Scripts\python.exe python/yolo_test.py`. Store other private test photos and videos in `test-media/`.

The computer prototype and the Android app use the same `Detection` and `DecisionEngine` classes. They are in the Android project. Compile the Java programs and run the automated decision tests. Run `LiveTest` after exporting a frame to `detections.tsv`.

```powershell
New-Item -ItemType Directory -Force build | Out-Null
javac -encoding UTF-8 -sourcepath android-app/app/src/main/java -d build Main.java LiveTest.java
java '-Dfile.encoding=UTF-8' -cp build Main
java '-Dfile.encoding=UTF-8' -cp build LiveTest
```

## Using the Android App

### Install

The app needs Android 8.0 or newer and an ARM processor. It is made for a phone or a tablet. You need no account and no internet connection.

1. Build the APK from source as described in [Building the Android App](#building-the-android-app). Copy `SenseGuide-1.0.apk` to the Android device.
2. Open the file on the device. Android asks for permission to install an app from this source. You can remove this permission after the installation.
3. Turn up the media volume.

You can also install the file from a computer with a USB cable.

```powershell
adb install -r SenseGuide-1.0.apk
```

### Prepare the Camera

1. In the Arduino IDE, install the board package **esp32 by Espressif Systems**. We use version 4.0.0.
2. In the `cameratest` folder, copy `secrets.example.h` to `secrets.h` and write your Wi-Fi name and password in it. Git ignores this file. The ESP32-CAM needs a 2.4 GHz network.
3. Open `cameratest/cameratest.ino` and choose the board **AI Thinker ESP32-CAM**. For another camera board, change `board_config.h` too.
4. Upload the program to the ESP32-CAM. Open the serial monitor with a speed of 115200 and restart the camera. It shows the IP address.
5. Connect the camera and the Android device to the same Wi-Fi network. The network does not need internet access.

### Use

1. Open the app. The first time, enter the IP address of the camera and tap **Başlat** (Start).
2. The app says "Kamera bağlandı" (Camera connected) and starts to give alerts. Next time, it connects to the same camera by itself.
3. Tap **Sesi kapat** (Mute) to stop the voice and **Sesi aç** (Unmute) to use it again. Alerts still appear on the screen when the voice is off.
4. Tap **Durdur** (Stop) to stop the camera.

The app must stay open. If you lock the screen or open another app, the camera stops and the app says so. It connects again when you come back.

The camera can send its stream to only one device at a time. Close other programs that show the stream. The app sets the camera clock and the image direction itself, so you do not need to change camera settings.

The screen has large buttons, large text, and strong contrast. Each text and button has its own place for a screen reader such as TalkBack. A screen reader skips the camera image, because it is only for a helper who can see.

### Voice Alerts

The app makes alerts like these:

- "Dikkat! Önünüzde yakın sandalye" (Warning! Chair close in front of you)
- "Solunuzda yakın insan" (Person close on your left)
- "Dikkat, kamera bağlantısı yok" (Warning, no camera connection)

These rules decide when the app speaks:

- It uses 16 object types, such as people, vehicles, chairs, tables, and bottles. It ignores other classes.
- "Yakın" (close) means that the object looks large in the image. It is not a distance in meters.
- A close object in front of the user is the most important. Then come vehicles, people, and other objects.
- An object must be in 3 of the last 5 frames. Two frames in a row are enough if the model is sure. With a slow camera, fewer frames are enough, because waiting would take too long.
- The same alert is not repeated for 5 to 15 seconds. Old images do not create alerts.
- The app tells the user when the image freezes or the connection is lost.
- The app never says that the way is clear. No alert does not mean that the way is safe.

The voice comes from 82 sound files that are part of the app. We created them with [eSpeak NG](https://github.com/espeak-ng/espeak-ng) 1.52.0, a free program. The voice sounds like a robot, but it works on every device without a download. Run `python/make_voice_files.py` again after a change to an alert text.

## Building the Android App

You need JDK 17 and the Android SDK (platform 36). Get the model files first.

The script below copies the model to the Android project and saves the Python results for the comparison test. It also needs a photo at `python/test.jpeg`. You can use your own photo or this example from the Ultralytics package.

```powershell
if (!(Test-Path python/test.jpeg)) { Copy-Item .venv\Lib\site-packages\ultralytics\assets\bus.jpg python\test.jpeg }
.\.venv\Scripts\python.exe python/prepare_android_assets.py
```

Open the `android-app` folder in Android Studio, or use the command line. If the build cannot find the Android SDK, set the `ANDROID_HOME` variable to the SDK folder.

```powershell
cd android-app
.\gradlew.bat testDebugUnitTest
.\gradlew.bat assembleRelease
```

The finished app is `app/build/outputs/apk/release/app-release.apk`. Copy it to `SenseGuide-1.0.apk` if you want a clear name. It does not contain the test photo. It is signed with the debug key of the computer, which is fine for a prototype but not for an app store. If Android says that the app conflicts with an installed one, remove the old app first, because it has the key of another computer.

The debug version has extra screens for a fixed photo and for delay tests, and it contains the private test photo. Do not share it. This command runs the tests on a connected device. It removes the app from the device when it finishes.

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

One of these tests compares the app with Python on four images. Each object with a confidence of at least 0.4 must have the same class in both, an IoU of at least 0.8, and a confidence difference of at most 0.06. This limit is temporary. The test also reports objects that only one side shows because of the 0.4 confidence limit. The other test checks that the screen is usable with large text and on a small phone.

## Limitations

SenseGuide AI is a research prototype. It should not be relied on for safe navigation or obstacle avoidance.

- The ESP32-CAM's low resolution and image quality can make distant objects harder to detect. The model can also assign incorrect labels, and the pre-trained YOLO26n model is limited to COCO classes.
- Python and Java exchange detections through a TSV file for a single-frame integration test. Continuous transfer has yet to be implemented.
- The Wi-Fi connection of the camera is not stable. In the final test, images stopped for up to 2.7 seconds. An alert can come about two seconds late or not at all, so the app can miss an obstacle.
- The Android app was tested on one tablet, but not on a phone.
- The limits for "close" are first values and are not a real distance. Wrong detections can cause wrong alerts. The final version still makes these mistakes as often as the old one in our room recording.
- The app knows only 16 object types. It does not warn about walls, stairs, holes, or doors.
- We tried TalkBack only for a short time. It selects the texts one by one, but nobody has used the whole app with finger gestures yet. No person with low vision has tested the app.
- The app works only while it is open on the screen.
- The stream is not encrypted. Use the camera only in a Wi-Fi network that you trust.

The timing results come from short tests with one computer, one tablet, and one camera. The comparison of the old and the new version has only 20 tries for each, with one object on a screen. Results in a real street or in another room can be worse. Detection accuracy still needs to be measured.

## Licenses

SenseGuide AI uses the [AGPL-3.0](LICENSE) license, because the YOLO26 model has this license too. If you give the app to other people, you must also give them the source code. The other parts have their own free licenses. See [Licenses](docs/licenses.md).
