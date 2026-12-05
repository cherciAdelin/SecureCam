package securecam;

import org.junit.jupiter.api.Test;
import java.awt.image.BufferedImage;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class CameraAndStreamTest {

    @Test
    void simulatedCameraReturnsValidFrame() throws Exception {
        CameraService camera = new CameraService();
        BufferedImage frame = camera.getFrame();
        assertNotNull(frame);
        assertEquals(640, frame.getWidth());
        assertEquals(480, frame.getHeight());
    }

    @Test
    void tempLinkGeneratesValidTokenUrl() {
        StreamController controller = new StreamController(new CameraService());
        Map<String, String> response = controller.createTempLink(30);
        assertTrue(response.get("link").startsWith("/stream?token="));
        assertEquals("30", response.get("valabilSecunde"));
    }
}