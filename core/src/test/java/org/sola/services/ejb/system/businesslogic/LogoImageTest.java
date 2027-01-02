package org.sola.services.ejb.system.businesslogic;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;
import org.sola.common.SOLAException;

class LogoImageTest {

    private static byte[] picture(int width, int height, int type, String format) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(width, height, type), format, out);
        return out.toByteArray();
    }

    private static BufferedImage made(byte[] file) throws Exception {
        return ImageIO.read(new ByteArrayInputStream(LogoImage.toPng(file)));
    }

    @Test
    void aPictureKeepsItsShapeAndIsMadeSmaller() throws Exception {
        BufferedImage small = made(picture(300, 100, BufferedImage.TYPE_INT_ARGB, "png"));
        assertEquals("300x100", small.getWidth() + "x" + small.getHeight());
        assertEquals(0, small.getRGB(5, 5) >>> 24, "stays see-through");
        BufferedImage large = made(picture(4000, 1000, BufferedImage.TYPE_INT_RGB, "jpg"));
        assertEquals("800x200", large.getWidth() + "x" + large.getHeight());
    }

    @Test
    void nothingElseInTheFileIsKept() throws Exception {
        byte[] file = picture(10, 10, BufferedImage.TYPE_INT_RGB, "png");
        byte[] extra = "<script>extra</script>".getBytes(StandardCharsets.US_ASCII);
        byte[] both = Arrays.copyOf(file, file.length + extra.length);
        System.arraycopy(extra, 0, both, file.length, extra.length);
        assertFalse(new String(LogoImage.toPng(both), StandardCharsets.ISO_8859_1).contains("script"));
    }

    @Test
    void otherFilesAreRefused() throws Exception {
        byte[] good = picture(10, 10, BufferedImage.TYPE_INT_RGB, "png");
        for (byte[] wrong : new byte[][]{new byte[0], "%PDF-1.4".getBytes(StandardCharsets.US_ASCII), Arrays.copyOf(good, 30), picture(5001, 1, BufferedImage.TYPE_INT_RGB, "png"), Arrays.copyOf(good, 2 * 1024 * 1024 + 1)}) {
            assertThrows(SOLAException.class, () -> LogoImage.toPng(wrong));
        }
    }
}
