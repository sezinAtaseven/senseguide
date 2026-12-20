# Licenses

SenseGuide AI uses the [AGPL-3.0](../LICENSE) license. The parts from other projects keep their own licenses.

This page lists the software, model, and tools that SenseGuide AI uses. All of them are free. It is a summary and not legal advice.

| Part | Use | License | In the APK |
| --- | --- | --- | --- |
| [YOLO26n and Ultralytics](https://github.com/ultralytics/ultralytics) | Detection model, model conversion, Python prototype | AGPL-3.0 | The converted model |
| [LiteRT](https://github.com/google-ai-edge/LiteRT) 2.5.0 | Runs the model on Android | Apache-2.0 | Yes |
| [AndroidX](https://developer.android.com/jetpack/androidx) | Small libraries that LiteRT needs | Apache-2.0 | Yes |
| [Kotlin](https://kotlinlang.org/) and [kotlinx.coroutines](https://github.com/Kotlin/kotlinx.coroutines) | Libraries that LiteRT needs | Apache-2.0 | Yes |
| [Guava](https://github.com/google/guava), Error Prone, J2ObjC, and [JSpecify](https://jspecify.dev/) annotations | Libraries that LiteRT needs | Apache-2.0 | Yes |
| [eSpeak NG](https://github.com/espeak-ng/espeak-ng) 1.52.0 | Created the sound files on a computer | GPL-3.0 or later | Only the sound files |
| [OpenCV](https://github.com/opencv/opencv-python) | Camera and images in Python | Apache-2.0 | No |
| [ESP32 camera web server](https://github.com/espressif/arduino-esp32) | Example program for the camera in `cameratest` | Apache-2.0 (in the file headers) | No |
| [JUnit 4](https://github.com/junit-team/junit4) | Automated tests | EPL-1.0 | No |
| [AndroidX Test](https://github.com/android/android-test) | Tests on a device | Apache-2.0 | No |

## Notices in the APK

Each APK contains the license texts in `assets/licenses`. An APK is a ZIP file, so you can open it and read them. The source files are in [`android-app/app/src/main/notices/licenses`](../android-app/app/src/main/notices/licenses).

| File | Content |
| --- | --- |
| `NOTICE.txt` | List of all parts of the app |
| `AGPL-3.0.txt` | License of this project and of YOLO26 |
| `LITERT_LICENSE.txt` | License of LiteRT, with the Apache-2.0 text |
| `LITERT_THIRD_PARTY_NOTICE.txt` | Notices of the software inside LiteRT, copied from the LiteRT package |

## What This Means

- **AGPL-3.0:** If you give the app to other people, you must also give them the source code under AGPL-3.0. Share the repository or add a copy of the source code to the APK. A closed product needs a different license from Ultralytics.
- **Apache-2.0:** You can use and share the software. Keep the license and copyright texts.
- **GPL-3.0:** The app does not contain the eSpeak NG program. It contains only the sounds that the program made.

Update `NOTICE.txt` and this page when you add a library or change a version.
