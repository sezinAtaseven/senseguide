import cv2
from ultralytics import YOLO

turkce_isimler = {
    "person": "insan",
    "chair": "sandalye",
    "car": "araba",
    "bicycle": "bisiklet",
    "motorcycle": "motosiklet",
    "dog": "köpek",
    "cat": "kedi",
    "bottle": "şişe",
    "potted plant": "saksı",
    "dining table": "masa",
    "bed": "yatak",
    "bench": "bank",
    "bus": "otobüs",
    "truck": "kamyon"
}

model = YOLO("yolo26n.pt")

ip = input("Kameranin IP adresi: ")
url = f"http://{ip}:81/stream"

kamera = cv2.VideoCapture(url)

while True:
    basarili, kare = kamera.read()

    if not basarili:
        print("Goruntu alinamadi")
        break

    # Kamera goruntuyu aynali gonderir. Sol ve sagin dogru olmasi icin geri cevrilir.
    kare = cv2.flip(kare, 1)

    sonuclar = model(
        kare,
        conf=0.4,
        imgsz=320,
        verbose=False
    )

    boxes = sonuclar[0].boxes
    yukseklik, genislik = sonuclar[0].orig_shape

    tespitler = []

    for box in boxes:
        sinif_id = int(box.cls.item())
        nesne = model.names[sinif_id]
        nesne = turkce_isimler.get(nesne, nesne)

        guven = box.conf.item()

        x1, y1, x2, y2 = box.xyxy[0].tolist()

        merkez_x = (x1 + x2) / 2

        kutu_genisligi = x2 - x1
        kutu_yuksekligi = y2 - y1

        konum = min(319, max(0, int(merkez_x * 320 / genislik)))

        tespitler.append((nesne, konum, guven))

    print(tespitler)

    islenmis_kare = sonuclar[0].plot()

    cv2.imshow(
        "SenseGuide AI - Detection Data",
        islenmis_kare
    )

    tus = cv2.waitKey(1) & 0xFF

    if tus == ord("s"):
        with open("detections.tsv", "w", encoding="utf-8") as dosya:
            for nesne, konum, guven in tespitler:
                dosya.write(f"{nesne}\t{konum}\t{guven}\n")

        print("Kaydedilen nesne sayisi:", len(tespitler))
        break

    if tus == ord("q"):
        break

kamera.release()
cv2.destroyAllWindows()