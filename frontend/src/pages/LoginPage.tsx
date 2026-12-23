import { Button, Text, Title } from '@mantine/core';
import { Brand, BrandMark } from '../components/Brand';
import { startLogin } from '../api/hooks';

export function LoginPage() {
  return (
    <main className="login-page">
      <section className="login-intro">
        <Brand className="brand-on-dark" />
        <div>
          <Text className="login-kicker">ОКО ТПУ</Text>
          <Title order={1} c="white" fz="clamp(2.4rem, 4vw, 4rem)" lh={1.02} lts="-0.04em" mt="sm" mb="lg" maw={720}>
            Оценка качества цифровых продуктов
          </Title>
          <Text className="login-lead">
            Отзывы пользователей, доступность сервисов и влияние релизов — в одной панели для владельцев продуктов.
          </Text>
        </div>
        <Text className="login-foot">Томский политехнический университет</Text>
        <div className="login-mark">
          <BrandMark size={320} />
        </div>
      </section>
      <section className="login-action">
        <div className="login-action-inner">
          <Text className="login-kicker">Вход</Text>
          <Title order={2} fz={28} lh={1.15} lts="-0.02em">Панель владельца продукта</Title>
          <Text c="dimmed" size="sm">Используется единая учётная запись ТПУ.</Text>
          <Button size="lg" fullWidth onClick={() => startLogin()}>Войти через ТПУ</Button>
        </div>
      </section>
    </main>
  );
}
