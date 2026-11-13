package com.anupam.claimsai.ai.llm;

import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

import javax.imageio.ImageIO;

import com.anupam.claimsai.ai.AiException;
import com.anupam.claimsai.ai.AiImage;
import com.anupam.claimsai.config.ClaimsAiProperties;
import org.springframework.stereotype.Component;

/**
 * Builds the base64 data URL sent to the model. The image is downscaled and re-encoded as JPEG, which keeps the
 * payload small and also drops EXIF metadata (GPS, device ids) so it never leaves the system.
 */
@Component
public class ImageDataUrls {

    private final ClaimsAiProperties props;

    public ImageDataUrls(ClaimsAiProperties props) {
        this.props = props;
    }

    public String toDataUrl(AiImage image) {
        try {
            BufferedImage source = ImageIO.read(new ByteArrayInputStream(image.content()));
            if (source == null) {
                throw new AiException("Image could not be decoded for the model");
            }
            BufferedImage rgb = scaledRgb(source);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(rgb, "jpg", out);
            return "data:image/jpeg;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw new AiException("Image could not be encoded for the model");
        }
    }

    private BufferedImage scaledRgb(BufferedImage source) {
        int max = props.maxImageDimension();
        double scale = Math.min(1.0, (double) max / Math.max(source.getWidth(), source.getHeight()));
        int w = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int h = Math.max(1, (int) Math.round(source.getHeight() * scale));
        BufferedImage target = new BufferedImage(w, h, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = target.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.drawImage(source, 0, 0, w, h, java.awt.Color.WHITE, null);
        } finally {
            g.dispose();
        }
        return target;
    }
}
