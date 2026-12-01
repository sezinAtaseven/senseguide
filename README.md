# SenseGuide AI

## Project Overview

SenseGuide AI is an ESP32-CAM-based smart glasses research prototype for people who are blind or have low vision. It explores how a wearable camera and object detection could help users become aware of nearby obstacles.

## System Architecture

The ESP32-CAM connects to Wi-Fi and serves a live video stream over the local network. Separately, a Java decision engine takes detection records as input and generates text alerts based on each object's horizontal position and confidence score. The Java tests supply sample detections. Connecting live video to object detection and alert delivery is planned.

## Technologies

- **ESP32-CAM and Arduino C++** for camera capture, Wi-Fi connectivity, and HTTP video streaming.
- **Java** for detection records, decision logic, and automated tests.

## Implemented Features

- The Java `Detection` class stores an object label, horizontal position, and confidence score.
- `DecisionEngine` filters detections by confidence, groups them into left, center, or right regions, and generates Turkish text alerts.
- Automated decision tests cover region boundaries, confidence filtering, and empty detection lists.
- The ESP32-CAM connects to Wi-Fi and provides a live camera stream.

## Upcoming Features

- Integrate Python and OpenCV to process frames from the live stream.
- Use YOLO to detect objects in camera frames.
- Develop an Android application.
- Deliver voice notifications in Turkish.
- Evaluate detection accuracy and end-to-end latency.

## Development Log

- Created the Java detection model and decision engine.
- Added automated checks for alert generation and boundary cases.
- Added ESP32-CAM Wi-Fi connectivity and live streaming.

## Limitations

SenseGuide AI is a research prototype and cannot guarantee safe navigation. It should not be relied on for navigation or obstacle avoidance. The current decision tests use sample inputs, and the live camera stream has yet to be connected to object detection. End-to-end accuracy and latency have yet to be evaluated.
