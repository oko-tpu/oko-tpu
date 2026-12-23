package ru.tpu.oko.ratings.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import ru.tpu.oko.common.config.OkoProperties;
import ru.tpu.oko.ratings.repo.RatingRepository;

import java.time.Clock;
import java.time.Instant;

/** Удаляет скриншоты старше срока хранения. Оценки и их текст остаются. */
@Component
public class AttachmentCleanupJob {

    private static final Logger log = LoggerFactory.getLogger(AttachmentCleanupJob.class);

    private final RatingRepository ratings;
    private final Clock clock;
    private final OkoProperties.Attachments attachments;

    public AttachmentCleanupJob(RatingRepository ratings, Clock clock, OkoProperties properties) {
        this.ratings = ratings;
        this.clock = clock;
        this.attachments = properties.attachments();
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Tomsk")
    @Transactional
    public void removeExpired() {
        Instant cutoff = Instant.now(clock).minus(attachments.retention());
        int removed = ratings.deleteAttachmentsOlderThan(cutoff);
        if (removed > 0) {
            log.info("Удалено просроченных скриншотов: {}", removed);
        }
    }
}
