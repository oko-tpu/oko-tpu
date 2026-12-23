package ru.tpu.oko.catalog.api.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

/** Дополнительный вопрос виджета. Для type=choice в options должно быть 2–5 вариантов. */
public record WidgetQuestion(
        @NotBlank(message = "обязательное поле")
        @Size(max = 32, message = "не длиннее 32 символов")
        @Pattern(regexp = "^[a-z0-9_-]{1,32}$", message = "только a-z, 0-9, _ и -")
        String id,
        @NotBlank(message = "обязательное поле")
        @Size(max = 200, message = "не длиннее 200 символов")
        String prompt,
        @NotBlank(message = "обязательное поле")
        @Pattern(regexp = "text|choice", message = "text или choice")
        String type,
        @Size(max = 5, message = "не больше 5 вариантов")
        List<@NotBlank(message = "вариант не может быть пустым") @Size(max = 80, message = "не длиннее 80 символов") String> options,
        boolean required) {
}
