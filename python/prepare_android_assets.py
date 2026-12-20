"""Copies the model and test photos to the Android project.

It also runs the same LiteRT model in Python and saves the results, so the
Android test can compare its own detections with them. The created files are
listed in android-app/.gitignore because the photos can be private.
"""

import shutil
from pathlib import Path

import cv2
import numpy as np
import ultralytics
from ai_edge_litert.interpreter import Interpreter

ROOT = Path(__file__).resolve().parent.parent
MODEL = ROOT / "yolo26n_w8a32.tflite"
LABELS = ROOT / "labels.txt"
PHOTO = ROOT / "python" / "test.jpeg"
SAMPLES = Path(ultralytics.__file__).parent / "assets"
# The photo is only in the debug app.
PHOTO_ASSETS = ROOT / "android-app" / "app" / "src" / "debug" / "assets"
APP_ASSETS = ROOT / "android-app" / "app" / "src" / "main" / "assets"
TEST_ASSETS = ROOT / "android-app" / "app" / "src" / "androidTest" / "assets"

INPUT_SIZE = 320
# Lower than the app limit of 0.4, so the test can also show near misses.
MIN_CONFIDENCE = 0.2


def make_input(image):
    """Resizes the image, adds gray padding and returns an RGB NCHW tensor."""
    height, width = image.shape[:2]
    scale = min(INPUT_SIZE / width, INPUT_SIZE / height)
    new_width, new_height = round(width * scale), round(height * scale)
    pad_x, pad_y = (INPUT_SIZE - new_width) // 2, (INPUT_SIZE - new_height) // 2

    canvas = np.full((INPUT_SIZE, INPUT_SIZE, 3), 114, np.uint8)
    canvas[pad_y:pad_y + new_height, pad_x:pad_x + new_width] = cv2.resize(
        image, (new_width, new_height)
    )
    tensor = canvas[:, :, ::-1].transpose(2, 0, 1)[None].astype(np.float32) / 255
    return np.ascontiguousarray(tensor), (new_width, new_height, pad_x, pad_y)


def detect(interpreter, image):
    """Returns class id, confidence and box in pixels of the original image."""
    tensor, (new_width, new_height, pad_x, pad_y) = make_input(image)
    interpreter.set_tensor(interpreter.get_input_details()[0]["index"], tensor)
    interpreter.invoke()
    rows = interpreter.get_tensor(interpreter.get_output_details()[0]["index"])[0]

    height, width = image.shape[:2]
    detections = []
    for x1, y1, x2, y2, confidence, class_id in rows:
        if confidence < MIN_CONFIDENCE:
            continue
        xs = np.clip((np.array([x1, x2]) - pad_x) * width / new_width, 0, width)
        ys = np.clip((np.array([y1, y2]) - pad_y) * height / new_height, 0, height)
        detections.append((int(class_id), confidence, xs[0], ys[0], xs[1], ys[1]))
    return detections


def main():
    for path in (MODEL, LABELS, PHOTO):
        if not path.exists():
            raise SystemExit(f"File not found: {path}")
    for folder in (APP_ASSETS, PHOTO_ASSETS, TEST_ASSETS):
        folder.mkdir(parents=True, exist_ok=True)

    shutil.copyfile(MODEL, APP_ASSETS / MODEL.name)
    shutil.copyfile(LABELS, APP_ASSETS / LABELS.name)
    shutil.copyfile(PHOTO, PHOTO_ASSETS / "photo.jpg")

    # The small copy has the same size as an ESP32-CAM QVGA frame.
    photo = cv2.imread(str(PHOTO))
    height, width = photo.shape[:2]
    frame = photo[:min(height, width * 3 // 4)]
    images = {
        "photo.jpg": PHOTO,
        "photo_320x240.png": cv2.resize(frame, (320, 240), interpolation=cv2.INTER_AREA),
        "bus.jpg": SAMPLES / "bus.jpg",
        "zidane.jpg": SAMPLES / "zidane.jpg",
    }

    interpreter = Interpreter(str(MODEL), num_threads=4)
    interpreter.allocate_tensors()
    lines = []
    for name, source in images.items():
        target = TEST_ASSETS / name
        if isinstance(source, Path):
            shutil.copyfile(source, target)
        else:
            cv2.imwrite(str(target), source)
        detections = detect(interpreter, cv2.imread(str(target)))
        for class_id, *values in detections:
            lines.append("\t".join([name, str(class_id)] + [f"{v:.4f}" for v in values]))
        print(f"{name}: {sum(d[1] >= 0.4 for d in detections)} detections with confidence >= 0.4")

    (TEST_ASSETS / "images.txt").write_text("\n".join(images) + "\n", encoding="utf-8")
    (TEST_ASSETS / "expected.tsv").write_text("\n".join(lines) + "\n", encoding="utf-8")


if __name__ == "__main__":
    main()
