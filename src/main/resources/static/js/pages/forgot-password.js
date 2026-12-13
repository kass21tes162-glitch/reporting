import { request } from '../api.js';
import { icon } from '../icons.js';
import { alertBox, setLoading, initPasswordToggles } from '../ui.js';

const PASSWORD_RULE = /^(?=.*[a-z])(?=.*[A-Z])(?=.*\d).{5,72}$/;

document.querySelectorAll('[data-icon]').forEach((el) => {
  el.innerHTML = icon(el.dataset.icon);
});
initPasswordToggles(document);

const stepRequest = document.getElementById('step-request');
const stepReset = document.getElementById('step-reset');
const requestForm = document.getElementById('request-form');
const resetForm = document.getElementById('reset-form');
const msgRequest = document.getElementById('msg-request');
const msgReset = document.getElementById('msg-reset');

function showStep(step, prefillEmail = '') {
  const showReset = step === 'reset';
  stepRequest.classList.toggle('hidden', showReset);
  stepReset.classList.toggle('hidden', !showReset);
  if (showReset && prefillEmail) {
    resetForm.email.value = prefillEmail;
  }
}

function fieldError(form, prefix, name, message) {
  const el = document.getElementById(prefix + name) || document.getElementById('err-' + name);
  if (el) el.textContent = message;
  const input = form.querySelector(`[name="${CSS.escape(name)}"]`);
  if (input) input.closest('.field')?.classList.add('invalid');
}

function clearErrors(form) {
  form.querySelectorAll('.field').forEach((f) => f.classList.remove('invalid'));
  form.querySelectorAll('.field-error').forEach((e) => { e.textContent = ''; });
}

const params = new URLSearchParams(window.location.search);
if (params.get('code') || params.get('step') === 'reset') {
  if (params.get('code')) {
    resetForm.code.value = params.get('code');
    msgReset.innerHTML = alertBox('info', 'Reset link verified. Enter and confirm your new password below.');
  }
  showStep('reset', params.get('email') || '');
}

document.getElementById('go-step-reset').addEventListener('click', (e) => {
  e.preventDefault();
  showStep('reset', requestForm.email.value.trim());
});

document.getElementById('go-step-request').addEventListener('click', (e) => {
  e.preventDefault();
  msgRequest.innerHTML = '';
  showStep('request');
});

requestForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  clearErrors(requestForm);
  msgRequest.innerHTML = '';

  const email = requestForm.email.value.trim();
  if (!email) {
    fieldError(requestForm, 'err-', 'email', 'Email address is required.');
    return;
  }
  if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    fieldError(requestForm, 'err-', 'email', 'Enter a valid email address.');
    return;
  }

  const btn = requestForm.querySelector('button[type=submit]');
  setLoading(btn, true);

  try {
    const res = await request('/api/auth/forgot-password', {
      method: 'POST',
      json: { email }
    });
    msgReset.innerHTML = alertBox('info', (res && res.message) || 'If an active account exists for this email, a password reset code and link have been sent.');
    showStep('reset', email);
  } catch (err) {
    msgRequest.innerHTML = alertBox('error', err.message);
  } finally {
    setLoading(btn, false);
  }
});

resetForm.addEventListener('submit', async (e) => {
  e.preventDefault();
  clearErrors(resetForm);
  msgReset.innerHTML = '';

  const email = resetForm.email.value.trim();
  const code = resetForm.code.value.trim();
  const newPassword = resetForm.newPassword.value;
  const confirmPassword = resetForm.confirmPassword.value;

  let hasError = false;
  if (!email) {
    fieldError(resetForm, 'err-reset-', 'email', 'Email address is required.');
    hasError = true;
  } else if (!/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)) {
    fieldError(resetForm, 'err-reset-', 'email', 'Enter a valid email address.');
    hasError = true;
  }
  if (!code || code.length < 4 || code.length > 64) {
    fieldError(resetForm, 'err-', 'code', 'Enter the reset code (4-64 characters).');
    hasError = true;
  }
  if (!newPassword) {
    fieldError(resetForm, 'err-', 'newPassword', 'New password is required.');
    hasError = true;
  } else if (!PASSWORD_RULE.test(newPassword)) {
    fieldError(resetForm, 'err-', 'newPassword', 'Password must be 5-72 characters with uppercase, lowercase, and a digit.');
    hasError = true;
  }
  if (!confirmPassword) {
    fieldError(resetForm, 'err-', 'confirmPassword', 'Please confirm your new password.');
    hasError = true;
  } else if (newPassword !== confirmPassword) {
    fieldError(resetForm, 'err-', 'confirmPassword', 'Passwords do not match.');
    hasError = true;
  }
  if (hasError) return;

  const btn = resetForm.querySelector('button[type=submit]');
  setLoading(btn, true);

  try {
    await request('/api/auth/reset-password', {
      method: 'POST',
      json: { email, code, newPassword, confirmPassword }
    });
    window.location.href = '/login.html?reset=1';
  } catch (err) {
    if (err.errors) {
      let any = false;
      Object.entries(err.errors).forEach(([name, message]) => {
        fieldError(resetForm, name === 'email' ? 'err-reset-' : 'err-', name, message);
        any = true;
      });
      if (!any) msgReset.innerHTML = alertBox('error', err.message);
    } else {
      msgReset.innerHTML = alertBox('error', err.message);
    }
    setLoading(btn, false);
  }
});
