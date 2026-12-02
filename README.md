# SenseGuide AI

## Project Overview

SenseGuide AI is an ESP32-CAM-based smart glasses research prototype for people who are blind or have low vision. It explores how a wearable camera and object detection could help users become aware of nearby obstacles.

## System Architecture

The ESP32-CAM sends live video over Wi-Fi on the local network. On a computer, Python uses OpenCV to read the stream and pass each frame to YOLO26n. The computer displays the frames with bounding boxes, class labels, and confidence scores.

The Java decision engine uses an object's horizontal position and confidence score to generate Turkish text alerts. It currently runs with sample detection records. The connection between YOLO26n and the Java decision engine is still planned.

## Technologies

- **ESP32-CAM and Arduino C++** for camera capture, Wi-Fi connectivity, and HTTP video streaming.
- **Python** for running the detection scripts in a virtual environment.
- **OpenCV** for reading the live stream and displaying camera frames.
- **Ultralytics and YOLO26n** for object detection with a pre-trained model.
- **Java** for detection records, decision logic, and automated tests.

## Implemented Features

- The Java `Detection` class stores an object label, horizontal position, and confidence score.
- `DecisionEngine` filters detections by confidence, groups them into left, center, or right regions, and generates Turkish text alerts.
- Automated decision tests cover region boundaries, confidence filtering, and empty detection lists.
- The ESP32-CAM connects to Wi-Fi and provides a live camera stream.
- OpenCV reads and displays the live camera stream on a computer.
- The pre-trained YOLO26n model detects objects in a static test image and in live camera frames.
- The live preview shows bounding boxes, class labels, and confidence scores.

## Upcoming Features

- Connect live YOLO26n detections to the Java decision engine.
- Develop an Android application.
- Deliver voice notifications in Turkish.
- Train a model for the project's needs.
- Evaluate detection accuracy and end-to-end latency.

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

## Limitations

SenseGuide AI is a research prototype. It should not be relied on for safe navigation or obstacle avoidance.

The Java decision engine still uses sample inputs and has yet to receive live YOLO detections. The Android app, voice notifications, and model training are still pending. The prototype currently uses the pre-trained YOLO26n model.

The timing results cover only the processing steps for one photo on a computer. Android performance, end-to-end latency, and detection accuracy still need to be measured.
