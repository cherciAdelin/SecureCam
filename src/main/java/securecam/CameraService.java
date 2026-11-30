package securecam;

import com.github.sarxos.webcam.Webcam;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;

@Service
public class CameraService {

    @Value("${camera.mode:SIMULATED}")
    private String mode;

    private Webcam webcam;

    @PostConstruct
    public void init() {
        if ("LAPTOP".equalsIgnoreCase(mode)) {
            webcam = Webcam.getDefault();
            if (webcam == null) {
                throw new IllegalStateException("Nu s-a detectat nicio cameră pe laptop!");
            }
            webcam.setViewSize(new Dimension(640, 480));
            webcam.open();
        }
    }

    public BufferedImage getFrame() throws IOException {
        if ("LAPTOP".equalsIgnoreCase(mode)) {
            return captureFromLaptop();
        }
        return captureSimulated();
    }

    private BufferedImage captureFromLaptop() throws IOException {
        BufferedImage img = webcam.getImage();
        if (img == null) {
            throw new IOException("Nu s-a putut citi cadrul de la camera laptopului.");
        }
        return img;
    }

    private BufferedImage captureSimulated() {
        BufferedImage img = new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();

        // Fundal închis
        g.setColor(Color.DARK_GRAY);
        g.fillRect(0, 0, 640, 480);

        // Text cu ora curentă
        g.setColor(Color.GREEN);
        g.setFont(new Font("Monospaced", Font.BOLD, 20));
        String time = LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm:ss"));
        g.drawString("MOD SIMULAT - " + time, 20, 40);

        // Cerc portocaliu care apare la fiecare 10 secunde (simulează mișcarea)
        long seconds = System.currentTimeMillis() / 1000;
        if (seconds % 10 < 3) {
            int x = (int) ((System.currentTimeMillis() / 10) % 500);
            g.setColor(Color.ORANGE);
            g.fillOval(x, 200, 80, 80);
        }

        g.dispose();
        return img;
    }

    @PreDestroy
    public void close() {
        if (webcam != null && webcam.isOpen()) {
            webcam.close();
        }
    }
}