package ru.tpu.oko.ratings;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.ResultActions;
import ru.tpu.oko.ratings.service.AttachmentCleanupJob;
import ru.tpu.oko.support.IntegrationTest;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static ru.tpu.oko.support.Contract.matchesContract;

@TestPropertySource(properties = {
        "oko.attachments.max-bytes=5000",
        "oko.attachments.retention=1d"
})
class AttachmentStorageIT extends IntegrationTest {

    @Autowired
    private AttachmentCleanupJob cleanup;

    @Test
    void rejectsNewScreenshotWhenGlobalQuotaIsExceeded() throws Exception {
        long product = createProduct(OWNER, "Кабинет", "https://cabinet.example.org");
        String key = issueKey(OWNER, product, "public");
        allowScreenshots(product);

        widget(key, rating("quota-rater-1")).andExpect(status().isCreated());
        long ratingId = jdbc.queryForObject("select id from rating", Long.class);
        jdbc.update("insert into rating_attachment (rating_id, content_type, data) values (?, 'image/jpeg', ?)",
                ratingId, new byte[5000]);

        widget(key, rating("quota-rater-2"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.details[?(@.field == 'screenshots')]").exists());
        assertThat(jdbc.queryForObject("select count(*) from rating_attachment", Long.class)).isEqualTo(2);
        assertThat(jdbc.queryForObject("select count(*) from rating", Long.class)).isEqualTo(1);
    }

    @Test
    void cleanupDeletesOnlyExpiredAttachmentsAndKeepsRatings() throws Exception {
        long product = createProduct(OWNER, "Кабинет", "https://cabinet.example.org");
        String key = issueKey(OWNER, product, "public");
        allowScreenshots(product);
        widget(key, rating("cleanup-rater")).andExpect(status().isCreated());

        long ratingId = jdbc.queryForObject("select id from rating", Long.class);
        long expiredId = jdbc.queryForObject("select id from rating_attachment", Long.class);
        jdbc.update("update rating_attachment set created_at = ? where id = ?",
                Timestamp.from(clock.instant().minus(Duration.ofDays(2))), expiredId);
        jdbc.update("insert into rating_attachment (rating_id, content_type, data, created_at)"
                        + " values (?, 'image/jpeg', ?, ?)",
                ratingId, new byte[10], Timestamp.from(clock.instant()));

        cleanup.removeExpired();

        assertThat(jdbc.queryForObject("select count(*) from rating_attachment", Long.class)).isEqualTo(1);
        assertThat(jdbc.queryForObject("select count(*) from rating", Long.class)).isEqualTo(1);
    }

    private void allowScreenshots(long productId) throws Exception {
        perform(panel(put(API + "/products/{id}/widget-settings", productId), OWNER, Map.of(
                "question", "Как вам?",
                "askIntervalDays", 14,
                "commentThreshold", 3,
                "position", "bottom-right",
                "widgetEnabled", true,
                "allowScreenshots", true)))
                .andExpect(status().isOk());
    }

    private Map<String, Object> rating(String raterId) throws Exception {
        return Map.of(
                "score", 2,
                "raterId", raterId,
                "screenshots", List.of(Map.of(
                        "name", "screen.png", "contentType", "image/png", "data", pngBase64())));
    }

    private ResultActions widget(String key, Map<String, Object> body) throws Exception {
        return mvc.perform(post(API + "/widget/ratings")
                        .header("X-Api-Key", key)
                        .header("Origin", OKO_ORIGIN)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(body)))
                .andExpect(matchesContract());
    }

    private static String pngBase64() throws Exception {
        BufferedImage image = new BufferedImage(1, 1, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return Base64.getEncoder().encodeToString(output.toByteArray());
    }
}
