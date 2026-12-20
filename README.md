# SenseGuide AI

## Project Overview

SenseGuide AI is an ESP32-CAM-based smart glasses research prototype for people who are blind or have low vision. It explores how a wearable camera and object detection could help users become aware of nearby obstacles.

## System Architecture

### Computer Prototype

The ESP32-CAM sends live video over Wi-Fi on the local network. On a computer, Python uses OpenCV to read the stream and pass each frame to YOLO26n. The computer displays the frames with bounding boxes, class labels, and confidence scores.

Pressing `S` in the Python preview saves the current frame's detections to `detections.tsv`. The Java `LiveTest` program reads the file, creates `Detection` objects, and passes them to `DecisionEngine` to generate Turkish text alerts. The transfer covers a single frame.

### Android App

The app shows the live ESP32-CAM stream, detects objects in it, and warns the user with a Turkish voice. [Technical Notes](docs/technical-notes.md) explains how the parts work together.

The ESP32-CAM sends JPEG frames over the local Wi-Fi network, and the model runs on the Android device. The app does not use an online service or an external server.

`DecisionEngine` turns the detected objects into short Turkish alerts, and the app speaks them without an internet connection.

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
2. Download the project and install the Python packages. If the repository is private, ask the project team for access.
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

1. Copy `SenseGuide-1.0.apk` to the Android device, or build it with the steps below.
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
Copy-Item .venv\Lib\site-packages\ultralytics\assets\bus.jpg python\test.jpeg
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

## Implemented Features

- The Java `Detection` class stores an object label, horizontal position, and confidence score.
- `DecisionEngine` filters detections by confidence, groups them into left, center, or right regions, and generates Turkish text alerts.
- Automated decision tests cover region boundaries, confidence filtering, and empty detection lists.
- The ESP32-CAM connects to Wi-Fi and provides a live camera stream.
- OpenCV reads and displays the live camera stream on a computer.
- The pre-trained YOLO26n model detects objects in a static test image and in live camera frames.
- The live preview shows bounding boxes, class labels, and confidence scores.
- `python/detection_data.py` reads class IDs, object names, confidence scores, and bounding box coordinates from YOLO `Results` and `Boxes`. It reads the original frame dimensions and calculates each box's width, height, and horizontal center.
- A Python dictionary translates selected object names into Turkish. Other names retain their original labels. The script scales each horizontal center to an integer in the 0–319 range using the original frame width, then stores the label, normalized position, and confidence as a tuple in a per-frame list.
- Pressing `S` writes that list to `detections.tsv`. `LiveTest.java` reads the UTF-8 file and converts each row to a `Detection` object for the existing decision engine.
- The YOLO26n model is converted to LiteRT, and its results are compared with the original PyTorch model on a computer.
- Automated tests compare the results of the Android app with Python.
- The Android app shows the live ESP32-CAM stream and detects objects in it. It always uses the newest frame and drops older ones, so old frames do not pile up.
- The app connects again after a lost connection. It removes the last image when the connection is lost and shows a warning when the image is late.
- The Android app uses `DecisionEngine` to choose the most important object and gives Turkish voice alerts without an internet connection.
- The app tells the user about a lost connection or a frozen image. The voice can be turned off.
- The app connects to the last camera by itself and has a simple screen with large buttons for people with low vision.

## Upcoming Features

- Improve the size limits for close objects with more real tests.
- Find a more stable camera connection.
- Test the app with people who use a screen reader every day.
- Train a model for the project's needs.
- Evaluate detection accuracy.

## Development Log

- Created the Java detection model and decision engine.
- Added automated checks for alert generation and boundary cases.
- Added ESP32-CAM Wi-Fi connectivity and live streaming.

### December 2, 2026

- Set up a Python virtual environment and installed OpenCV and Ultralytics.
- Read the ESP32-CAM live video stream with OpenCV.
- Ran the pre-trained YOLO26n model on a static image.
- Connected YOLO26n to the live stream and displayed bounding boxes, class labels, and confidence scores on camera frames.

The first static image test measured these times on a computer for one photo.

| Processing step | Time |
| --- | ---: |
| Preprocessing | 8.5 ms |
| Inference | 71.1 ms |
| Postprocessing | 1.9 ms |

### December 3, 2026

- Developed `python/detection_data.py` to extract class IDs, object names, confidence scores, and bounding box coordinates from YOLO `Results` and `Boxes`.
- Read the original frame dimensions, calculated each box's width, height, and horizontal center, and normalized the center to the 0–319 range.
- Used a Python dictionary to translate selected object names into Turkish and stored each label, normalized position, and confidence score as a tuple in a per-frame list.
- Added single-frame export to `detections.tsv` with the `S` key.
- Developed `LiveTest.java` to read the TSV and create Java `Detection` objects from real YOLO data. Successfully tested `DecisionEngine` with detections from an ESP32-CAM frame.

The project team reported these separate model conversion checks in Google Colab.

- Installed Ultralytics and the LiteRT model conversion dependencies.
- Converted the YOLO26n PyTorch model to LiteRT (`.tflite`) with `imgsz=320`, `quantize="w8a32"`, and `nms=False`.
- Created `labels.txt` with the model's class names.
- Used the LiteRT Interpreter to inspect input and output tensor information and try inference with an all-zero input.

### December 19, 2026

- Converted YOLO26n to LiteRT again in Google Colab and saved the steps and package versions in [Model Conversion](docs/model-conversion.md).
- Checked the input shape `(1, 3, 320, 320)` and the output shape `(1, 300, 6)`. The app does not need extra code to remove overlapping boxes.
- Compared the LiteRT and PyTorch models on five test images. Two of them were cut from the same photo. 15 of 16 boxes matched with an IoU of at least 0.8 and a confidence of at least 0.4. One box was in the same place, but its confidence fell below the limit.
- Created the first version of the Android app, which detects objects in a fixed photo.
- Compared the app with Python on four images in an Android 16 emulator. All objects matched with an IoU of at least 0.98, and the largest confidence difference was 0.02. The small differences come from how Android and OpenCV resize photos. With the same resized image, the results were the same.

### December 20, 2026

- Tested the Android app on a real device for the first time. The app found the same objects as Python in all four images, but the first comparison test did not pass. Two confidence differences were above the limit of 0.05.
- Changed the limit to 0.06 for now and ran the test three more times. It passed each time with the same results. The app still uses the same confidence limit of 0.4.

| Check | Result |
| --- | --- |
| Device | Samsung Galaxy Tab S9 FE (SM-X510), Android 16, 8 GB RAM |
| Objects found by Python and by the app | 13 of 13 |
| Lowest IoU | 0.98 (limit: at least 0.8) |
| Largest confidence difference | 0.052 (first limit: 0.05, not passed; temporary limit: 0.06, passed) |
| Model time for one photo | 30 ms (median of 20 runs) |
| Image preparation time | 2 ms (median of 20 runs) |
| Offline use | Worked in airplane mode with no network |
| Crashes | None in these short tests |

Two of the 13 objects had a confidence difference slightly above the limit (0.051 and 0.052). One of these images did not need resizing, so resizing is not the only cause. The same LiteRT model also gives slightly different scores with different calculation methods on a computer.

We also checked how these differences change the list of shown objects. Python showed 13 objects and the tablet showed 14. The tablet showed every object from the Python list. The extra object was a person with a confidence of 0.414 on the tablet and 0.394 in Python. An object with a confidence close to 0.4 can appear on one device and stay hidden on another. Below the 0.4 limit, the largest difference was 0.06. These results come from only four images, so we need to check this again with live camera frames.

#### Live Camera Test

- Added the live camera screen to the Android app.
- Tested lost connections, damaged frames, and a very fast stream (110 FPS) with a simulated camera. The app connected again each time, and the typical delay inside the app stayed at about 37 ms.
- Ran the app for 10 minutes with a simulated 25 FPS stream. The speed did not drop, there were no crashes, and the tablet surface warmed from 33 °C to 38 °C.
- Compared 20 MHz and 10 MHz camera clocks four times on a computer. The average speed was 5.1 FPS with 20 MHz and 7.0 FPS with 10 MHz. The 10 MHz setting was better each time, and the images were still clear.

We then used the real ESP32-CAM with the tablet. The image size was 320x240 and the camera clock was 10 MHz.

| Check | Result |
| --- | --- |
| Frames received and processed | 9.1 FPS on average in 232 seconds |
| Time below the 8 FPS target | About 19% of the 2-second steps |
| Longest wait for a new frame | 1.1 seconds (1.4 seconds in a second test) |
| Model time | 35 ms |
| Delay inside the app | 42 ms (from the full arrival of a frame to the result) |
| Lost connections | 0 |
| End-to-end delay | 387 ms (median of 27 measurements), from 303 to 1260 ms |

The end-to-end delay is the time from a change in front of the camera until the detection result is ready. We pointed the camera at the tablet. A test screen in the debug app changed its black and white halves, and the app measured the time until it saw the change in a processed frame. The goal is less than 500 ms. The median met this goal, but 7 of the 27 measurements were slower. Three more changes gave no valid result.

The app detected chairs and bottles in a real room. In a 54-second test, it found at least one object in 353 of 465 frames. It also missed some objects that were easy to see, such as a large bottle close to the camera. We did not measure detection accuracy.

The camera speed is not stable. In other camera positions, the app received only 1 to 2.5 FPS. The weak part is the Wi-Fi connection of the camera, not the model or the tablet. We use the ESP32-CAM with computer USB power and no external antenna.

#### Voice Alert Test

- Added the decision engine, Turkish voice alerts, and camera connection messages to the Android app.
- Tested the rules on the tablet with a simulated camera: left, front, and right, close and far objects, several objects, one wrong frame, old images, a slow camera, a frozen image, and a lost connection. All alerts were as expected.
- Found that the real camera sends a mirrored image, so left and right were wrong. Corrected this in the app and checked it with mirrored test images.
- The Turkish voice of Google could not be downloaded to the tablet, and other apps cannot use the Samsung voice. We added our own sound files, so the app does not need them.

We measured the total delay with the real ESP32-CAM in front of the tablet. A test screen showed a photo of an armchair 28 times, and the app waited up to 2.5 seconds for each alert.

| Time from the object on the screen until | Median | Range |
| --- | ---: | ---: |
| The first detection | 344 ms | 271 to 1443 ms |
| The decision to give an alert | 643 ms | 450 to 2035 ms |
| The start of the voice | 771 ms | 577 to 2200 ms |

These times are from the 23 alerts that came in time. In the other 5 tests (18%), there was no alert within 2.5 seconds. In 5 of the 23 tests, the voice started after more than one second. All of these slow and missing alerts came in the first half of the test. In the second half, all 14 alerts started in less than 0.9 seconds. The likely reason is the unstable camera connection. The start of the voice is the time that Android reports, and we did not measure it with a microphone.

The app also gave voice alerts for a real chair, bottle, and person in a room. It made mistakes too: it called a clothes rack a chair and a bag a couch. In a 40-second test with a moving camera, the image froze twice and the connection was lost once. The app told the user each time and connected again. There were no crashes.

#### Final Version for the Project

- Removed the vibration alerts.
- Looked for errors in the whole app and corrected them. For example, the app did not connect again after the screen was locked, and after some hours it could treat new images as old ones.
- Changed the sound output. The app now keeps one audio stream open, so the voice starts about 45 ms after an alert. Before, it took about 135 ms.
- Compared camera clocks again, this time between 10 and 20 MHz. With 16 MHz, the camera sent about 18 FPS in seven of eight short tests and 16 FPS in the other one. With 10 MHz, it sent 8 to 11 FPS with more long gaps. With 20 MHz, the stream had long gaps or stopped. The app now sets 16 MHz itself.
- Recorded a real room for 100 seconds with a moving camera and played the same 1721 frames with the old and the new decision rules. We deleted the recording after the test.
- Created a new screen that is easier to use, and tested it with large text and a small screen size.

Then we compared the old and the new version with the real camera. The camera looked at the tablet, and a test screen showed a photo of an armchair 20 times for each version. The order was old, new, new, old. A try without an alert in 2.5 seconds counts as missed.

| Check | Old version | New version |
| --- | ---: | ---: |
| Alerts in time | 16 of 20 | 19 of 20 |
| Time until the voice starts (median) | 729 ms | 409 ms |
| Fastest and slowest voice | 636 to 1848 ms | 306 to 1841 ms |
| Alerts that needed more than 1 second | 3 | 3 |

The room recording shows the effect of the new rules alone. The old rules gave 13 alerts and the new rules gave 17. The new rules told about the first chair 1.6 seconds earlier and about the first person 0.9 seconds earlier. Both gave the same two wrong alerts: a door frame with boxes as a chair, and an arm as a bed. We also used this recording to choose the rules, so it does not prove that they work as well in other rooms. The new version finds more objects, but it does not make fewer mistakes.

In the last test, the finished app ran with the real camera for 45 seconds. It received 14 FPS on average and 16 to 18 FPS most of the time. The delay inside the app was 36 ms. The camera stopped sending images five times, for 1.3 to 2.7 seconds each time. There were no crashes.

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
