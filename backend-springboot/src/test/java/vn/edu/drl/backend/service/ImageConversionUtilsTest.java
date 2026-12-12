package vn.edu.drl.backend.service;

import org.junit.jupiter.api.Test;
import vn.edu.drl.backend.service.engine.ImageConversionUtils;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;

class ImageConversionUtilsTest {

    @Test
    void testRemoveBackgroundFromGrayPaper() throws Exception {
        // Tạo ảnh mô phỏng chữ ký chụp trên giấy có nền xám/bóng (RGB: 230, 235, 238)
        int width = 120;
        int height = 60;
        BufferedImage img = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(230, 235, 238));
        g.fillRect(0, 0, width, height);

        // Vẽ nét chữ ký mực xanh (RGB: 25, 60, 180)
        g.setColor(new Color(25, 60, 180));
        g.drawLine(30, 30, 90, 30);
        g.dispose();

        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);
        String base64 = "data:image/png;base64," + Base64.getEncoder().encodeToString(baos.toByteArray());

        // Thực hiện tách nền
        String cleaned = ImageConversionUtils.removeBackground(base64);

        assertNotNull(cleaned);
        assertTrue(cleaned.startsWith("data:image/png;base64,"));

        byte[] cleanedBytes = Base64.getDecoder().decode(cleaned.substring("data:image/png;base64,".length()));
        BufferedImage resultImg = ImageIO.read(new ByteArrayInputStream(cleanedBytes));
        assertNotNull(resultImg);

        // Góc trên cùng (nền giấy) phải biến thành trong suốt (alpha = 0)
        int cornerAlpha = (resultImg.getRGB(0, 0) >> 24) & 0xFF;
        assertEquals(0, cornerAlpha, "Màu nền giấy phải được tách thành trong suốt hoàn toàn");
    }

    @Test
    void testAreSignaturesVisuallyIdenticalAcrossDifferentCroppingAndBackgrounds() {
        String sigB1 = ImageConversionUtils.generateSpecimenPngBase64("Nguyen Van B", "Sinh Vien", new Color(20, 40, 160));
        String sigB2 = ImageConversionUtils.removeBackground(sigB1);
        String sigA = ImageConversionUtils.generateSpecimenPngBase64("Tran Thi A", "Sinh Vien", new Color(20, 40, 160));

        assertTrue(ImageConversionUtils.areSignaturesVisuallyIdentical(sigB1, sigB2),
                "Cùng một ảnh chữ ký trước và sau khi tách nền/crop phải được nhận diện là trùng lặp");
        assertFalse(ImageConversionUtils.areSignaturesVisuallyIdentical(sigB1, sigA),
                "Hai chữ ký của hai người khác nhau không được báo trùng lặp");
    }

    @Test
    void testEdgeCasesAndHeicDetection() throws Exception {
        assertFalse(ImageConversionUtils.isHeic(null));
        assertFalse(ImageConversionUtils.isHeic("data:image/png;base64,AAA"));
        assertTrue(ImageConversionUtils.isHeic("data:image/heic;base64,AAA"));
        assertTrue(ImageConversionUtils.isHeic("data:image/heif;base64,AAA"));

        assertNull(ImageConversionUtils.ensureStandardWebImage(null));
        assertEquals("", ImageConversionUtils.ensureStandardWebImage(""));
        String png = "data:image/png;base64,AAA";
        assertEquals(png, ImageConversionUtils.ensureStandardWebImage(png));

        assertNull(ImageConversionUtils.removeBackground(null));
        assertEquals("  ", ImageConversionUtils.removeBackground("  "));
        String svg = "data:image/svg+xml;base64,PHN2Zz48L3N2Zz4=";
        assertEquals(svg, ImageConversionUtils.removeBackground(svg));
        assertEquals("not-base64!!!", ImageConversionUtils.removeBackground("not-base64!!!"));

        assertFalse(ImageConversionUtils.areSignaturesVisuallyIdentical(null, png));
        assertFalse(ImageConversionUtils.areSignaturesVisuallyIdentical(png, null));
        assertFalse(ImageConversionUtils.areSignaturesVisuallyIdentical("invalid", "invalid2"));

        // Dark background / transparent PNG / JPEG path in removeBackground
        BufferedImage smallImg = new BufferedImage(40, 20, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = smallImg.createGraphics();
        g2.setColor(Color.WHITE);
        g2.fillRect(0, 0, 40, 20);
        g2.setColor(Color.BLACK);
        g2.drawLine(5, 5, 35, 15);
        g2.dispose();
        ByteArrayOutputStream b2 = new ByteArrayOutputStream();
        ImageIO.write(smallImg, "png", b2);
        String smallB64 = "data:image/png;base64," + Base64.getEncoder().encodeToString(b2.toByteArray());
        assertNotNull(ImageConversionUtils.removeBackground(smallB64));
        assertNotNull(ImageConversionUtils.ensureStandardWebImage(smallB64));

        // Raw base64 without data: prefix and HEIC path
        String rawOnly = Base64.getEncoder().encodeToString(b2.toByteArray());
        assertNotNull(ImageConversionUtils.removeBackground(rawOnly));
        String heic = "data:image/heic;base64," + Base64.getEncoder().encodeToString("not-real-heic".getBytes());
        assertNotNull(ImageConversionUtils.ensureStandardWebImage(heic));
    }
}
