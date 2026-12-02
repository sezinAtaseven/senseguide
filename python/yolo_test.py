from ultralytics import YOLO

model = YOLO("yolo26n.pt")

sonuclar= model("python/test.jpeg", conf=0.4)

sonuclar[0].show()