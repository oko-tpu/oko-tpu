package ru.tpu.oko.ratings.service;

/** Проверенный скриншот к оценке. */
public record NewAttachment(String contentType, byte[] data) {
}
