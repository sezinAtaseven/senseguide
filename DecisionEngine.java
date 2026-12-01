import java.util.ArrayList;

public class DecisionEngine {
    public static String bolgeBul(int konum) {
        if (konum < 107) {
            return "SOL";
        } else if (konum < 213) {
            return "ORTA";
        } else {
            return "SAĞ";
        }
    }

    public static String kararVer(ArrayList<Detection> nesneler) {
        StringBuilder uyari = new StringBuilder();

        for (Detection tespit : nesneler) {
            if (tespit.getGuven() >= 0.4) {
                if (uyari.length() > 0) {
                    uyari.append("\n");
                }

                String bolge = bolgeBul(tespit.getKonum());
                uyari.append("Dikkat, ").append(bolge)
                     .append(" bölgede ").append(tespit.getNesne())
                     .append(" tespit edildi.");
            }
        }

        if (uyari.length() == 0) {
            return "Engel tespit edilmedi";
        }

        return uyari.toString();
    }
}
