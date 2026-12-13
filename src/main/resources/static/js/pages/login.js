import { get, login } from '../api.js';
import { HOME } from '../shell.js';
import { icon } from '../icons.js';
import { alertBox, setLoading, initPasswordToggles } from '../ui.js';

const form = document.getElementById('login-form');
const msg = document.getElementById('msg');
const params = new URLSearchParams(window.location.search);
if (params.get('idle')) msg.innerHTML = alertBox('warn', 'You were automatically signed out due to inactivity. Please sign in again.');
if (params.get('expired')) msg.innerHTML = alertBox('warn', 'Your session has expired. Please sign in again.');
if (params.get('out')) msg.innerHTML = alertBox('success', 'You have been signed out.');
if (params.get('registered')) msg.innerHTML = alertBox('success', 'Account created. You can sign in now.');
if (params.get('reset')) msg.innerHTML = alertBox('success', 'Password updated successfully. A confirmation email has been sent and you can sign in with your new password.');

document.querySelectorAll('[data-icon]').forEach((el) => { el.innerHTML = icon(el.dataset.icon); });
initPasswordToggles(document);

// Already signed in? Go straight to the dashboard.
get('/api/auth/me').then((u) => window.location.replace(HOME[u.role])).catch(() => {});

form.addEventListener('submit', async (e) => {
  e.preventDefault();
  msg.innerHTML = '';
  const email = form.email.value.trim();
  const password = form.password.value;
  if (!email || !password) {
    msg.innerHTML = alertBox('error', 'Enter your email and password.');
    return;
  }
  const btn = form.querySelector('button[type=submit]');
  setLoading(btn, true);
  try {
    const result = await login(email, password);
    window.location.href = HOME[result.role] || '/';
  } catch (err) {
    msg.innerHTML = alertBox('error', err.message);
    setLoading(btn, false);
    form.password.value = '';
    form.password.focus();
  }
});
