import './i18n';
import React from 'react';
import App from './App.jsx';
import { StrictMode } from 'react';
import { BrowserRouter } from 'react-router-dom';
import { createRoot } from 'react-dom/client';
import { MantineProvider, createTheme } from '@mantine/core';
import { UserProvider } from './context/User/UserProvider.jsx';
import { Notifications } from '@mantine/notifications';
import '@mantine/core/styles.css';
import './theme/david888.css';

const FONT_STACK =
  "'JetBrains Mono', 'Noto Sans TC', system-ui, -apple-system, BlinkMacSystemFont, 'Segoe UI', sans-serif";

const david888Theme = createTheme({
  fontFamily: FONT_STACK,
  fontFamilyMonospace: "'JetBrains Mono', 'Noto Sans TC', monospace",
  fontSizes: {
    xs: '0.84rem',
    sm: '0.94rem',
    md: '1.05rem',
    lg: '1.2rem',
    xl: '1.38rem',
  },
  headings: {
    fontFamily: FONT_STACK,
    fontWeight: '700',
  },
  primaryColor: 'd8Blue',
  primaryShade: { light: 7, dark: 4 },
  autoContrast: true,
  defaultRadius: 'md',
  colors: {
    d8Blue: [
      '#eef3f8',
      '#dce6f0',
      '#b7cbe0',
      '#8faecf',
      '#6a93bf',
      '#4979ae',
      '#2e5c8e',
      '#17324d',
      '#0f2337',
      '#0b1826',
    ],
    d8Saffron: [
      '#fff9e8',
      '#fff0cc',
      '#ffe39e',
      '#ffd46e',
      '#ffc23d',
      '#ffb010',
      '#f2a600',
      '#d18d00',
      '#a66d00',
      '#7a4d00',
    ],
  },
});

export function Main() {
  return (
    <StrictMode>
      <UserProvider>
        <BrowserRouter>
          <MantineProvider theme={david888Theme} defaultColorScheme="light">
            <Notifications />
            <App />
          </MantineProvider>
        </BrowserRouter>
      </UserProvider>
    </StrictMode>
  );
}

createRoot(document.getElementById('root')).render(<Main />);
