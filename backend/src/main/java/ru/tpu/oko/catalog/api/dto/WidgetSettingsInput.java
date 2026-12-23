package ru.tpu.oko.catalog.api.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import ru.tpu.oko.catalog.repo.WidgetPosition;
import ru.tpu.oko.catalog.repo.WidgetSettings;

import java.util.List;

/** Схема {@code WidgetSettingsInput}: полная замена. Новые поля необязательны для совместимости. */
public record WidgetSettingsInput(
        @NotNull(message = "обязательное поле") @Size(max = 200, message = "не длиннее 200 символов")
        String question,
        @NotNull(message = "обязательное поле") @Min(value = 1, message = "от 1 до 90") @Max(value = 90, message = "от 1 до 90")
        Integer askIntervalDays,
        @NotNull(message = "обязательное поле") @Min(value = 1, message = "от 1 до 5") @Max(value = 5, message = "от 1 до 5")
        Integer commentThreshold,
        @NotNull(message = "обязательное поле")
        WidgetPosition position,
        @NotNull(message = "обязательное поле")
        Boolean widgetEnabled,
        @Pattern(regexp = "^#[0-9a-fA-F]{6}$", message = "цвет в формате #RRGGBB")
        String accentColor,
        Boolean allowScreenshots,
        @Size(max = 3, message = "не больше 3 вопросов") @Valid
        List<WidgetQuestion> followUpQuestions) {

    public WidgetSettingsInput {
        if (accentColor == null || accentColor.isBlank()) accentColor = WidgetSettings.DEFAULT_ACCENT_COLOR;
        if (allowScreenshots == null) allowScreenshots = false;
        if (followUpQuestions == null) followUpQuestions = List.of();
    }
}
