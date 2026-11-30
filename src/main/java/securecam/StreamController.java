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

    // Generează un link temporar (ex: /api/temp-link?seconds=30)
    @GetMapping("/api/temp-link")
    public Map<String, String> createTempLink(@RequestParam(defaultValue = "60") int seconds) {
        String token = UUID.randomUUID().toString();
        long expireAt = System.currentTimeMillis() + (seconds * 1000L);
        tempTokens.put(token, expireAt);

        return Map.of(
                "link", "/stream?token=" + token,
                "valabilSecunde", String.valueOf(seconds)
        );
    }

    // Trimite stream-ul video MJPEG
    @GetMapping("/stream")
    public void streamVideo(@RequestParam(required = false) String token,
                            Authentication auth,
                            HttpServletResponse response) throws IOException {

        boolean isLoggedIn = auth != null
                && auth.isAuthenticated()
                && !(auth instanceof AnonymousAuthenticationToken);

        // Dacă nu e logat cu user/parolă și nici nu are token valid, blocăm accesul
        if (!isLoggedIn && !isTokenValid(token)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Acces interzis sau link expirat.");
        }

        response.setContentType("multipart/x-mixed-replace; boundary=frame");
        OutputStream out = response.getOutputStream();

        try {
            while (!Thread.currentThread().isInterrupted()) {
                // Dacă folosește link temporar, verificăm la fiecare cadru dacă a expirat
                if (!isLoggedIn && !isTokenValid(token)) {
                    break;
                }

                BufferedImage frame = cameraService.getFrame();
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(frame, "jpg", baos);
                byte[] imageBytes = baos.toByteArray();

                String header = "--frame\r\n"
                        + "Content-Type: image/jpeg\r\n"
                        + "Content-Length: " + imageBytes.length + "\r\n\r\n";

                out.write(header.getBytes(StandardCharsets.UTF_8));
                out.write(imageBytes);
                out.write("\r\n".getBytes(StandardCharsets.UTF_8));
                out.flush();

                Thread.sleep(100); // ~10 cadre pe secundă
            }
        } catch (IOException ignored) {
            // Browserul a închis pagina
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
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