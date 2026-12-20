# Licenses

This page lists the software, model, and tools that SenseGuide AI uses. All of them are free. It is a summary and not legal advice.

| Part | Use | License | In the APK |
| --- | --- | --- | --- |
| [YOLO26n and Ultralytics](https://github.com/ultralytics/ultralytics) | Detection model, model conversion, Python prototype | AGPL-3.0 | The converted model |
| [LiteRT](https://github.com/google-ai-edge/LiteRT) 2.5.0 | Runs the model on Android | Apache-2.0 | Yes |
| [eSpeak NG](https://github.com/espeak-ng/espeak-ng) 1.52.0 | Created the sound files on a computer | GPL-3.0 or later | Only the sound files |
| [OpenCV](https://github.com/opencv/opencv-python) | Camera and images in Python | Apache-2.0 | No |
| [ESP32 camera web server](https://github.com/espressif/arduino-esp32) | Example program for the camera in `cameratest` | Apache-2.0 (in the file headers) | No |
| [JUnit 4](https://github.com/junit-team/junit4) | Automated tests | EPL-1.0 | No |
| [AndroidX Test](https://github.com/android/android-test) | Tests on a device | Apache-2.0 | No |

## What This Means

- **AGPL-3.0:** If you give the app to other people, you must also give them the source code of the project under AGPL-3.0. A closed or commercial product needs a different license from Ultralytics.
- **Apache-2.0:** You can use and share the software. Keep the license and copyright texts.
- **GPL-3.0:** The app does not contain the eSpeak NG program. It contains only the sounds that the program made.

The project has no license of its own yet. The project team must choose one before they share the app with other people. Because of YOLO26, AGPL-3.0 is the suitable choice.
