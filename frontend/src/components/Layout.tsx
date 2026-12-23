import type { ReactNode } from 'react';
import { AppShell, Badge, Button, Container, Group, Menu, Text, UnstyledButton } from '@mantine/core';
import { IconChevronDown, IconLogout } from '@tabler/icons-react';
import { Link } from 'react-router';
import type { CurrentUser } from '../api/types';
import { useLogout } from '../api/hooks';
import { notifyError } from './notify';

export function Layout({ user, children }: { user: CurrentUser; children: ReactNode }) {
  const logout = useLogout();

  return (
    <AppShell header={{ height: 64 }} padding="md" className="oko-shell">
      <AppShell.Header>
        <Container size="xl" h="100%" className="oko-shell-header">
          <Group h="100%" justify="space-between" wrap="nowrap">
            <Group gap="lg" wrap="nowrap">
              <UnstyledButton component={Link} to="/" aria-label="ОКО ТПУ, на главную" className="oko-brand">
                <span className="oko-brand-mark" aria-hidden="true" />
                <Text fw={800} size="lg">ОКО <Text span fw={600} className="oko-brand-university">ТПУ</Text></Text>
              </UnstyledButton>
              <Button component={Link} to="/" variant="subtle" size="compact-sm" visibleFrom="xs" className="oko-header-link">Продукты</Button>
            </Group>
            <Menu position="bottom-end" withinPortal>
              <Menu.Target>
                <UnstyledButton className="oko-user-menu" aria-label={`Меню пользователя ${user.fullName}`}>
                  <Group gap={6} wrap="nowrap">
                    <Text size="sm" truncate maw={220}>{user.fullName}</Text>
                    {user.isAdmin && <Badge size="xs" variant="light">админ ЦЭУ</Badge>}
                    <IconChevronDown size={14} />
                  </Group>
                </UnstyledButton>
              </Menu.Target>
              <Menu.Dropdown>
                <Menu.Label>{user.login}</Menu.Label>
                <Menu.Item
                  leftSection={<IconLogout size={14} />}
                  disabled={logout.isPending}
                  onClick={() => logout.mutate(undefined, { onError: (err) => notifyError(err, 'Не удалось выйти') })}
                >Выйти</Menu.Item>
              </Menu.Dropdown>
            </Menu>
          </Group>
        </Container>
      </AppShell.Header>
      <AppShell.Main>
        <Container size="xl" px={0} className="oko-page">{children}</Container>
      </AppShell.Main>
    </AppShell>
  );
}
