import { useState } from 'react';
import type { CSSProperties } from 'react';
import {
  ActionIcon, Alert, Button, Card, ColorInput, Group, NumberInput, SegmentedControl, SimpleGrid, Stack, Switch,
  TagsInput, Text, Textarea, TextInput, Title,
} from '@mantine/core';
import { IconPlus, IconTrash } from '@tabler/icons-react';
import { useUpdateWidgetSettings, useWidgetSettings } from '../../api/hooks';
import type { WidgetQuestion, WidgetQuestionType, WidgetSettings, WidgetSettingsInput } from '../../api/types';
import { ErrorState, LoadingState } from '../../components/States';
import { notifyError, notifyOk } from '../../components/notify';

type Draft = {
  question: string;
  askIntervalDays: number;
  commentThreshold: number;
  position: WidgetSettingsInput['position'];
  widgetEnabled: boolean;
  accentColor: string;
  allowScreenshots: boolean;
  followUpQuestions: WidgetQuestion[];
};

const DEFAULT_ACCENT = '#177b2d';

function normalizeQuestion(q: WidgetQuestion): WidgetQuestion {
  return { ...q, options: q.options ?? [] };
}

function toDraft(s: WidgetSettings): Draft {
  return {
    question: s.question,
    askIntervalDays: s.askIntervalDays,
    commentThreshold: s.commentThreshold,
    position: s.position,
    widgetEnabled: s.widgetEnabled,
    accentColor: s.accentColor || DEFAULT_ACCENT,
    allowScreenshots: s.allowScreenshots ?? false,
    followUpQuestions: (s.followUpQuestions ?? []).map(normalizeQuestion),
  };
}

function accentInk(hex: string): string {
  const match = /^#([0-9a-fA-F]{6})$/.exec(hex);
  if (!match) {
    return '#fff';
  }
  const value = parseInt(match[1], 16);
  const channel = (v: number) => {
    const c = v / 255;
    return c <= 0.03928 ? c / 12.92 : ((c + 0.055) / 1.055) ** 2.4;
  };
  const luminance = 0.2126 * channel((value >> 16) & 0xff)
    + 0.7152 * channel((value >> 8) & 0xff)
    + 0.0722 * channel(value & 0xff);
  return luminance > 0.55 ? '#0d141b' : '#fff';
}

function validateDraft(v: Draft): string[] {
  const issues: string[] = [];
  if (!v.question.trim()) {
    issues.push('Заполните основной вопрос.');
  }
  if (!/^#[0-9a-fA-F]{6}$/.test(v.accentColor)) {
    issues.push('Укажите акцентный цвет в формате #RRGGBB.');
  }
  v.followUpQuestions.forEach((q, index) => {
    if (!q.prompt.trim()) {
      issues.push(`У вопроса ${index + 1} нет текста.`);
    }
    const options = q.options ?? [];
    if (q.type === 'choice' && (options.length < 2 || options.length > 5)) {
      issues.push(`У вопроса ${index + 1} должно быть от 2 до 5 вариантов.`);
    }
    if (options.some((option) => !option.trim() || option.length > 80)) {
      issues.push(`Варианты вопроса ${index + 1} должны быть непустыми и не длиннее 80 символов.`);
    }
  });
  return issues;
}

export function WidgetTab({ productId }: { productId: number }) {
  const settings = useWidgetSettings(productId);
  const save = useUpdateWidgetSettings(productId);
  const [draft, setDraft] = useState<Draft | null>(null);
  const [previewStep, setPreviewStep] = useState<'ask' | 'details'>('ask');

  if (settings.isPending) return <LoadingState />;
  if (settings.error) return <ErrorState error={settings.error} onRetry={() => settings.refetch()} />;

  const value: Draft = draft ?? toDraft(settings.data);
  const issues = draft ? validateDraft(value) : [];
  const set = <K extends keyof Draft>(key: K, next: Draft[K]) => setDraft({ ...value, [key]: next });
  const setQuestions = (questions: WidgetQuestion[]) => setDraft({ ...value, followUpQuestions: questions });

  const updateQuestion = (index: number, patch: Partial<WidgetQuestion>) => {
    setQuestions(value.followUpQuestions.map((question, i) => (i === index ? { ...question, ...patch } : question)));
  };

  const addQuestion = () => {
    if (value.followUpQuestions.length >= 3) {
      return;
    }
    let id: string;
    do {
      id = `q${Math.random().toString(36).slice(2, 8)}`;
    } while (value.followUpQuestions.some((q) => q.id === id));
    setQuestions([...value.followUpQuestions, { id, prompt: '', type: 'text', options: [], required: false }]);
    setPreviewStep('details');
  };

  const changeQuestionType = (index: number, type: WidgetQuestionType) => {
    const question = value.followUpQuestions[index];
    updateQuestion(index, {
      type,
      options: type === 'text' ? [] : (question.options ?? []),
    });
  };

  const submit = () => {
    if (!draft || issues.length) {
      return;
    }
    save.mutate({
      ...value,
      question: value.question.trim(),
      accentColor: value.accentColor.toLowerCase(),
      followUpQuestions: value.followUpQuestions.map((question) => ({
        ...question,
        prompt: question.prompt.trim(),
        options: question.type === 'choice' ? (question.options ?? []).map((option) => option.trim()) : [],
      })),
    }, {
      onSuccess: () => {
        setDraft(null);
        notifyOk('Настройки виджета сохранены');
      },
      onError: (error) => notifyError(error),
    });
  };

  return (
    <div>
      <div className="page-head">
        <div>
          <Title order={1} fz="clamp(1.65rem, 2.2vw, 2.1rem)" lh={1.1} lts="-0.03em" fw={800}>Кастомизация виджета</Title>
          <Text c="dimmed" size="sm">
            Виджет остаётся в iframe; меняются только его содержимое и оформление. Изменения применятся при следующей загрузке страницы.
          </Text>
        </div>
        <Group>
          <Button variant="default" disabled={!draft} onClick={() => setDraft(null)}>Отменить</Button>
          <Button disabled={!draft || save.isPending || issues.length > 0} loading={save.isPending} onClick={submit}>
            Сохранить
          </Button>
        </Group>
      </div>

      {issues.length > 0 && (
        <Alert color="yellow" title="Проверьте настройки" mb="md">
          {issues.join(' ')}
        </Alert>
      )}

      <div className="widget-grid">
        <div className="widget-settings">
          <Card>
            <Title order={3} mb="md">Основное</Title>
            <Stack>
              <Switch
                label="Показывать виджет"
                description="Отключите, чтобы скрыть его на всех сайтах продукта."
                checked={value.widgetEnabled}
                onChange={(e) => set('widgetEnabled', e.currentTarget.checked)}
              />
              <ColorInput
                label="Акцентный цвет"
                description="Кнопка, фокус и ссылки внутри виджета."
                format="hex"
                value={value.accentColor}
                onChange={(color) => set('accentColor', color)}
                swatches={['#177b2d', '#28be46', '#1b6fd1', '#7c3aed', '#be123c', '#b45309', '#0f172a']}
              />
              <div>
                <Text size="sm" fw={500} mb={4}>Положение на странице</Text>
                <SegmentedControl
                  fullWidth
                  data={[{ value: 'bottom-right', label: 'Справа' }, { value: 'bottom-left', label: 'Слева' }]}
                  value={value.position}
                  onChange={(position) => set('position', position as Draft['position'])}
                />
              </div>
              <Textarea
                label="Основной вопрос"
                description="Показывается над звёздами. Например: «Как вам личный кабинет?»"
                autosize
                minRows={2}
                maxLength={200}
                value={value.question}
                onChange={(e) => set('question', e.currentTarget.value)}
              />
              <SimpleGrid cols={{ base: 1, md: 2 }} spacing="md">
                <NumberInput
                  label="Спрашивать не чаще, дней"
                  min={1}
                  max={90}
                  value={value.askIntervalDays}
                  onChange={(n) => set('askIntervalDays', Number(n) || 1)}
                />
                <NumberInput
                  label="Показывать комментарий при оценке ≤"
                  min={1}
                  max={5}
                  value={value.commentThreshold}
                  onChange={(n) => set('commentThreshold', Number(n) || 1)}
                />
              </SimpleGrid>
            </Stack>
          </Card>

          <Card>
            <Group justify="space-between" align="flex-start" mb="md">
              <div>
                <Title order={3}>Дополнительные вопросы</Title>
                <Text size="sm" c="dimmed">Показываются после выбора оценки. До трёх вопросов.</Text>
              </div>
              <Button
                variant="light"
                leftSection={<IconPlus size={16} />}
                disabled={value.followUpQuestions.length >= 3}
                onClick={addQuestion}
              >
                Добавить вопрос
              </Button>
            </Group>

            {value.followUpQuestions.length === 0 ? (
              <Text size="sm" c="dimmed">Пока нет дополнительных вопросов.</Text>
            ) : (
              <Stack gap="sm">
                {value.followUpQuestions.map((question, index) => (
                  <div className="question-card" key={question.id}>
                    <Group justify="space-between" mb="xs">
                      <Text fw={600} size="sm">Вопрос {index + 1}</Text>
                      <ActionIcon
                        variant="subtle"
                        color="red"
                        aria-label={`Удалить вопрос ${index + 1}`}
                        onClick={() => setQuestions(value.followUpQuestions.filter((_, i) => i !== index))}
                      >
                        <IconTrash size={16} />
                      </ActionIcon>
                    </Group>
                    <Stack gap="sm">
                      <TextInput
                        label="Текст вопроса"
                        maxLength={200}
                        value={question.prompt}
                        onChange={(e) => updateQuestion(index, { prompt: e.currentTarget.value })}
                      />
                      <Group grow align="flex-end">
                        <div>
                          <Text size="sm" fw={500} mb={4}>Тип ответа</Text>
                          <SegmentedControl
                            fullWidth
                            data={[{ value: 'text', label: 'Текст' }, { value: 'choice', label: 'Выбор' }]}
                            value={question.type}
                            onChange={(type) => changeQuestionType(index, type as WidgetQuestionType)}
                          />
                        </div>
                        <Switch
                          label="Обязательный"
                          checked={question.required}
                          onChange={(e) => updateQuestion(index, { required: e.currentTarget.checked })}
                          mb={4}
                        />
                      </Group>
                      {question.type === 'choice' && (
                        <TagsInput
                          label="Варианты ответа"
                          description="Введите вариант и нажмите Enter. От 2 до 5 вариантов."
                          maxTags={5}
                          value={question.options ?? []}
                          onChange={(options) => updateQuestion(index, { options })}
                        />
                      )}
                    </Stack>
                  </div>
                ))}
              </Stack>
            )}
          </Card>

          <Card>
            <Title order={3} mb="xs">Скриншоты</Title>
            <Switch
              label="Разрешить прикреплять скриншоты"
              description="До двух изображений к одному отзыву. Они видны владельцам продукта."
              checked={value.allowScreenshots}
              onChange={(e) => {
                set('allowScreenshots', e.currentTarget.checked);
                if (e.currentTarget.checked) {
                  setPreviewStep('details');
                }
              }}
            />
            <Text size="xs" c="dimmed" mt="sm">
              Браузер пользователя сжимает изображение перед отправкой. Ограничение — 600 КБ на скриншот.
            </Text>
          </Card>
        </div>

        <aside className="widget-preview">
          <Card padding="md">
            <Group justify="space-between" mb="sm">
              <Title order={3}>Предпросмотр</Title>
              <SegmentedControl
                size="xs"
                value={previewStep}
                onChange={(step) => setPreviewStep(step as 'ask' | 'details')}
                data={[{ value: 'ask', label: 'Оценка' }, { value: 'details', label: 'После выбора' }]}
              />
            </Group>
            <PreviewWidget value={value} step={previewStep} />
          </Card>
        </aside>
      </div>
    </div>
  );
}

function PreviewWidget({ value, step }: { value: Draft; step: 'ask' | 'details' }) {
  const style = {
    '--preview-accent': value.accentColor,
    '--preview-ink': accentInk(value.accentColor),
  } as CSSProperties;

  return (
    <div className="preview-stage" aria-label="Предпросмотр виджета">
      <div className={`preview-card ${value.position === 'bottom-left' ? 'left' : 'right'}`} style={style}>
        <span className="preview-close" aria-hidden="true">×</span>
        <p className="preview-question">{value.question.trim() || 'Основной вопрос'}</p>
        {step === 'ask' ? (
          <>
            <div className="preview-stars" aria-hidden="true">★★★★★</div>
            <span className="preview-later">Не сейчас</span>
          </>
        ) : (
          <>
            <div className="preview-small">Ваша оценка: 2 из 5</div>
            {value.commentThreshold >= 2 && (
              <div className="preview-comment">Что не понравилось? Что можно улучшить?</div>
            )}
            {value.followUpQuestions.map((question) => (
              <div className="preview-field" key={question.id}>
                <div className="preview-field-label">
                  {question.prompt.trim() || 'Дополнительный вопрос'}
                  {question.required ? ' *' : ''}
                </div>
                {question.type === 'choice' ? (
                  <div className="preview-options">
                    {(question.options ?? []).map((option) => (
                      <span className="preview-option" key={option}>{option}</span>
                    ))}
                  </div>
                ) : (
                  <div className="preview-input">Ответ пользователя</div>
                )}
              </div>
            ))}
            {value.allowScreenshots && (
              <div className="preview-attach">＋ Прикрепить скриншот (до 2)</div>
            )}
            <div className="preview-actions">
              {!value.followUpQuestions.some((question) => question.required) && (
                <span className="preview-btn">Пропустить</span>
              )}
              <span className="preview-btn preview-btn-primary">Отправить</span>
            </div>
          </>
        )}
      </div>
    </div>
  );
}
