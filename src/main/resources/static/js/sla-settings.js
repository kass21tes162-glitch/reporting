// Reusable Admin-only "SLA & Notification Management" control card.
import { get, put } from './api.js';
import { icon } from './icons.js';
import { esc, fmtDateTime, toast, alertBox, skeletonRows, errorState } from './ui.js';

const ENDPOINT = '/api/admin/system-settings/notifications';

const SETTING_META = [
  {
    key: 'SLA_MONITOR_ENABLED',
    field: 'slaMonitorEnabled',
    label: 'SLA Automatic Monitoring',
    desc: 'Runs scheduled checks for open incidents reaching escalation or breach thresholds.'
  },
  {
    key: 'SLA_SMS_ENABLED',
    field: 'slaSmsEnabled',
    label: 'Automatic SMS Notifications',
    desc: 'Sends automatic SMS alerts for urgent reports, workflow updates, and SLA escalations/breaches. Manual test SMS stays active.'
  },
  {
    key: 'SLA_EMAIL_ENABLED',
    field: 'slaEmailEnabled',
    label: 'Automatic Email Notifications',
    desc: 'Sends automatic Email alerts for incident updates and SLA monitoring. Password reset and security emails stay active.'
  }
];

export async function mountSlaNotificationSettings(container) {
  if (!container) return;
  let state = null;
  let saving = false;
  let feedback = null; // { type: 'success' | 'error' | 'info', message: string }

  container.innerHTML = `
    <div class="card-head">
      <div>
        <h2>SLA &amp; Notification Management</h2>
        <p class="small muted mb-0 mt-1">Control automated SLA monitoring and SLA-triggered SMS/Email alerts in real time.</p>
      </div>
    </div>
    ${skeletonRows(3)}`;

  async function load() {
    try {
      state = await get(ENDPOINT);
      render();
    } catch (e) {
      container.innerHTML = `
        <div class="card-head">
          <h2>SLA &amp; Notification Management</h2>
        </div>
        ${errorState(e.message || 'Failed to load SLA notification settings.', 'sla-settings-retry')}`;
      const retry = container.querySelector('#sla-settings-retry');
      if (retry) retry.addEventListener('click', load);
    }
  }

  function settingByKey(key) {
    return (state && Array.isArray(state.settings))
      ? state.settings.find((item) => item.key === key) || null
      : null;
  }

  function render() {
    if (!state) return;
    const summaryUpdatedAt = state.lastUpdatedAt ? fmtDateTime(state.lastUpdatedAt) : 'Not updated yet';
    const summaryUpdatedBy = state.lastUpdatedByName || 'System Default';
    const pauseNotice = !state.slaMonitorEnabled
      ? alertBox('warn', 'Automatic SLA monitoring is currently disabled. No scheduled SLA checks or SLA-triggered SMS/Email alerts will run until it is re-enabled.')
      : '';
    const feedbackHtml = feedback ? `<div class="mb-2">${alertBox(feedback.type, feedback.message)}</div>` : '';

    container.innerHTML = `
      <div class="card-head">
        <div>
          <h2>SLA &amp; Notification Management</h2>
          <p class="small muted mb-0 mt-1">Enforced on the backend and persisted in PostgreSQL across restarts.</p>
        </div>
        <div class="sla-meta-summary small faint">
          <span class="sla-meta-clock">${icon('clock')}<span>Last updated: <strong class="muted">${esc(summaryUpdatedAt)}</strong></span></span>
          <span>By: <strong class="muted">${esc(summaryUpdatedBy)}</strong></span>
        </div>
      </div>
      ${feedbackHtml}
      ${pauseNotice ? `<div class="mb-2">${pauseNotice}</div>` : ''}
      <div class="sla-settings-grid">
        ${SETTING_META.map((meta) => {
          const item = settingByKey(meta.key);
          const enabled = item ? Boolean(item.enabled) : Boolean(state[meta.field]);
          const updatedAt = item && item.updatedAt ? fmtDateTime(item.updatedAt) : 'Default';
          const updatedBy = item && item.updatedByName ? item.updatedByName : 'System Default';
          const updatedByEmail = item && item.updatedByEmail ? ` (${item.updatedByEmail})` : '';
          const inputId = 'sla-toggle-' + meta.field;
          return `
            <section class="sla-setting-item ${enabled ? 'is-enabled' : 'is-disabled'}" aria-labelledby="${inputId}-title">
              <div class="sla-setting-top">
                <div class="sla-setting-info">
                  <h3 id="${inputId}-title">${esc(meta.label)}</h3>
                  <p>${esc(meta.desc)}</p>
                </div>
                <label class="switch-wrap ${saving ? 'is-busy' : ''}" for="${inputId}">
                  <input
                    class="switch-input"
                    type="checkbox"
                    role="switch"
                    id="${inputId}"
                    data-field="${meta.field}"
                    aria-checked="${enabled ? 'true' : 'false'}"
                    aria-label="${esc(meta.label)}"
                    ${enabled ? 'checked' : ''}
                    ${saving ? 'disabled' : ''}>
                  <span class="switch-track" aria-hidden="true"><span class="switch-thumb"></span></span>
                  <span class="switch-state">${enabled ? 'ON' : 'OFF'}</span>
                </label>
              </div>
              <div class="sla-setting-meta">
                <div class="sla-meta-row">
                  <span>Status</span>
                  <span class="badge ${enabled ? 'acc-ACTIVE' : 'acc-INACTIVE'}">${enabled ? 'Enabled' : 'Disabled'}</span>
                </div>
                <div class="sla-meta-row">
                  <span>Last updated</span>
                  <strong>${esc(updatedAt)}</strong>
                </div>
                <div class="sla-meta-row">
                  <span>Updated by</span>
                  <strong title="${esc(updatedBy + updatedByEmail)}">${esc(updatedBy)}</strong>
                </div>
              </div>
            </section>`;
        }).join('')}
      </div>
      <p class="sla-note mt-2 mb-0">
        Manual notifications (such as test SMS, password reset emails, password change confirmations, and Google login notifications) stay active regardless of these automatic toggles.
      </p>`;

    container.querySelectorAll('.switch-input').forEach((input) => {
      input.addEventListener('change', async () => {
        if (saving || !state) return;
        const field = input.dataset.field;
        const nextValue = input.checked;
        const meta = SETTING_META.find((m) => m.field === field);
        const payload = {
          slaMonitorEnabled: Boolean(state.slaMonitorEnabled),
          slaSmsEnabled: Boolean(state.slaSmsEnabled),
          slaEmailEnabled: Boolean(state.slaEmailEnabled),
          [field]: nextValue
        };

        saving = true;
        feedback = null;
        render();

        try {
          state = await put(ENDPOINT, payload);
          const msg = `${meta ? meta.label : 'Setting'} ${nextValue ? 'enabled' : 'disabled'} successfully.`;
          feedback = { type: 'success', message: msg };
          toast(msg, 'success');
        } catch (err) {
          const msg = err.message || 'Could not update SLA notification settings. Please try again.';
          feedback = { type: 'error', message: msg };
          toast(msg, 'error');
        } finally {
          saving = false;
          render();
        }
      });
    });
  }

  await load();
}
