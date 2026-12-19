# Model Conversion

This page explains how we convert the pre-trained YOLO26n model to LiteRT (`.tflite`) and how we checked the result. The model files are not stored in this repository. Follow these steps to create them again.

## Environment

We run the conversion in Google Colab because the `litert-converter` package has no Windows version. A GPU is not needed.

| Package | Version |
| --- | --- |
| `ultralytics` | 8.4.226 |
| `litert-torch` | 0.10.0 |
| `ai-edge-litert` | 2.3.0 |
| `ai-edge-quantizer` | 0.10.1 |

## Conversion Steps

Install the packages in the first Colab cell. If Colab asks for a restart, restart the session before you continue.

```python
!pip install -q ultralytics==8.4.226 litert-torch==0.10.0 ai-edge-litert==2.3.0 ai-edge-quantizer==0.10.1
```

Upload your local `yolo26n.pt` file in the second cell. This way, we convert the same file that we use on the computer. The printed hash must match the source hash in the [Files](#files) table.

```python
import hashlib
from pathlib import Path
from google.colab import files

files.upload()  # Choose yolo26n.pt
print("sha256:", hashlib.sha256(Path("yolo26n.pt").read_bytes()).hexdigest())
```

Convert the model and create the label file in the third cell.

```python
from ultralytics import YOLO

model = YOLO("yolo26n.pt")
names = [model.names[i] for i in range(len(model.names))]
Path("labels.txt").write_text("\n".join(names) + "\n", encoding="utf-8")

out = model.export(format="litert", quantize="w8a32", imgsz=320, nms=False)
print("Model:", out)

files.download(out)
files.download("labels.txt")
```

Put `yolo26n_w8a32.tflite` and `labels.txt` in the project root.

- `quantize="w8a32"` stores the weights as 8-bit integers and keeps the activations as 32-bit floats. The file size went from 9.40 MiB to 2.64 MiB.
- `nms=False` selects the NMS-free output of YOLO26. The app does not need extra code to remove overlapping boxes.

## Files

| File | SHA-256 |
| --- | --- |
| `yolo26n.pt` (source) | `9b09cc8bf347f0fc8a5f7657480587f25db09b34bf33b0652110fb03a8ad4fef` |
| `yolo26n_w8a32.tflite` | `9a929c71a5e6cd243a568cfa48d760735e1c3a9d59c40778a588e64479f8b2ed` |

The `.tflite` file contains the export date, so a new export will have a different hash.

## Input and Output

| Tensor | Shape | Type |
| --- | --- | --- |
| Input | `(1, 3, 320, 320)` | `float32` |
| Output | `(1, 300, 6)` | `float32` |

**Input:** RGB values from 0 to 1 in NCHW order (all red values, then green, then blue). Resize the image without changing its aspect ratio and fill the empty area with gray (114).

**Output:** Up to 300 rows, sorted by confidence. Each row is `x1, y1, x2, y2, confidence, class_id`. The coordinates are pixels in the 320x320 input image. They can be a few pixels outside the image, so the app should limit them to the image area. The app must also remove the gray padding and scale the boxes back to the camera frame. `class_id` is the line number in `labels.txt`, starting from 0.

## Validation

We gave the same 320x320 input to both models on a Windows computer (December 19, 2026). The `.tflite` model ran with `ai-edge-litert` 2.5.0 and the `.pt` model with `ultralytics` 8.4.225. A match needs the same class, an IoU of at least 0.8, and a confidence of at least 0.4 in both models.

| Image | `.pt` boxes | Matched in `.tflite` |
| --- | ---: | ---: |
| Project test photo | 2 | 2 |
| Upper part of the test photo, 320x240 | 3 | 2 |
| Upper part of the test photo, 640x480 | 5 | 5 |
| Ultralytics sample `bus.jpg` | 4 | 4 |
| Ultralytics sample `zidane.jpg` | 2 | 2 |
| **Total** | **16** | **15** |

- The mean IoU was 0.98 and the lowest IoU was 0.97.
- The mean confidence difference was 0.02 and the largest was 0.06.
- One box did not match. The potted plant was found in the same place, but its confidence changed from 0.41 to 0.35, which is below the limit.

This check shows that the conversion works correctly. It does not measure detection accuracy, and the images did not come from the ESP32-CAM.

### Two Detection Heads

YOLO26 has two detection heads. Ultralytics uses the default head with NMS unless `nms=False` is set, and the Python scripts in this project use that default. The `.tflite` model uses the NMS-free head. Use `nms=False` in Python when you compare results with the app.

The two heads can give different results. In the images above, the default head found 21 boxes and the NMS-free head found 16 at the same confidence limit of 0.4. We still need to compare them on ESP32-CAM frames.
