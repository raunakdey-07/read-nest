import React from 'react';
import ReactDOM from 'react-dom/client';
import { BrowserRouter } from 'react-router-dom';
import App from './App';
import { AuthProvider } from './context/AuthContext';
import { installDemoIfActive } from './demo/demoApi';
import { APP, APP_TITLE } from './appRole';
import 'leaflet/dist/leaflet.css';
import './styles/apk.css';
import './styles/global.css';

// Demo mode (only in this tab): answer API calls from sample data instead of the real backend
installDemoIfActive();

// Separate apps per role: show which one this is in the browser tab
document.title = APP_TITLE[APP];

// Apply the saved light/dark theme before the first paint
document.documentElement.setAttribute('data-theme', localStorage.getItem('rn_theme') === 'dark' ? 'dark' : 'light');

ReactDOM.createRoot(document.getElementById('root')!).render(
  <React.StrictMode>
    <BrowserRouter>
      <AuthProvider>
        <App />
      </AuthProvider>
    </BrowserRouter>
  </React.StrictMode>,
);
