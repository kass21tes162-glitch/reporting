import { startPage } from '../page.js';
import { get } from '../api.js';
import { icon } from '../icons.js';
import { esc, STATUS, STATUS_COLORS, PRIORITY, PRIORITY_COLORS, skeletonCards, errorState, emptyState, incidentRows, bindIncidentRowClicks, applyWidths } from '../ui.js';
import { donut } from '../charts.js';
import { DETAIL } from '../shell.js';

startPage({ title: 'Officer Dashboard', roles: ['OFFICER'] }, async (user, root) => {
  root.innerHTML = `<div class="grid grid-4">${skeletonCards(4)}</div>`;
  async function load() {
    try {
      const d = await get('/api/dashboard');
      const t = d.totals;
      root.innerHTML = `
        <div class="page-head"><div><h1>Welcome, ${esc(user.fullName.split(' ')[0])}</h1><p>Your assigned incidents and workload.</p></div>
          <a class="btn btn-primary" href="/officer/assigned-incidents.html">${icon('list')}Open assigned incidents</a></div>
        <div class="grid grid-4 stagger">
          ${stat('Assigned to me', t.total, 'All time', 'folder', 'purple')}
          ${stat('To handle', t.awaitingAction, 'Assigned or in progress', 'flame', 'amber')}
          ${stat('Critical open', t.criticalOpen, 'Needs attention first', 'alert', 'red')}
          ${stat('Completed', t.resolved + t.closed, 'Resolved or closed', 'check', 'green')}
        </div>
        <div class="grid grid-main mt-2">
          <div class="card"><div class="card-head"><h2>Latest assignments</h2><a class="btn btn-sm" href="/officer/assigned-incidents.html">View all</a></div>
            ${d.recent.length ? `<div class="table-wrap"><table class="table-stack"><thead><tr><th>Reference</th><th>Category / location</th><th>Reporter</th><th>Priority</th><th>Status</th><th>Reported</th></tr></thead>
              <tbody>${incidentRows(d.recent, { detailBase: DETAIL.OFFICER, showReporter: true })}</tbody></table></div>`
              : emptyState('Nothing assigned yet', 'When an administrator assigns you an incident it will appear here.', 'inbox')}</div>
          <div class="stack">
            <div class="card"><div class="card-head"><h2>By status</h2></div>
              ${donut(Object.keys(STATUS).map((k) => ({ label: STATUS[k], value: d.byStatus[k], color: STATUS_COLORS[k] })), { total: t.total, centerLabel: 'Incidents' })}</div>
            <div class="card"><div class="card-head"><h2>By priority</h2></div>
              ${donut(Object.keys(PRIORITY).map((k) => ({ label: PRIORITY[k], value: d.byPriority[k] || 0, color: PRIORITY_COLORS[k] })), { total: t.total, centerLabel: 'Incidents' })}</div>
          </div>
        </div>`;
      applyWidths(root);
      bindIncidentRowClicks(root);
    } catch (e) {
      root.innerHTML = `<div class="card">${errorState(e.message)}</div>`;
      root.querySelector('#retry').addEventListener('click', load);
    }
  }
  await load();
});

function stat(label, value, hint, ic, accent) {
  return `<div class="stat accent-${accent}"><div class="ico">${icon(ic)}</div><div class="label">${esc(label)}</div><div class="value">${value}</div><div class="hint">${esc(hint)}</div></div>`;
}
