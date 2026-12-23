import { createTheme } from '@mantine/core';

export const theme = createTheme({
  colors: {
    oko: ['#edf9ef', '#d4f1d9', '#ade7b7', '#80db90', '#50ca67', '#38c453', '#29be46', '#147d38', '#0d682f', '#084d23'],
  },
  primaryColor: 'oko',
  primaryShade: 7,
  defaultRadius: 'md',
  fontFamily: 'system-ui, -apple-system, "Segoe UI", Roboto, Arial, sans-serif',
  headings: { fontWeight: '650' },
  components: {
    Card: { defaultProps: { withBorder: true, padding: 'lg' } },
    Table: { defaultProps: { verticalSpacing: 'sm' } },
  },
});
