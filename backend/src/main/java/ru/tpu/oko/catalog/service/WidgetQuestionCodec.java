package ru.tpu.oko.catalog.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;
import ru.tpu.oko.catalog.api.dto.WidgetQuestion;
import ru.tpu.oko.common.error.ApiException;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Хранит дополнительные вопросы в JSON-колонке и проверяет их перед сохранением. */
@Component
public class WidgetQuestionCodec {

    private static final TypeReference<List<WidgetQuestion>> QUESTION_LIST = new TypeReference<>() {
    };
    private static final Pattern ID = Pattern.compile("^[a-z0-9_-]{1,32}$");

    private final ObjectMapper json;

    public WidgetQuestionCodec(ObjectMapper json) {
        this.json = json;
    }

    public List<WidgetQuestion> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            return json.readValue(raw, QUESTION_LIST);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Некорректный JSON дополнительных вопросов", e);
        }
    }

    public String encode(List<WidgetQuestion> questions) {
        try {
            return json.writeValueAsString(questions == null ? List.of() : questions);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Не удалось сериализовать дополнительные вопросы", e);
        }
    }

    public List<WidgetQuestion> normalize(List<WidgetQuestion> input) {
        if (input == null || input.isEmpty()) {
            return List.of();
        }
        Set<String> ids = new HashSet<>();
        List<WidgetQuestion> result = new ArrayList<>();
        for (int i = 0; i < input.size(); i++) {
            WidgetQuestion q = input.get(i);
            String field = "followUpQuestions[" + i + "]";
            if (q == null) {
                throw ApiException.validation(field, "вопрос не может быть пустым");
            }
            if (q.id() == null || !ID.matcher(q.id()).matches()) {
                throw ApiException.validation(field + ".id", "только a-z, 0-9, _ и -, до 32 символов");
            }
            if (!ids.add(q.id())) {
                throw ApiException.validation(field + ".id", "идентификатор уже используется");
            }
            String prompt = q.prompt() == null ? "" : q.prompt().trim();
            if (prompt.isEmpty() || prompt.length() > 200) {
                throw ApiException.validation(field + ".prompt", "от 1 до 200 символов");
            }
            if (!"text".equals(q.type()) && !"choice".equals(q.type())) {
                throw ApiException.validation(field + ".type", "text или choice");
            }
            List<String> options = new ArrayList<>();
            if (q.options() != null) {
                if (q.options().size() > 5) {
                    throw ApiException.validation(field + ".options", "не больше 5 вариантов");
                }
                for (String option : q.options()) {
                    if (option == null || option.isBlank()) {
                        throw ApiException.validation(field + ".options", "вариант не может быть пустым");
                    }
                    options.add(option.trim());
                }
            }
            if ("text".equals(q.type())) {
                if (!options.isEmpty()) {
                    throw ApiException.validation(field + ".options", "у текстового вопроса не должно быть вариантов");
                }
                result.add(new WidgetQuestion(q.id(), prompt, q.type(), List.of(), q.required()));
            } else {
                if (options.size() < 2 || options.size() > 5) {
                    throw ApiException.validation(field + ".options", "нужно от 2 до 5 вариантов");
                }
                Set<String> unique = new HashSet<>();
                for (String option : options) {
                    if (!unique.add(option.toLowerCase(Locale.ROOT))) {
                        throw ApiException.validation(field + ".options", "варианты не должны повторяться");
                    }
                }
                result.add(new WidgetQuestion(q.id(), prompt, q.type(), List.copyOf(options), q.required()));
            }
        }
        return List.copyOf(result);
    }
}
