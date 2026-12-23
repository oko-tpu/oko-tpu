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

    public Optional<Snapshot> find(long productId, long version) {
        List<Snapshot> rows = jdbc.sql("""
                        select allow_screenshots, follow_up_questions
                        from widget_settings_history
                        where product_id = :productId and version = :version
                        """)
                .param("productId", productId)
                .param("version", version)
                .query((rs, rowNum) -> new Snapshot(rs.getBoolean("allow_screenshots"),
                        rs.getString("follow_up_questions")))
                .list();
        return rows.stream().findFirst();
    }

    public record Snapshot(boolean allowScreenshots, String followUpQuestions) {
    }
}
