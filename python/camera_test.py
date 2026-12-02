import cv2

url = "http://10.202.120.16:81/stream"

kamera = cv2.VideoCapture(url)

while True:
    basarili, kare = kamera.read()

    if not basarili:
        print("Goruntu alinamadi")
        break

    cv2.imshow("SenseGuide AI", kare)

    if cv2.waitKey(1) & 0xFF == ord("q"):
        break

kamera.release()
cv2.destroyAllWindows()