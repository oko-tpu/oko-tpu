import type { CSSProperties, ReactNode } from 'react';

export function Metric({
  label,
  children,
  hint,
  tone,
}: {
  label: string;
  children: ReactNode;
  hint?: ReactNode;
  tone?: string;
}) {
  const color = tone ? `var(--mantine-color-${tone.replace('.', '-')})` : undefined;
  return (
    <div className="metric">
      <div className="metric-label">{label}</div>
      <div className="metric-value tabular" style={color ? { color } : undefined}>{children}</div>
      {hint && <div className="metric-hint">{hint}</div>}
    </div>
  );
}

export function MetricStrip({ children, cols = 4 }: { children: ReactNode; cols?: number }) {
  return (
    <div className="metric-strip" style={{ '--metric-cols': cols } as CSSProperties}>
      {children}
    </div>
  );
}
