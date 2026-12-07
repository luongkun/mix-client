import React from 'react';
import { createRoot } from 'react-dom/client';
import App from './App.jsx';
import './tailwind.css';
import './launcher.css';

/* The window frame is painted before React mounts, so the colour mode has to be
   on <html> from the first frame. App mirrors the saved mode into this key on
   every change; until it does, the last known value (or the light default the
   backend ships with) stands in. */
const STORED_MODE_KEY = 'mixclient:colorMode';
try {
  const seed = localStorage.getItem(STORED_MODE_KEY);
  document.documentElement.dataset.mode = seed === 'dark' ? 'dark' : 'light';
} catch {
  document.documentElement.dataset.mode = 'light';
}

createRoot(document.getElementById('root')).render(<App />);
