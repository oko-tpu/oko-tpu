import type { ReactNode } from 'react';
import { AppShell, Badge, Group, Menu, Text, UnstyledButton } from '@mantine/core';
import { IconChevronDown, IconLogout } from '@tabler/icons-react';
import type { CurrentUser } from '../api/types';
import { useLogout } from '../api/hooks';
import { notifyError } from './notify';
import { Brand } from './Brand';

export function Layout({ user, children }: { user: CurrentUser; children: ReactNode }) {
  const logout = useLogout();

  return (
    <AppShell header={{ height: 64 }} padding={0}>
      <AppShell.Header className="app-header">
        <div className="header-inner">
          <Brand className="brand-on-dark" />
          <Menu position="bottom-end" withinPortal>
            <Menu.Target>
              <UnstyledButton className="header-user">
                <Group gap={6} wrap="nowrap">
                  <Text size="sm" truncate maw={220}>{user.fullName}</Text>
                  {user.isAdmin && <Badge size="xs" variant="filled" color="tpu">админ ЦЭУ</Badge>}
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
        </div>
      </AppShell.Header>
      <AppShell.Main>
        <div className="page">{children}</div>
      </AppShell.Main>
    </AppShell>
  );
}
