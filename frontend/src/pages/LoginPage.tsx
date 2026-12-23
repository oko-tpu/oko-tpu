import { Button, Stack, Text, Title } from '@mantine/core';
import { startLogin } from '../api/hooks';

export function LoginPage() {
  return (
    <main className="oko-login">
      <section className="oko-login-intro">
        <div className="oko-login-brand"><span className="oko-brand-mark" aria-hidden="true" /> ОКО <span>ТПУ</span></div>
        <div>
          <Text className="oko-login-kicker">ОКО ТПУ</Text>
          <Title order={1}>Оценка качества цифровых продуктов</Title>
          <Text className="oko-login-description">Отзывы пользователей, доступность сервисов и влияние релизов в одной панели для владельцев продуктов.</Text>
        </div>
        <Text className="oko-login-footer">Томский политехнический университет</Text>
      </section>
      <section className="oko-login-entry">
        <Stack gap="lg" maw={380} w="100%">
          <div>
            <Text className="oko-login-kicker">Вход</Text>
            <Title order={2}>Панель владельца продукта</Title>
            <Text c="dimmed" size="sm" mt="sm">Используется единая учётная запись ТПУ.</Text>
          </div>
          <Button size="md" onClick={() => startLogin()}>Войти через ТПУ</Button>
        </Stack>
      </section>
    </main>
  );
}
