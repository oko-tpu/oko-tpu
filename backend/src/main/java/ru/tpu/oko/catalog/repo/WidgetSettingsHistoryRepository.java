package ru.tpu.oko.catalog.repo;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

/** Снимки версий настроек, которые нужны для проверки уже открытых форм. */
@Repository
public class WidgetSettingsHistoryRepository {

    private final JdbcClient jdbc;

    public WidgetSettingsHistoryRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public void save(long productId, long version, boolean allowScreenshots, String followUpQuestions,
                     Instant createdAt) {
        jdbc.sql("""
                        insert into widget_settings_history
                            (product_id, version, allow_screenshots, follow_up_questions, created_at)
                        values (:productId, :version, :allowScreenshots, :followUpQuestions, :createdAt)
                        """)
                .param("productId", productId)
                .param("version", version)
                .param("allowScreenshots", allowScreenshots)
                .param("followUpQuestions", followUpQuestions)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }

    /** Старая версия действительна только некоторое время после появления следующей. */
    public Optional<Snapshot> findRecentlySuperseded(long productId, long version, Instant cutoff) {
        List<Snapshot> rows = jdbc.sql("""
                        select previous.allow_screenshots, previous.follow_up_questions
                        from widget_settings_history previous
                        join widget_settings_history successor
                          on successor.product_id = previous.product_id
                         and successor.version = previous.version + 1
                        where previous.product_id = :productId and previous.version = :version
                          and successor.created_at > :cutoff
                        """)
                .param("productId", productId)
                .param("version", version)
                .param("cutoff", Timestamp.from(cutoff))
                .query((rs, rowNum) -> new Snapshot(rs.getBoolean("allow_screenshots"),
                        rs.getString("follow_up_questions")))
                .list();
        return rows.stream().findFirst();
    }

    public record Snapshot(boolean allowScreenshots, String followUpQuestions) {
    }
}
