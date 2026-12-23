package ru.tpu.oko.ratings.service;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.stereotype.Service;
import ru.tpu.oko.catalog.api.dto.WidgetQuestion;
import ru.tpu.oko.catalog.repo.KeyType;
import ru.tpu.oko.catalog.repo.ProductStatus;
import ru.tpu.oko.catalog.repo.ResolvedKey;
import ru.tpu.oko.catalog.repo.WidgetSettings;
import ru.tpu.oko.catalog.repo.WidgetSettingsHistoryRepository;
import ru.tpu.oko.catalog.service.OriginFormat;
import ru.tpu.oko.catalog.service.PublicKeyService;
import ru.tpu.oko.catalog.service.WidgetQuestionCodec;
import ru.tpu.oko.common.config.OkoProperties;
import ru.tpu.oko.common.error.ApiException;
import ru.tpu.oko.common.error.ErrorResponse.FieldErrorDto;
import ru.tpu.oko.common.ratelimit.RateLimiter;
import ru.tpu.oko.ratings.api.RaterRole;
import ru.tpu.oko.ratings.api.WidgetAnswer;
import ru.tpu.oko.ratings.api.WidgetRatingRequest;
import ru.tpu.oko.ratings.api.WidgetScreenshot;
import ru.tpu.oko.ratings.api.ServerRatingRequest;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Приём оценок. Порядок проверок — как в спецификации: ключ → продукт активен → Origin (только виджет) →
 * лимиты → формат и длина → serviceId принадлежит продукту → ответы и вложения → дубликат за 14 дней.
 */
@Service
public class RatingIntakeService {

    private static final int MAX_SCREENSHOT_BYTES = 600 * 1024;
    private static final Duration SETTINGS_GRACE_PERIOD = Duration.ofMinutes(30);

    private final PublicKeyService keys;
    private final RateLimiter rateLimiter;
    private final Validator validator;
    private final RaterHasher raterHasher;
    private final RatingWriter writer;
    private final WidgetQuestionCodec questionCodec;
    private final ScreenshotProcessor screenshotProcessor;
    private final WidgetSettingsHistoryRepository settingsHistory;
    private final Clock clock;
    private final OkoProperties.RateLimits limits;
    private final String ownOrigin;

    public RatingIntakeService(PublicKeyService keys, RateLimiter rateLimiter, Validator validator,
                               RaterHasher raterHasher, RatingWriter writer, WidgetQuestionCodec questionCodec,
                               ScreenshotProcessor screenshotProcessor, WidgetSettingsHistoryRepository settingsHistory,
                               Clock clock, OkoProperties properties) {
        this.keys = keys;
        this.rateLimiter = rateLimiter;
        this.validator = validator;
        this.raterHasher = raterHasher;
        this.writer = writer;
        this.questionCodec = questionCodec;
        this.screenshotProcessor = screenshotProcessor;
        this.settingsHistory = settingsHistory;
        this.clock = clock;
        this.limits = properties.rateLimit();
        this.ownOrigin = OriginFormat.normalize(properties.publicOrigin()).orElse(properties.publicOrigin());
    }

    public long submitFromWidget(String apiKey, String origin, String clientIp, WidgetRatingRequest request) {
        ResolvedKey key = requireKey(apiKey, KeyType.PUBLIC);
        requireOrigin(origin);
        rateLimiter.check("widget-rating:key:" + key.keyId(), limits.widgetRatingPerKey());
        rateLimiter.check("rating:ip:" + clientIp, limits.ratingPerIp());
        validate(request);
        requireService(request.serviceId(), key.productId());
        RatingSettings settings = resolveSettings(key.productId(), request.settingsVersion());
        List<RatingAnswer> answers = requireAnswers(request.answers(), settings.questions());
        List<NewAttachment> attachments = validateScreenshots(request.screenshots(), settings.allowScreenshots());
        return writer.write(new NewRating(key.productId(), request.serviceId(), request.score(),
                blankToNull(request.comment()), raterHasher.hash(request.raterId()), RaterRole.UNKNOWN.code(),
                blankToNull(request.pagePath()), blankToNull(request.version()), "widget", answers, attachments,
                Instant.now(clock)));
    }

    /** Секретный ключ. Лимиты мягче: с одного IP-адреса сервера продукта идут оценки многих людей. */
    public long submitFromServer(String apiKey, String clientIp, ServerRatingRequest request) {
        ResolvedKey key = requireKey(apiKey, KeyType.SECRET);
        rateLimiter.check("server-rating:key:" + key.keyId(), limits.serverRatingPerKey());
        validate(request);
        requireService(request.serviceId(), key.productId());
        RaterRole role = request.raterRole() == null ? RaterRole.UNKNOWN : request.raterRole();
        return writer.write(new NewRating(key.productId(), request.serviceId(), request.score(),
                blankToNull(request.comment()), raterHasher.hash(request.raterId()), role.code(),
                blankToNull(request.pagePath()), blankToNull(request.version()), "api", List.of(), List.of(),
                Instant.now(clock)));
    }

    /**
     * Уже открытые формы могут использовать старый снимок в течение 30 минут после его замены.
     * Текущая версия не ограничена по времени.
     */
    private RatingSettings resolveSettings(long productId, Long requestedVersion) {
        WidgetSettings current = keys.widgetSettings(productId).orElse(null);
        if (current == null) {
            if (requestedVersion != null) {
                throw ApiException.validation("settingsVersion", "Версия настроек виджета больше не действует");
            }
            return new RatingSettings(List.of(), false);
        }
        if (requestedVersion == null || requestedVersion.longValue() == current.getVersion()) {
            return new RatingSettings(questionCodec.parse(current.getFollowUpQuestions()),
                    current.isAllowScreenshots());
        }
        return settingsHistory.findRecentlySuperseded(productId, requestedVersion,
                        clock.instant().minus(SETTINGS_GRACE_PERIOD))
                .map(snapshot -> new RatingSettings(questionCodec.parse(snapshot.followUpQuestions()),
                        snapshot.allowScreenshots()))
                .orElseThrow(() -> ApiException.validation("settingsVersion", "Версия настроек виджета больше не действует"));
    }

    private ResolvedKey requireKey(String apiKey, KeyType expected) {
        ResolvedKey key = keys.resolve(apiKey)
                .filter(k -> k.type() == expected)
                .orElseThrow(ApiException::invalidKey);
        if (key.productStatus() != ProductStatus.ACTIVE) {
            throw ApiException.productInactive();
        }
        return key;
    }

    /**
     * Оценку шлёт только наш iframe, поэтому Origin — всегда origin ОКО. Сайты продукта проверяет браузер раньше,
     * по frame-ancestors на /widget/frame. Origin — не аутентификация, а лишь ещё один фильтр.
     */
    private void requireOrigin(String origin) {
        Optional<String> normalized = OriginFormat.normalize(origin);
        if (normalized.isEmpty() || !normalized.get().equals(ownOrigin)) {
            throw ApiException.originNotAllowed();
        }
    }

    private void requireService(Long serviceId, long productId) {
        if (serviceId != null && !keys.isActiveServiceOf(serviceId, productId)) {
            throw ApiException.validation("serviceId", "сервис не найден в этом продукте");
        }
    }

    private List<RatingAnswer> requireAnswers(List<WidgetAnswer> submitted, List<WidgetQuestion> questions) {
        Map<String, WidgetQuestion> byId = new HashMap<>();
        for (WidgetQuestion question : questions) {
            byId.put(question.id(), question);
        }
        Map<String, String> given = new HashMap<>();
        if (submitted != null) {
            for (int i = 0; i < submitted.size(); i++) {
                WidgetAnswer answer = submitted.get(i);
                if (answer == null) {
                    throw ApiException.validation("answers[" + i + "]", "ответ не может быть пустым");
                }
                WidgetQuestion question = byId.get(answer.questionId());
                if (question == null) {
                    throw ApiException.validation("answers[" + i + "].questionId", "такого вопроса нет");
                }
                if (given.containsKey(answer.questionId())) {
                    throw ApiException.validation("answers[" + i + "].questionId", "ответ уже передан");
                }
                String value = answer.value() == null ? "" : answer.value().trim();
                if (value.isEmpty()) {
                    continue;
                }
                if ("choice".equals(question.type()) && !question.options().contains(value)) {
                    throw ApiException.validation("answers[" + i + "].value", "выберите один из вариантов");
                }
                given.put(question.id(), value);
            }
        }
        for (WidgetQuestion question : questions) {
            if (question.required() && !given.containsKey(question.id())) {
                throw ApiException.validation("answers", "ответьте на обязательный вопрос: " + question.prompt());
            }
        }
        List<RatingAnswer> result = new ArrayList<>();
        for (WidgetQuestion question : questions) {
            String value = given.get(question.id());
            if (value != null) {
                result.add(new RatingAnswer(question.id(), question.prompt(), value));
            }
        }
        return result;
    }

    private List<NewAttachment> validateScreenshots(List<WidgetScreenshot> screenshots, boolean allowed) {
        if (screenshots == null || screenshots.isEmpty()) {
            return List.of();
        }
        if (!allowed) {
            throw ApiException.validation("screenshots", "скриншоты отключены в настройках виджета");
        }
        List<NewAttachment> result = new ArrayList<>();
        for (int i = 0; i < screenshots.size(); i++) {
            WidgetScreenshot screenshot = screenshots.get(i);
            if (screenshot == null) {
                throw ApiException.validation("screenshots[" + i + "]", "скриншот не может быть пустым");
            }
            byte[] data;
            try {
                data = Base64.getDecoder().decode(screenshot.data());
            } catch (IllegalArgumentException e) {
                throw ApiException.validation("screenshots[" + i + "].data", "некорректный base64");
            }
            if (data.length == 0 || data.length > MAX_SCREENSHOT_BYTES) {
                throw ApiException.validation("screenshots[" + i + "].data", "размер должен быть до 600 КБ");
            }
            result.add(screenshotProcessor.process(screenshot.contentType(), data,
                    "screenshots[" + i + "].data"));
        }
        return result;
    }

    private <T> void validate(T request) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        if (!violations.isEmpty()) {
            List<FieldErrorDto> details = violations.stream()
                    .map(v -> new FieldErrorDto(v.getPropertyPath().toString(), v.getMessage()))
                    .sorted(Comparator.comparing(FieldErrorDto::field))
                    .toList();
            throw ApiException.validation(details);
        }
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private record RatingSettings(List<WidgetQuestion> questions, boolean allowScreenshots) {
    }
}
