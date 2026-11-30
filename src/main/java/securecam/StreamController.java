package securecam;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@RestController
public class StreamController {

    private final CameraService cameraService;
    private final Map<String, Long> tempTokens = new ConcurrentHashMap<>();

    public StreamController(CameraService cameraService) {
        this.cameraService = cameraService;
    }

    @GetMapping("/api/temp-link")
    public Map<String, String> createTempLink(@RequestParam(defaultValue = "30") int seconds) {
        String token = UUID.randomUUID().toString();
        long expireAt = System.currentTimeMillis() + (seconds * 1000L);
        tempTokens.put(token, expireAt);

        return Map.of(
                "link", "/stream?token=" + token,
                "valabilSecunde", String.valueOf(seconds)
        );
    }

    @GetMapping("/stream")
    public void streamVideo(@RequestParam(required = false) String token,
                            Authentication auth,
                            HttpServletResponse response) throws IOException {

        boolean isLoggedIn = auth != null
                && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken);

        if (!isLoggedIn && !isTokenValid(token)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acces interzis sau link expirat.");
        }

        response.setContentType("multipart/x-mixed-replace; boundary=frame");
        OutputStream out = response.getOutputStream();

        try {
            while (!Thread.currentThread().isInterrupted()) {
                if (!isLoggedIn && !isTokenValid(token)) {
                    sendJpegFrame(out, createExpiredImage());
                    System.out.println("Link-ul temporar a expirat. Stream oprit.");
                    break;
                }

                sendJpegFrame(out, cameraService.getFrame());
                Thread.sleep(100);
            }
        } catch (IOException ignored) {
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void sendJpegFrame(OutputStream out, BufferedImage image) throws IOException {
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", baos);
        byte[] imageBytes = baos.toByteArray();

        String header = "--frame\r\n"
                + "Content-Type: image/jpeg\r\n"
                + "Content-Length: " + imageBytes.length + "\r\n\r\n";

        out.write(header.getBytes(StandardCharsets.UTF_8));
        out.write(imageBytes);
        out.write("\r\n".getBytes(StandardCharsets.UTF_8));
        out.flush();
    }

    private BufferedImage createExpiredImage() {
        BufferedImage img = new BufferedImage(640, 480, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(Color.BLACK);
        g.fillRect(0, 0, 640, 480);
        g.setColor(Color.RED);
        g.setFont(new Font("Monospaced", Font.BOLD, 28));
        g.drawString("LINK TEMPORAR EXPIRAT", 130, 240);
        g.dispose();
        return img;
    }

    private boolean isTokenValid(String token) {
        if (token == null) {
            return false;
        }
        Long expireAt = tempTokens.get(token);
        if (expireAt == null) {
            return false;
        }
        if (System.currentTimeMillis() > expireAt) {
            tempTokens.remove(token);
            return false;
        }
        return true;
    }
}