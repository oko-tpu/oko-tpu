package ru.tpu.oko.catalog.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.tpu.oko.catalog.api.dto.WidgetQuestion;
import ru.tpu.oko.catalog.api.dto.WidgetSettingsDto;
import ru.tpu.oko.catalog.api.dto.WidgetSettingsInput;
import ru.tpu.oko.catalog.repo.WidgetSettings;
import ru.tpu.oko.catalog.repo.WidgetSettingsHistoryRepository;
import ru.tpu.oko.catalog.repo.WidgetSettingsRepository;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

@Service
public class WidgetSettingsService {

    private final WidgetSettingsRepository settings;
    private final WidgetSettingsHistoryRepository history;
    private final ProductAccess access;
    private final WidgetQuestionCodec questions;
    private final Clock clock;

    public WidgetSettingsService(WidgetSettingsRepository settings, WidgetSettingsHistoryRepository history,
                                 ProductAccess access, WidgetQuestionCodec questions, Clock clock) {
        this.settings = settings;
        this.history = history;
        this.access = access;
        this.questions = questions;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public WidgetSettingsDto get(long productId) {
        access.requireVisible(productId);
        WidgetSettings s = settings.findById(productId)
                .orElseGet(() -> WidgetSettings.defaults(productId, Instant.now(clock)));
        return WidgetSettingsDto.of(s, questions.parse(s.getFollowUpQuestions()));
    }

    /** Полная замена. Старая версия остаётся в истории для уже открытых форм. */
    @Transactional
    public WidgetSettingsDto update(long productId, WidgetSettingsInput input) {
        access.requireVisible(productId);
        List<WidgetQuestion> normalizedQuestions = questions.normalize(input.followUpQuestions());
        WidgetSettings s = loadForUpdate(productId);
        s.update(input.question().trim(), input.askIntervalDays(), input.commentThreshold(), input.position(),
                input.widgetEnabled(), input.accentColor().toLowerCase(Locale.ROOT), input.allowScreenshots(),
                questions.encode(normalizedQuestions), Instant.now(clock));
        WidgetSettings saved = settings.saveAndFlush(s);
        history.save(productId, saved.getVersion(), saved.isAllowScreenshots(), saved.getFollowUpQuestions(),
                saved.getUpdatedAt());
        return WidgetSettingsDto.of(saved, normalizedQuestions);
    }

    private WidgetSettings loadForUpdate(long productId) {
        return settings.findForUpdate(productId).orElseGet(() -> {
            WidgetSettings defaults = WidgetSettings.defaults(productId, Instant.now(clock));
            WidgetSettings saved = settings.saveAndFlush(defaults);
            history.save(productId, saved.getVersion(), saved.isAllowScreenshots(), saved.getFollowUpQuestions(),
                    saved.getUpdatedAt());
            return saved;
        });
    }
}
