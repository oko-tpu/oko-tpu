package ru.tpu.oko.ratings.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import ru.tpu.oko.common.error.ApiException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.concurrent.Semaphore;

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
                png(1601, 1), "screenshots[0].data"))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void acceptsImageAtSizeLimit() throws Exception {
        NewAttachment image = processor.process("image/png", png(1600, 1600), "screenshots[0].data");
        assertThat(image.data().length).isLessThanOrEqualTo(ScreenshotProcessor.MAX_SCREENSHOT_BYTES);
    }

    @Test
    void returnsRateLimitWhenAllSlotsAreBusyAndReleasesSlotOnFailure() throws Exception {
        Semaphore slots = new Semaphore(0);
        ScreenshotProcessor limited = new ScreenshotProcessor(slots);
        byte[] image = png(1, 1);
        assertThatThrownBy(() -> limited.process("image/png", image, "screenshots[0].data"))
                .isInstanceOfSatisfying(ApiException.class, error -> {
                    assertThat(error.status()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
                    assertThat(error.retryAfterSeconds()).isEqualTo(1);
                });
        slots.release();
        assertThatThrownBy(() -> limited.process("image/png", new byte[]{1, 2, 3}, "screenshots[0].data"))
                .isInstanceOf(ApiException.class);
        assertThat(limited.process("image/png", image, "screenshots[0].data").contentType()).isEqualTo("image/jpeg");
        assertThat(slots.availablePermits()).isEqualTo(1);
    }

    private static byte[] png(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
