package ru.tpu.oko.ratings.service;

import org.springframework.stereotype.Component;
import ru.tpu.oko.common.error.ApiException;

import javax.imageio.IIOImage;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.ImageWriteParam;
import javax.imageio.ImageWriter;
import javax.imageio.stream.ImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Iterator;
import java.util.Locale;
import java.util.concurrent.Semaphore;

/**
 * Проверяет скриншот как настоящее изображение и перекодирует его в JPEG.
 * Размеры читаются из заголовка до декодирования. Лимит одновременных операций
 * защищает память сервера при параллельной загрузке изображений.
 */
@Component
public class ScreenshotProcessor {

    static final int MAX_SCREENSHOT_BYTES = 600 * 1024;
    static final int MAX_SIDE = 1600;
    private static final int MAX_CONCURRENT_PROCESSING = 2;

    private final Semaphore processingSlots;

    public ScreenshotProcessor() {
        this(new Semaphore(MAX_CONCURRENT_PROCESSING));
    }

    ScreenshotProcessor(Semaphore processingSlots) {
        this.processingSlots = processingSlots;
    }

    public NewAttachment process(String contentType, byte[] data, String field) {
        if (data == null || data.length == 0 || data.length > MAX_SCREENSHOT_BYTES) {
            throw ApiException.validation(field, "размер должен быть до 600 КБ");
        }
        if (!processingSlots.tryAcquire()) {
            throw ApiException.rateLimited(1);
        }
        try {
            return processImage(contentType, data, field);
        } finally {
            processingSlots.release();
        }
    }

    private NewAttachment processImage(String contentType, byte[] data, String field) {
        try (ImageInputStream input = ImageIO.createImageInputStream(new ByteArrayInputStream(data))) {
            if (input == null) {
                throw ApiException.validation(field, "не удалось прочитать изображение");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw ApiException.validation(field, "файл не является изображением");
            }
            ImageReader reader = readers.next();
            try {
                reader.setInput(input, true, true);
                if (!formatMatches(reader.getFormatName(), contentType)) {
                    throw ApiException.validation(field, "содержимое не соответствует типу изображения");
                }
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_SIDE || height > MAX_SIDE) {
                    throw ApiException.validation(field, "сторона изображения должна быть не больше 1600 пикселей");
                }
                BufferedImage source = reader.read(0);
                if (source == null) {
                    throw ApiException.validation(field, "не удалось прочитать изображение");
                }
                byte[] jpeg = encodeJpeg(source, width, height, field);
                return new NewAttachment("image/jpeg", jpeg);
            } finally {
                reader.dispose();
            }
        } catch (IOException e) {
            throw ApiException.validation(field, "не удалось прочитать изображение");
        }
    }

    private static boolean formatMatches(String actual, String contentType) {
        String format = actual == null ? "" : actual.toLowerCase(Locale.ROOT);
        if ("image/jpeg".equals(contentType)) {
            return "jpeg".equals(format) || "jpg".equals(format);
        }
        if ("image/png".equals(contentType)) {
            return "png".equals(format);
        }
        return false;
    }

    private static byte[] encodeJpeg(BufferedImage source, int width, int height, String field) throws IOException {
        BufferedImage rgb = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = rgb.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.drawImage(source, 0, 0, null);
        } finally {
            graphics.dispose();
        }

        byte[] encoded = null;
        for (float quality : new float[]{0.85f, 0.75f, 0.65f, 0.55f, 0.45f}) {
            encoded = writeJpeg(rgb, quality);
            if (encoded.length <= MAX_SCREENSHOT_BYTES) {
                return encoded;
            }
        }
        throw ApiException.validation(field, "изображение не уложилось в 600 КБ");
    }

    private static byte[] writeJpeg(BufferedImage image, float quality) throws IOException {
        ImageWriter writer = ImageIO.getImageWritersByFormatName("jpeg").next();
        try (ByteArrayOutputStream output = new ByteArrayOutputStream();
             MemoryCacheImageOutputStream stream = new MemoryCacheImageOutputStream(output)) {
            ImageWriteParam params = writer.getDefaultWriteParam();
            params.setCompressionMode(ImageWriteParam.MODE_EXPLICIT);
            params.setCompressionQuality(quality);
            writer.setOutput(stream);
            writer.write(null, new IIOImage(image, null, null), params);
            stream.flush();
            return output.toByteArray();
        } finally {
            writer.dispose();
        }
    }
}
