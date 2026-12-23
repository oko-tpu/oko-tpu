import { Anchor, Button, Card, Group, SimpleGrid, Stack, TagsInput, Text, Textarea, TextInput, Title } from '@mantine/core';
import { Link, useNavigate } from 'react-router';
import { ApiError } from '../api/client';
import { useCreateProduct, useCurrentUser } from '../api/hooks';
import { notifyError } from '../components/notify';
import { useApiForm } from '../lib/useApiForm';

export function ProductCreatePage() {
  const me = useCurrentUser();
  const navigate = useNavigate();
  const create = useCreateProduct();
  const form = useApiForm({ name: '', description: '', url: '', ownerLogins: [] as string[] });

  const validate = () => {
    const e: Record<string, string> = {};
    if (form.values.name.trim().length < 2) e.name = 'Минимум 2 символа';
    try {
      const u = new URL(form.values.url);
      if (!/^https?:$/.test(u.protocol)) throw new Error();
    } catch {
      e.url = 'Адрес вида https://lk.tpu.ru';
    }
    form.setErrors(e);
    return !Object.keys(e).length;
  };

  const submit = async () => {
    if (!validate()) return;
    try {
      const product = await create.mutateAsync({
        name: form.values.name.trim(),
        description: form.values.description.trim() || null,
        url: form.values.url.trim(),
        ...(me.data?.isAdmin && form.values.ownerLogins.length ? { ownerLogins: form.values.ownerLogins } : {}),
      });
      navigate(`/products/${product.id}/integration`, { replace: true });
    } catch (err) {
      if (err instanceof ApiError && err.code === 'DUPLICATE_URL') {
        form.setErrors({ url: 'Продукт с таким URL уже зарегистрирован. Укажите другой URL.' });
      } else if (!form.applyServerError(err)) {
        notifyError(err);
      }
    }
  };

  return (
    <div>
      <div className="page-head">
        <div>
          <Anchor component={Link} to="/" size="sm">← Все продукты</Anchor>
          <Title order={1} fz="clamp(1.65rem, 2.2vw, 2.1rem)" lh={1.1} lts="-0.03em" fw={800} mt={6}>Новый продукт</Title>
          <Text c="dimmed" size="sm">После сохранения откроется вкладка «Интеграция»: там вы выпустите публичный ключ и получите код виджета.</Text>
        </div>
      </div>

      <div className="create-grid">
        <Card>
          <form onSubmit={(e) => { e.preventDefault(); submit(); }} noValidate>
            <Stack>
              <SimpleGrid cols={{ base: 1, md: 2 }} spacing="md" verticalSpacing="md">
                <TextInput label="Название" placeholder="Личный кабинет студента" required value={form.values.name}
                  onChange={(e) => form.set('name', e.currentTarget.value)} error={form.errors.name} maxLength={200} />
                <TextInput label="URL продукта" placeholder="https://lk.tpu.ru" required value={form.values.url}
                  onChange={(e) => form.set('url', e.currentTarget.value)} error={form.errors.url}
                  description="Должен быть уникальным среди зарегистрированных продуктов" />
                <div className="span-all">
                  <Textarea label="Описание" autosize minRows={2} value={form.values.description}
                    onChange={(e) => form.set('description', e.currentTarget.value)} error={form.errors.description} />
                </div>
                {me.data?.isAdmin && (
                  <div className="span-all">
                    <TagsInput label="Владельцы (логины ТПУ)" description="Только для админа: завести продукт за команду. Пусто — владельцем станете вы."
                      placeholder="ivanov_ii и Enter" value={form.values.ownerLogins}
                      onChange={(v) => form.set('ownerLogins', v)} error={form.errors.ownerLogins} />
                  </div>
                )}
              </SimpleGrid>
              <Group justify="flex-end">
                <Button variant="default" component={Link} to="/">Отмена</Button>
                <Button type="submit" loading={create.isPending}>Создать</Button>
              </Group>
            </Stack>
          </form>
        </Card>

        <aside className="panel panel-pad">
          <Title order={3} mb="md">После сохранения</Title>
          <ol className="steps">
            <li>Откроется вкладка «Интеграция».</li>
            <li>Выпустите публичный ключ — полный ключ покажется один раз.</li>
            <li>Вставьте код виджета на сайт продукта.</li>
          </ol>
          <Text size="xs" c="dimmed" mt="lg">Оценки начнут собираться сразу после установки виджета.</Text>
        </aside>
      </div>
    </div>
  );
}
