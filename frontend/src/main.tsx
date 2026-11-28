/** Browser entry point: mounts App inside the error boundary, theme provider and toast/confirm provider, then signals that the boot splash can go. */
import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './app/App.tsx';
import '@fontsource-variable/dm-sans';
import '@fontsource-variable/outfit';
import './styles/index.css';
import { ThemeProvider } from './shared/theme/ThemeProvider.tsx';
import { FeedbackProvider } from './shared/ui';
import ErrorBoundary from './shared/ui/ErrorBoundary.tsx';
import { bootReady } from './shared/lib/boot.ts';

const rootEl = document.getElementById('root');
if (!rootEl) throw new Error('Root element #root not found');

ReactDOM.createRoot(rootEl).render(
  <React.StrictMode>
    <ErrorBoundary>
      <ThemeProvider>
        <FeedbackProvider>
          <App />
        </FeedbackProvider>
      </ThemeProvider>
    </ErrorBoundary>
  </React.StrictMode>
);
bootReady();
