import cv2
from ultralytics import YOLO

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

    sonuclar = model(kare, conf=0.4, imgsz=320, verbose=False)

    islenmis_kare = sonuclar[0].plot()

    cv2.imshow("SenseGuide AI - Live Detection", islenmis_kare)

    if cv2.waitKey(1) & 0xFF == ord("q"):
        break

kamera.release()
cv2.destroyAllWindows()