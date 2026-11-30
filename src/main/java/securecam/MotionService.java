package securecam;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

@Service
public class MotionService {

    private final CameraService cameraService;
    private final HttpClient httpClient = HttpClient.newHttpClient();

    @Value("${motion.captures-dir:captures}")
    private String capturesDir;

    @Value("${motion.webhook-url:}")
    private String webhookUrl;

    private BufferedImage previousFrame;
    private long lastAlertTime = 0;

    public MotionService(CameraService cameraService) {
        this.cameraService = cameraService;
    }

    @Scheduled(fixedDelay = 200)
    public void checkMotion() {
        try {
            BufferedImage currentFrame = cameraService.getFrame();

            if (previousFrame != null && hasMotion(previousFrame, currentFrame)) {
                long now = System.currentTimeMillis();
                // Trimitem alertă cel mult o dată la 3 secunde
                if (now - lastAlertTime > 3_000) {
                    lastAlertTime = now;
                    String fileName = savePhoto(currentFrame);
                    sendWebhook(fileName);
                }
            }

            previousFrame = currentFrame;
        } catch (Exception e) {
            System.out.println("Eroare la verificarea miscarii: " + e.getMessage());
        }
    }

    private boolean hasMotion(BufferedImage prev, BufferedImage curr) {
        int width = Math.min(prev.getWidth(), curr.getWidth());
        int height = Math.min(prev.getHeight(), curr.getHeight());
        int changedPixels = 0;
        int checkedPixels = 0;

        // Verificăm din 4 în 4 pixeli -> de 16x mai rapid
        for (int y = 0; y < height; y += 4) {
            for (int x = 0; x < width; x += 4) {
                int gray1 = getBrightness(prev.getRGB(x, y));
                int gray2 = getBrightness(curr.getRGB(x, y));

                if (Math.abs(gray1 - gray2) > 25) {
                    changedPixels++;
                }
                checkedPixels++;
            }
        }

        // Dacă s-au schimbat peste 1.5% din pixelii verificați, avem mișcare
        return (double) changedPixels / checkedPixels > 0.015;
    }

    private int getBrightness(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        return (r + g + b) / 3;
    }

    private String savePhoto(BufferedImage image) throws Exception {
        File folder = new File(capturesDir);
        if (!folder.exists()) {
            folder.mkdirs();
        }

        String timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
        String fileName = "miscare_" + timestamp + ".jpg";
        File outputFile = new File(folder, fileName);

        ImageIO.write(image, "jpg", outputFile);
        System.out.println("Miscare detectata! Poza salvata: " + outputFile.getPath());
        return fileName;
    }

    private void sendWebhook(String fileName) {
        if (webhookUrl == null || webhookUrl.isBlank()) {
            return;
        }

        try {
            String json = "{\"content\": \"[SecureCam] Miscare detectata! Captura salvata: " + fileName + "\"}";

            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(webhookUrl))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(json))
                    .build();

            httpClient.sendAsync(request, HttpResponse.BodyHandlers.discarding());
        } catch (Exception e) {
            System.out.println("Eroare la trimiterea webhook-ului: " + e.getMessage());
        }
    }
}