import type { Health, ProductHealth, ProductHealthStatus } from '../api/types';

// Известное падение важнее нехватки данных: серая лампочка не должна прятать сбой.
export function productHealthStatus(statuses: Health['status'][]): ProductHealthStatus {
  const down = statuses.some((s) => s === 'down');
  const up = statuses.some((s) => s === 'up');
  if (down) return up ? 'degraded' : 'down';
  if (statuses.length > 0 && statuses.every((s) => s === 'up')) return 'up';
  return 'unknown';
}

export function productHealth(services: Health[]): ProductHealth {
  const ms = services.map((h) => h.responseMs).filter((x): x is number => x != null);
  const checked = services.map((h) => h.checkedAt).filter((x): x is string => !!x).sort().at(-1) ?? null;
  return { status: productHealthStatus(services.map((h) => h.status)), responseMs: ms.length ? Math.max(...ms) : null, checkedAt: checked };
}
