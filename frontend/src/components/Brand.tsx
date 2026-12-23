import { UnstyledButton } from '@mantine/core';
import { Link } from 'react-router';

export function BrandMark({ size = 24 }: { size?: number }) {
  return (
    <svg width={size} height={size} viewBox="0 0 24 24" aria-hidden="true" focusable="false">
      <path d="M12 1.5 21.5 7v10L12 22.5 2.5 17V7L12 1.5Z" fill="#29be46" />
      <path d="M12 7.2 16.7 9.9v5.2L12 17.8l-4.7-2.7V9.9L12 7.2Z" fill="#0e141b" />
    </svg>
  );
}

export function Brand({ to = '/', className = '' }: { to?: string; className?: string }) {
  return (
    <UnstyledButton component={Link} to={to} className={`brand ${className}`} aria-label="ОКО ТПУ, на главную">
      <BrandMark />
      <span className="brand-name">ОКО</span>
      <span className="brand-unit">ТПУ</span>
    </UnstyledButton>
  );
}
