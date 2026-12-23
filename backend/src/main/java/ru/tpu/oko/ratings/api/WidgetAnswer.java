package ru.tpu.oko.ratings.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/** Ответ на дополнительный вопрос виджета. */
public record WidgetAnswer(
        @NotBlank(message = "обязательное поле") @Size(max = 32, message = "не длиннее 32 символов")
        String questionId,
        @NotNull(message = "обязательное поле") @Size(max = 500, message = "не длиннее 500 символов")
        String value) {
}
