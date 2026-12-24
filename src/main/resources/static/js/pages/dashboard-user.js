import { startPage } from '../page.js';
import { get } from '../api.js';
import { icon } from '../icons.js';
import { esc, STATUS, STATUS_COLORS, skeletonCards, errorState, emptyState, incidentRows, bindIncidentRowClicks, applyWidths } from '../ui.js';
import { donut } from '../charts.js';
import { DETAIL } from '../shell.js';

startPage({ title: 'User Dashboard', roles: ['USER'] }, async (user, root) => {
  root.innerHTML = `<div class="grid grid-4">${skeletonCards(4)}</div>`;
  async function load() {
    try {
      const d = await get('/api/dashboard');
      const t = d.totals;
      root.innerHTML = `
        <div class="page-head"><div><h1>Welcome, ${esc(user.fullName.split(' ')[0])}</h1>
          <p>Track your reports and submit new incidents.</p></div>
          <a class="btn btn-primary" href="/user/submit-incident.html">${icon('plus')}Report an incident</a></div>
        <div class="alert alert-warn mb-2" role="note">${icon('alert')}<span>UCSIRS is not an emergency service. In an emergency contact campus security or the emergency services immediately.</span></div>
        <div class="grid grid-4 stagger">
          ${stat('My reports', t.total, 'All time', 'folder', 'purple')}
          ${stat('Waiting', t.awaitingAction, 'Submitted or under review', 'clock', 'amber')}
          ${stat('In handling', Math.max(0, t.open - t.awaitingAction), 'Assigned or in progress', 'flame', 'blue')}
          ${stat('Finished', t.resolved + t.closed, 'Resolved or closed', 'check', 'green')}
        </div>
        <div class="grid grid-main mt-2">
          <div class="card"><div class="card-head"><h2>Recent reports</h2><a class="btn btn-sm" href="/user/my-reports.html">View all</a></div>
            ${d.recent.length ? `<div class="table-wrap"><table class="table-stack"><thead><tr><th>Reference</th><th>Category / location</th><th>Status</th><th>Reported</th></tr></thead>
              <tbody>${incidentRows(d.recent, { detailBase: DETAIL.USER, showPriority: false })}</tbody></table></div>`
              : emptyState('No reports yet', 'When you report an incident it will appear here.', 'inbox', '<a class="btn btn-primary btn-sm" href="/user/submit-incident.html">Submit your first report</a>')}
          </div>
          <div class="card"><div class="card-head"><h2>Status overview</h2></div>
            ${donut(Object.keys(STATUS).map((k) => ({ label: STATUS[k], value: d.byStatus[k], color: STATUS_COLORS[k] })), { total: t.total, centerLabel: 'Reports' })}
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
