package ru.tpu.oko.ratings.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Скриншот в base64; декодированный размер проверяется в сервисе. */
public record WidgetScreenshot(
        @Size(max = 120, message = "не длиннее 120 символов")
        String name,
        @NotBlank(message = "обязательное поле")
        @Pattern(regexp = "image/jpeg|image/png", message = "image/jpeg или image/png")
        String contentType,
        @NotBlank(message = "обязательное поле")
        @Size(max = 900000, message = "слишком большое изображение")
        String data) {
}
