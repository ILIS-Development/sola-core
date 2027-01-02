package org.sola.services.ejb.system.businesslogic;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import org.sola.common.SOLAException;
import org.sola.common.messaging.ClientMessage;
import org.sola.services.digitalarchive.businesslogic.FileKind;

/** Draws an uploaded logo again as a PNG of a sensible size, so that nothing else in the file is kept. */
final class LogoImage {

    private static final int MOST_BYTES = 2 * 1024 * 1024;
    /** Looked at before the picture itself is read, as a small file can hold a huge one. */
    private static final int MOST_DOTS = 5000;
    private static final int KEEP_DOTS = 800;

    private LogoImage() {
    }

    static byte[] toPng(byte[] file) {
        FileKind kind = FileKind.of(file);
        if (file.length > MOST_BYTES || kind != FileKind.PNG && kind != FileKind.JPG) {
            throw new SOLAException(ClientMessage.CHECK_LOGO);
        }
        try (ImageInputStream in = ImageIO.createImageInputStream(new ByteArrayInputStream(file))) {
            Iterator<ImageReader> readers = ImageIO.getImageReadersBySuffix(kind.getExtension());
            ImageReader reader = readers.next();
            try {
                reader.setInput(in, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width > MOST_DOTS || height > MOST_DOTS) {
                    throw new SOLAException(ClientMessage.CHECK_LOGO);
                }
                return draw(reader.read(0), width, height);
            } finally {
                reader.dispose();
            }
        } catch (IOException | IllegalArgumentException | IndexOutOfBoundsException ex) {
            throw new SOLAException(ClientMessage.CHECK_LOGO, ex);
        }
    }

    private static byte[] draw(BufferedImage picture, int width, int height) throws IOException {
        double scale = Math.min(1, (double) KEEP_DOTS / Math.max(width, height));
        BufferedImage copy = new BufferedImage((int) Math.max(1, Math.round(width * scale)), (int) Math.max(1, Math.round(height * scale)), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = copy.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        graphics.drawImage(picture, 0, 0, copy.getWidth(), copy.getHeight(), null);
        graphics.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(copy, "png", out);
        return out.toByteArray();
    }
}
