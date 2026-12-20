import com.senseguide.app.DecisionEngine;
import com.senseguide.app.Detection;

import java.util.ArrayList;
import java.util.List;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.charset.StandardCharsets;
import java.io.IOException;

public class LiveTest {

    public static void main(String[] args) throws IOException {

        ArrayList<Detection> nesneler = new ArrayList<>();

        List<String> satirlar = Files.readAllLines(
            Path.of("detections.tsv"),
            StandardCharsets.UTF_8
        );

        for (String satir : satirlar) {

            String[] parcalar = satir.split("\t");

            String nesne = parcalar[0];
            int konum = Integer.parseInt(parcalar[1]);
            double guven = Double.parseDouble(parcalar[2]);

            Detection tespit = new Detection(
                nesne, konum, guven
            );

            nesneler.add(tespit);
        }

        String sonuc = DecisionEngine.kararVer(nesneler);

        System.out.println(sonuc);
    }
}