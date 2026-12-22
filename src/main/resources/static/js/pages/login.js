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
if (params.get('googleLink') === 'required') {
  msg.innerHTML = alertBox('warn', 'An account already exists with this email. Sign in with your password below to verify ownership and link your Google account.');
}
const GOOGLE_ERRORS = {
  not_configured: 'Google Sign-In is not configured on this server yet. Please sign in with your email and password.',
  account_inactive: 'This account is inactive. Contact an administrator for assistance.',
  unverified_email: 'Your Google email address must be verified before you can sign in.',
  missing_email: 'Google did not provide an email address for this account.',
  missing_subject: 'Could not verify your Google account identity. Please try again.',
  staff_link_not_allowed: 'Existing staff accounts cannot be linked automatically with Google. Please sign in with your password.',
  google_account_conflict: 'This account is already linked to a different Google account.',
  access_denied: 'Google Sign-In was canceled.',
  oauth2_failed: 'Google Sign-In could not be completed. Please try again.'
};
const googleErr = params.get('googleError');
if (googleErr) {
  msg.innerHTML = alertBox('error', GOOGLE_ERRORS[googleErr] || GOOGLE_ERRORS.oauth2_failed);
}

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
