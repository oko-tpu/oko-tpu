import { createTheme } from '@mantine/core';

export const theme = createTheme({
  primaryColor: 'tpu',
  primaryShade: { light: 8, dark: 5 },
  defaultRadius: 'xs',
  fontFamily: 'system-ui, -apple-system, "Segoe UI", Roboto, Arial, sans-serif',
  fontFamilyMonospace: '"Cascadia Mono", "SFMono-Regular", Consolas, "Liberation Mono", monospace',
  headings: { fontWeight: '700' },
  colors: {
    tpu: [
      '#eefbf1',
      '#dcf4e2',
      '#b8e8c6',
      '#93dba8',
      '#6ccf88',
      '#46c469',
      '#28be46',
      '#1f9c39',
      '#177b2d',
      '#0f5a21',
    ],
  },
  components: {
    Card: { defaultProps: { withBorder: true, padding: 'lg' } },
    Table: { defaultProps: { verticalSpacing: 'sm' } },
  },
});
