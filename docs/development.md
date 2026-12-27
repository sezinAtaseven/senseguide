# Development Log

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

- Converted YOLO26n to LiteRT again in Google Colab and saved the steps and package versions in [Model Conversion](model-conversion.md).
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

#### Simulated stream tests

- Added the live camera screen to the Android app.
- Tested lost connections, damaged frames, and a very fast stream (110 FPS) with a simulated camera. The app connected again each time, and the typical delay inside the app stayed at about 37 ms.
- Ran the app for 10 minutes with a simulated 25 FPS stream. The speed did not drop, there were no crashes, and the tablet surface warmed from 33 °C to 38 °C.

#### Physical ESP32-CAM tests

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

#### Voice alert tests

- Added the decision engine, Turkish voice alerts, and camera connection messages to the Android app.
- Tested the rules on the tablet with a simulated camera: left, front, and right, close and far objects, several objects, one wrong frame, old images, a slow camera, a frozen image, and a lost connection. All alerts were as expected.
- Found that the real camera sends a mirrored image, so left and right were wrong. Corrected this in the app and checked it with mirrored test images.
- The Turkish voice of Google could not be downloaded to the tablet, and other apps cannot use the Samsung voice. We added our own sound files, so the app does not need them.

#### Physical camera and screen target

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
