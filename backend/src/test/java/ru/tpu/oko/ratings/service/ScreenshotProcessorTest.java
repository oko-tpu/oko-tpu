package ru.tpu.oko.ratings.service;

import org.junit.jupiter.api.Test;
import ru.tpu.oko.common.error.ApiException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ScreenshotProcessorTest {

    private final ScreenshotProcessor processor = new ScreenshotProcessor();

    @Test
    void acceptsRealPngAndReencodesItToJpeg() throws Exception {
        NewAttachment result = processor.process("image/png", png(1, 1), "screenshots[0].data");
        assertThat(result.contentType()).isEqualTo("image/jpeg");
        assertThat(result.data()).hasSizeGreaterThan(3);
        assertThat(result.data()[0] & 0xFF).isEqualTo(0xFF);
        assertThat(result.data()[1] & 0xFF).isEqualTo(0xD8);
        assertThat(result.data()[2] & 0xFF).isEqualTo(0xFF);
    }

    @Test
    void rejectsHeaderWithoutRealImage() {
        assertThatThrownBy(() -> processor.process("image/jpeg",
                new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF}, "screenshots[0].data"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsTooWideImageBeforeDecodingPixels() throws Exception {
        assertThatThrownBy(() -> processor.process("image/png",
                png(ScreenshotProcessor.MAX_SIDE + 1, 1), "screenshots[0].data"))
                .isInstanceOf(ApiException.class);
    }

    private static byte[] png(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
