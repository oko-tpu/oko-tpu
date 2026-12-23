package ru.tpu.oko.ratings.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.tpu.oko.common.config.OkoProperties;
import ru.tpu.oko.common.error.ApiException;
import ru.tpu.oko.common.error.ErrorCode;
import ru.tpu.oko.common.time.TomskTime;
import ru.tpu.oko.ratings.repo.RatingRepository;

import java.time.Duration;
import java.util.List;

/**
 * Запись оценки и агрегата в одной транзакции. Внутри — только наша БД: никаких SSO, мониторинга и сетевых вызовов.
 */
@Component
public class RatingWriter {

    private final RatingRepository ratings;
    private final Duration dedupWindow;
    private final long maxAttachmentBytes;

    public RatingWriter(RatingRepository ratings, OkoProperties properties) {
        this.ratings = ratings;
        this.dedupWindow = properties.dedupWindow();
        this.maxAttachmentBytes = properties.attachments().maxBytes();
    }

    @Transactional
    public long write(NewRating rating) {
        // Без блокировки два параллельных запроса одного человека оба прошли бы проверку дубликата:
        // индекс rating_dedup_idx не уникальный.
        ratings.lockRater(rating.productId(), rating.raterHash());
        if (ratings.existsSince(rating.productId(), rating.raterHash(), rating.createdAt().minus(dedupWindow))) {
            throw ApiException.conflict(ErrorCode.DUPLICATE_RATING,
                    "Оценка этого продукта от вас уже есть за последние " + dedupWindow.toDays() + " дней");
        }
        List<NewAttachment> attachments = rating.attachments() == null ? List.of() : rating.attachments();
        if (!attachments.isEmpty() && maxAttachmentBytes > 0) {
            long newBytes = attachments.stream().mapToLong(attachment -> attachment.data().length).sum();
            ratings.lockAttachmentStorage();
            long used = ratings.totalAttachmentBytes();
            if (used + newBytes > maxAttachmentBytes) {
                throw ApiException.validation("screenshots", "хранилище вложений заполнено");
            }
        }
        long id = ratings.insert(rating);
        for (NewAttachment attachment : attachments) {
            ratings.insertAttachment(id, attachment);
        }
        var day = TomskTime.day(rating.createdAt());
        ratings.addToDaily(rating.productId(), RatingRepository.WHOLE_PRODUCT, day, rating.score());
        if (rating.serviceId() != null) {
            ratings.addToDaily(rating.productId(), rating.serviceId(), day, rating.score());
        }
        return id;
    }
}
