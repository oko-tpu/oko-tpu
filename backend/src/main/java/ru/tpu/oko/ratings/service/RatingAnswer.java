package ru.tpu.oko.ratings.service;

/** Ответ с текстом вопроса на момент отправки: настройки могут измениться позже. */
public record RatingAnswer(String questionId, String question, String answer) {
}
