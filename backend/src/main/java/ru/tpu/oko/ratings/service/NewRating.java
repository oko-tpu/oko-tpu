package ru.tpu.oko.ratings.service;

import java.time.Instant;
import java.util.List;

/** Проверенная оценка, готовая к записи. */
public record NewRating(long productId, Long serviceId, int score, String comment, byte[] raterHash, String raterRole,
                        String pagePath, String version, String source, List<RatingAnswer> answers,
                        List<NewAttachment> attachments, Instant createdAt) {
}
