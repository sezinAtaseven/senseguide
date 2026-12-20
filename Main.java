import com.senseguide.app.DecisionEngine;
import com.senseguide.app.Detection;

import java.util.ArrayList;

public class Main {
    public static void main(String[] args) {
        ArrayList<Detection> karisikTespitler = new ArrayList<>();
        karisikTespitler.add(new Detection("insan", 106, 0.75));
        karisikTespitler.add(new Detection("sandalye", 107, 0.4));
        karisikTespitler.add(new Detection("araba", 212, 0.45));
        karisikTespitler.add(new Detection("köpek", 213, 0.65));
        karisikTespitler.add(new Detection("bisiklet", 270, 0.39));

        sonucuKontrolEt("Karışık tespitler ve sınır değerleri", karisikTespitler,
                "Dikkat, SOL bölgede insan tespit edildi.\n"
                + "Dikkat, ORTA bölgede sandalye tespit edildi.\n"
                + "Dikkat, ORTA bölgede araba tespit edildi.\n"
                + "Dikkat, SAĞ bölgede köpek tespit edildi.");

        ArrayList<Detection> dusukGuvenliTespitler = new ArrayList<>();
        dusukGuvenliTespitler.add(new Detection("kedi", 100, 0.35));
        sonucuKontrolEt("Yalnızca düşük güvenli tespitler", dusukGuvenliTespitler,
                DecisionEngine.TESPIT_YOK);

        sonucuKontrolEt("Boş tespit listesi", new ArrayList<>(),
                DecisionEngine.TESPIT_YOK);
    }

    private static void sonucuKontrolEt(String senaryo, ArrayList<Detection> tespitler,
            String beklenen) {
        String sonuc = DecisionEngine.kararVer(tespitler);
        if (!beklenen.equals(sonuc)) {
            throw new AssertionError(senaryo + "\nBeklenen:\n" + beklenen
                    + "\nAlınan:\n" + sonuc);
        }

        System.out.println(senaryo + " (başarılı)");
        System.out.println(sonuc);
        System.out.println();
    }
}
