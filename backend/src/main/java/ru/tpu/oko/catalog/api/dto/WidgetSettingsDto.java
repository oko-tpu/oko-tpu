package ru.tpu.oko.catalog.api.dto;

import ru.tpu.oko.catalog.repo.WidgetPosition;
import ru.tpu.oko.catalog.repo.WidgetSettings;

import java.time.Instant;
import java.util.List;

/** Схема {@code WidgetSettings}. */
public record WidgetSettingsDto(String question, int askIntervalDays, int commentThreshold, WidgetPosition position,
                                boolean widgetEnabled, String accentColor, boolean allowScreenshots,
                                List<WidgetQuestion> followUpQuestions, Instant updatedAt, long settingsVersion) {

    public static WidgetSettingsDto of(WidgetSettings s, List<WidgetQuestion> followUpQuestions) {
        return new WidgetSettingsDto(s.getQuestion(), s.getAskIntervalDays(), s.getCommentThreshold(), s.getPosition(),
                s.isWidgetEnabled(), s.getAccentColor(), s.isAllowScreenshots(), followUpQuestions, s.getUpdatedAt(),
                s.getVersion());
    }
}
