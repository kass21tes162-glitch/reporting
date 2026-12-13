import { startPage } from '../page.js';
import { get, post, patch, del, query } from '../api.js';
import { icon } from '../icons.js';
import { esc, fmtDateTime, skeletonRows, errorState, toast, setLoading, PRIORITY } from '../ui.js';

const TABS = [
  ['announcements', 'Announcements'],
  ['locations', 'Campus Locations'],
  ['contacts', 'Emergency Contacts'],
  ['sla', 'SLA Policies & Breaches'],
  ['shifts', 'Shifts & Devices'],
  ['alerts', 'Email & SMS Alerts'],
  ['audit', 'Audit Logs']
];

startPage({ title: 'Campus Ops & Audit', roles: ['ADMIN'] }, async (user, root) => {
  let activeTab = 'announcements';

  root.innerHTML = `
    <div class="page-head"><div><h1>Campus operations &amp; audit</h1>
      <p>Manage safety announcements, campus zones, contacts, SLA policies, shifts, and audit logs.</p></div></div>
    <div class="row wrap mb-2" id="ops-tabs">
      ${TABS.map(([id, label]) => `<button class="btn btn-sm ${id === activeTab ? 'btn-primary' : ''}" type="button" data-tab="${id}">${esc(label)}</button>`).join('')}
    </div>
    <div id="ops-body" class="stack">${skeletonRows(6)}</div>`;

  const tabsEl = root.querySelector('#ops-tabs');
  const body = root.querySelector('#ops-body');

  tabsEl.querySelectorAll('[data-tab]').forEach((b) => b.addEventListener('click', () => {
    activeTab = b.dataset.tab;
    tabsEl.querySelectorAll('[data-tab]').forEach((x) => x.classList.toggle('btn-primary', x.dataset.tab === activeTab));
    loadTab();
  }));

  async function loadTab() {
    body.innerHTML = `<div class="card">${skeletonRows(5)}</div>`;
    try {
      if (activeTab === 'announcements') await renderAnnouncements();
      else if (activeTab === 'locations') await renderLocations();
      else if (activeTab === 'contacts') await renderContacts();
      else if (activeTab === 'sla') await renderSla();
      else if (activeTab === 'shifts') await renderShifts();
      else if (activeTab === 'alerts') await renderAlerts();
      else await renderAudit();
    } catch (e) {
      body.innerHTML = `<div class="card">${errorState(e.message)}</div>`;
      const r = body.querySelector('#retry');
      if (r) r.addEventListener('click', loadTab);
    }
  }

  async function renderAnnouncements() {
    const [list, locs] = await Promise.all([get('/api/admin/announcements'), get('/api/admin/campus-locations')]);
    body.innerHTML = `
      <div class="card"><div class="card-head"><h2>Publish announcement</h2></div>
        <form id="ann-form" class="form-grid" novalidate>
          <div class="field"><input class="input" name="title" maxlength="160" placeholder="Title *"></div>
          <div class="field"><select name="severity"><option value="INFO">Info</option><option value="WARNING">Warning</option><option value="URGENT">Urgent</option></select></div>
          <div class="field"><select name="targetRole"><option value="">All roles</option><option value="USER">Users only (Students / Staff)</option><option value="OFFICER">Officers only</option><option value="ADMIN">Admins only</option></select></div>
          <div class="field"><select name="campusLocationId"><option value="">All campus areas</option>${locs.map((l) => `<option value="${l.id}">${esc(l.name)}</option>`).join('')}</select></div>
          <div class="field full"><textarea class="input" name="message" rows="3" maxlength="3000" placeholder="Announcement message *"></textarea></div>
          <div class="full row end"><button class="btn btn-primary btn-sm" type="submit">${icon('plus')}Publish</button></div>
        </form>
      </div>
      <div class="card"><div class="card-head"><h2>All announcements (${list.length})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>Title</th><th>Severity</th><th>Target</th><th>Created</th><th></th></tr></thead><tbody>
          ${list.map((a) => `<tr>
            <td><strong>${esc(a.title)}</strong><div class="muted small">${esc(a.message)}</div></td>
            <td>${esc(a.severity)}</td>
            <td>${a.targetRole ? esc(a.targetRole) : 'All'}</td>
            <td class="nowrap">${fmtDateTime(a.createdAt)}</td>
            <td class="right"><button class="btn btn-sm btn-danger" data-del-ann="${a.id}" type="button">${icon('trash')}</button></td>
          </tr>`).join('')}</tbody></table></div>
      </div>`;
    body.querySelector('#ann-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const f = e.target;
      const btn = f.querySelector('button[type=submit]');
      setLoading(btn, true);
      try {
        await post('/api/admin/announcements', {
          title: f.title.value,
          severity: f.severity.value,
          targetRole: f.targetRole.value || null,
          campusLocationId: f.campusLocationId.value || null,
          message: f.message.value,
          active: true
        });
        toast('Announcement published.', 'success');
        loadTab();
      } catch (err) { toast(err.message, 'error'); setLoading(btn, false); }
    });
    body.querySelectorAll('[data-del-ann]').forEach((b) => b.addEventListener('click', async () => {
      try { await del('/api/admin/announcements/' + b.dataset.delAnn); toast('Deleted.', 'success'); loadTab(); }
      catch (err) { toast(err.message, 'error'); }
    }));
  }

  async function renderLocations() {
    const list = await get('/api/admin/campus-locations');
    body.innerHTML = `
      <div class="card"><div class="card-head"><h2>Add campus location</h2></div>
        <form id="loc-form" class="form-grid" novalidate>
          <div class="field"><input class="input" name="code" maxlength="30" placeholder="Code (e.g. BIT-NEW) *"></div>
          <div class="field"><input class="input" name="name" maxlength="120" placeholder="Location name *"></div>
          <div class="field"><input class="input" name="buildingOrZone" maxlength="120" placeholder="Building / Zone"></div>
          <div class="field"><input class="input" name="latitude" type="number" step="any" placeholder="Latitude (optional)"></div>
          <div class="field"><input class="input" name="longitude" type="number" step="any" placeholder="Longitude (optional)"></div>
          <div class="full row end"><button class="btn btn-primary btn-sm" type="submit">${icon('plus')}Add location</button></div>
        </form>
      </div>
      <div class="card"><div class="card-head"><h2>Campus locations (${list.length})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>Code</th><th>Name</th><th>Zone</th><th>Status</th><th></th></tr></thead><tbody>
          ${list.map((l) => `<tr>
            <td class="mono">${esc(l.code)}</td>
            <td><strong>${esc(l.name)}</strong></td>
            <td>${l.buildingOrZone ? esc(l.buildingOrZone) : '&mdash;'}</td>
            <td><span class="badge acc-${l.active ? 'ACTIVE' : 'INACTIVE'}">${l.active ? 'Active' : 'Inactive'}</span></td>
            <td class="right">${l.active ? `<button class="btn btn-sm btn-danger" data-del-loc="${l.id}" type="button">Deactivate</button>` : ''}</td>
          </tr>`).join('')}</tbody></table></div>
      </div>`;
    body.querySelector('#loc-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const f = e.target;
      const btn = f.querySelector('button[type=submit]');
      setLoading(btn, true);
      try {
        await post('/api/admin/campus-locations', {
          code: f.code.value,
          name: f.name.value,
          buildingOrZone: f.buildingOrZone.value || null,
          latitude: f.latitude.value ? Number(f.latitude.value) : null,
          longitude: f.longitude.value ? Number(f.longitude.value) : null,
          active: true
        });
        toast('Location added.', 'success');
        loadTab();
      } catch (err) { toast(err.message, 'error'); setLoading(btn, false); }
    });
    body.querySelectorAll('[data-del-loc]').forEach((b) => b.addEventListener('click', async () => {
      try { await del('/api/admin/campus-locations/' + b.dataset.delLoc); toast('Location deactivated.', 'success'); loadTab(); }
      catch (err) { toast(err.message, 'error'); }
    }));
  }

  async function renderContacts() {
    const list = await get('/api/admin/emergency-contacts');
    body.innerHTML = `
      <div class="card"><div class="card-head"><h2>Add emergency contact</h2></div>
        <form id="ct-form" class="form-grid" novalidate>
          <div class="field"><input class="input" name="name" maxlength="120" placeholder="Contact name *"></div>
          <div class="field"><input class="input" name="department" maxlength="120" placeholder="Department *"></div>
          <div class="field"><input class="input" name="phone" maxlength="30" placeholder="Phone *"></div>
          <div class="field"><input class="input" name="availableHours" maxlength="100" placeholder="Hours (e.g. 24/7)"></div>
          <div class="full row end"><button class="btn btn-primary btn-sm" type="submit">${icon('plus')}Add contact</button></div>
        </form>
      </div>
      <div class="card"><div class="card-head"><h2>Emergency contacts (${list.length})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>Name</th><th>Department</th><th>Phone</th><th>Hours</th><th></th></tr></thead><tbody>
          ${list.map((c) => `<tr>
            <td><strong>${esc(c.name)}</strong></td>
            <td>${esc(c.department)}</td>
            <td class="mono">${esc(c.phone)}</td>
            <td>${c.availableHours ? esc(c.availableHours) : '24/7'}</td>
            <td class="right"><button class="btn btn-sm btn-danger" data-del-ct="${c.id}" type="button">${icon('trash')}</button></td>
          </tr>`).join('')}</tbody></table></div>
      </div>`;
    body.querySelector('#ct-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const f = e.target;
      const btn = f.querySelector('button[type=submit]');
      setLoading(btn, true);
      try {
        await post('/api/admin/emergency-contacts', {
          name: f.name.value, department: f.department.value, phone: f.phone.value,
          availableHours: f.availableHours.value || null, priorityOrder: list.length + 1, active: true
        });
        toast('Contact saved.', 'success');
        loadTab();
      } catch (err) { toast(err.message, 'error'); setLoading(btn, false); }
    });
    body.querySelectorAll('[data-del-ct]').forEach((b) => b.addEventListener('click', async () => {
      try { await del('/api/admin/emergency-contacts/' + b.dataset.delCt); toast('Deleted.', 'success'); loadTab(); }
      catch (err) { toast(err.message, 'error'); }
    }));
  }

  async function renderSla() {
    const [policies, breaches, categories] = await Promise.all([
      get('/api/admin/sla-policies'),
      get('/api/admin/sla-policies/breaches'),
      get('/api/categories?includeInactive=true')
    ]);
    body.innerHTML = `
      <div class="card"><div class="card-head"><h2>Active SLA breaches / escalation due (${breaches.length})</h2></div>
        ${breaches.length ? `<div class="table-wrap"><table class="table-stack"><thead><tr><th>Incident</th><th>Policy</th><th>Resolution due</th><th>Status</th></tr></thead><tbody>
          ${breaches.map((b) => `<tr>
            <td><a class="mono" href="/admin/incident-details.html?id=${b.incidentId}">${esc(b.reference)}</a></td>
            <td>${esc(b.policyName)}</td>
            <td class="nowrap">${fmtDateTime(b.resolutionDeadline)}</td>
            <td><span class="badge acc-INACTIVE">${b.resolutionBreached ? 'Breached' : 'Escalation due'}</span></td>
          </tr>`).join('')}</tbody></table></div>` : '<p class="muted small">No open SLA breaches.</p>'}
      </div>
      <div class="card"><div class="card-head"><h2>Create SLA policy</h2></div>
        <form id="sla-form" class="form-grid" novalidate>
          <div class="field"><input class="input" name="name" maxlength="120" placeholder="Policy name *"></div>
          <div class="field"><select name="priority">${Object.keys(PRIORITY).map((p) => `<option value="${p}">${PRIORITY[p]}</option>`).join('')}</select></div>
          <div class="field"><select name="categoryId"><option value="">All categories (default)</option>${categories.map((c) => `<option value="${c.id}">${esc(c.name)}</option>`).join('')}</select></div>
          <div class="field"><input class="input" name="responseTargetMinutes" type="number" min="1" max="10080" placeholder="Response target (min) *" value="30"></div>
          <div class="field"><input class="input" name="escalationMinutes" type="number" min="1" max="43200" placeholder="Escalation after (min) *" value="120"></div>
          <div class="field"><input class="input" name="resolutionTargetMinutes" type="number" min="1" max="43200" placeholder="Resolution target (min) *" value="480"></div>
          <div class="full row end"><button class="btn btn-primary btn-sm" type="submit">${icon('plus')}Create SLA policy</button></div>
        </form>
      </div>
      <div class="card"><div class="card-head"><h2>SLA policies (${policies.length})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>Name</th><th>Priority</th><th>Response (m)</th><th>Escalate (m)</th><th>Resolve (m)</th><th></th></tr></thead><tbody>
          ${policies.map((p) => `<tr>
            <td><strong>${esc(p.name)}</strong>${p.categoryName ? `<div class="muted small">${esc(p.categoryName)}</div>` : ''}</td>
            <td>${esc(PRIORITY[p.priority] || p.priority)}</td>
            <td>${p.responseTargetMinutes}</td>
            <td>${p.escalationMinutes}</td>
            <td>${p.resolutionTargetMinutes}</td>
            <td class="right"><button class="btn btn-sm btn-danger" data-del-sla="${p.id}" type="button">${icon('trash')}</button></td>
          </tr>`).join('')}</tbody></table></div>
      </div>`;
    body.querySelector('#sla-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const f = e.target;
      const btn = f.querySelector('button[type=submit]');
      setLoading(btn, true);
      try {
        await post('/api/admin/sla-policies', {
          name: f.name.value,
          priority: f.priority.value,
          categoryId: f.categoryId.value ? Number(f.categoryId.value) : null,
          responseTargetMinutes: Number(f.responseTargetMinutes.value),
          escalationMinutes: Number(f.escalationMinutes.value),
          resolutionTargetMinutes: Number(f.resolutionTargetMinutes.value),
          active: true
        });
        toast('SLA policy created.', 'success');
        loadTab();
      } catch (err) { toast(err.message, 'error'); setLoading(btn, false); }
    });
    body.querySelectorAll('[data-del-sla]').forEach((b) => b.addEventListener('click', async () => {
      try { await del('/api/admin/sla-policies/' + b.dataset.delSla); toast('Policy deleted.', 'success'); loadTab(); }
      catch (err) { toast(err.message, 'error'); }
    }));
  }

  async function renderShifts() {
    const [shifts, officers, locs, devices] = await Promise.all([
      get('/api/shifts'), get('/api/admin/officers'), get('/api/admin/campus-locations'), get('/api/admin/devices')
    ]);
    body.innerHTML = `
      <div class="card"><div class="card-head"><h2>Schedule officer shift</h2></div>
        <form id="sh-form" class="form-grid" novalidate>
          <div class="field"><select name="officerId"><option value="">Select officer...</option>${officers.map((o) => `<option value="${o.id}">${esc(o.fullName)}</option>`).join('')}</select></div>
          <div class="field"><select name="campusLocationId"><option value="">General campus</option>${locs.map((l) => `<option value="${l.id}">${esc(l.name)}</option>`).join('')}</select></div>
          <div class="field"><label class="small muted">Start</label><input class="input" name="shiftStart" type="datetime-local"></div>
          <div class="field"><label class="small muted">End</label><input class="input" name="shiftEnd" type="datetime-local"></div>
          <div class="full row end"><button class="btn btn-primary btn-sm" type="submit">${icon('plus')}Schedule shift</button></div>
        </form>
      </div>
      <div class="card"><div class="card-head"><h2>All shifts (${shifts.length})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>Officer</th><th>Zone</th><th>Window</th><th>Status</th><th class="right">Actions</th></tr></thead><tbody>
          ${shifts.map((s) => `<tr>
            <td><strong>${esc(s.officerName)}</strong></td>
            <td>${s.campusLocationName ? esc(s.campusLocationName) : 'General'}</td>
            <td class="small">${fmtDateTime(s.shiftStart)} &rarr; ${fmtDateTime(s.shiftEnd)}</td>
            <td><span class="badge acc-${s.status === 'ACTIVE' ? 'ACTIVE' : 'INACTIVE'}">${esc(s.statusLabel)}</span></td>
            <td class="right"><div class="row end">
              ${s.status === 'SCHEDULED' ? `<button class="btn btn-sm btn-danger" data-shift-st="${s.id}" data-to="CANCELLED" type="button">Cancel</button>` : ''}
            </div></td>
          </tr>`).join('')}</tbody></table></div>
      </div>
      <div class="card"><div class="card-head"><h2>Active responder devices (${devices.length})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>User</th><th>Device</th><th>Platform</th><th>Last seen</th></tr></thead><tbody>
          ${devices.map((d) => `<tr><td>${esc(d.userName)}</td><td>${esc(d.deviceName)}</td><td>${esc(d.platform)}</td><td>${d.lastSeenAt ? fmtDateTime(d.lastSeenAt) : '&mdash;'}</td></tr>`).join('')}</tbody></table></div>
      </div>`;
    body.querySelector('#sh-form').addEventListener('submit', async (e) => {
      e.preventDefault();
      const f = e.target;
      const btn = f.querySelector('button[type=submit]');
      setLoading(btn, true);
      try {
        await post('/api/admin/shifts', {
          officerId: f.officerId.value,
          campusLocationId: f.campusLocationId.value || null,
          shiftStart: f.shiftStart.value,
          shiftEnd: f.shiftEnd.value
        });
        toast('Shift scheduled.', 'success');
        loadTab();
      } catch (err) { toast(err.message, 'error'); setLoading(btn, false); }
    });
    body.querySelectorAll('[data-shift-st]').forEach((b) => b.addEventListener('click', async () => {
      try {
        await patch(`/api/shifts/${b.dataset.shiftSt}/status`, { status: b.dataset.to });
        toast('Shift updated.', 'success');
        loadTab();
      } catch (err) { toast(err.message, 'error'); }
    }));
  }

  async function renderAlerts() {
    const info = await get('/api/admin/notifications/channels');
    const logs = info.recentDeliveries || [];
    body.innerHTML = `
      <div class="grid grid-2 mb-2">
        <div class="card">
          <div class="card-head"><h2>Email notifications</h2></div>
          <dl class="kv">
            <dt>Status</dt><dd><span class="badge acc-${info.emailConfigured ? 'ACTIVE' : 'INACTIVE'}">${info.emailConfigured ? 'Configured' : 'Disabled'}</span></dd>
            <dt>From</dt><dd class="mono small">${info.emailFrom ? esc(info.emailFrom) : '&mdash;'}</dd>
            <dt>SMTP Host</dt><dd class="mono small">${info.emailHost ? esc(info.emailHost) : '&mdash;'}</dd>
          </dl>
        </div>
        <div class="card">
          <div class="card-head"><h2>SMS urgent alerts</h2></div>
          <dl class="kv">
            <dt>Status</dt><dd><span class="badge acc-${info.smsConfigured ? 'ACTIVE' : 'INACTIVE'}">${info.smsConfigured ? 'Configured' : 'Disabled'}</span></dd>
            <dt>Provider</dt><dd class="mono small">${esc(info.smsProvider || 'none')}</dd>
            <dt>Trigger</dt><dd class="small">Immediate on urgent reports, urgent status changes, priority upgrades &amp; SLA breaches</dd>
          </dl>
        </div>
      </div>
      <div class="card">
        <div class="card-head"><h2>Recent Email &amp; SMS dispatches (${logs.length})</h2></div>
        ${logs.length ? `<div class="table-wrap"><table class="table-stack"><thead><tr><th>Time</th><th>Channel</th><th>Recipient</th><th>Reference</th><th>Status</th><th>Details</th></tr></thead><tbody>
          ${logs.map((d) => `<tr>
            <td class="nowrap small">${fmtDateTime(d.timestamp)}</td>
            <td><span class="badge">${esc(d.channel)}</span></td>
            <td class="small">${esc(d.recipientName || '')} <span class="muted">${esc(d.recipient)}</span></td>
            <td class="mono small">${d.reference ? esc(d.reference) : '&mdash;'}</td>
            <td><span class="badge">${esc(d.status)}</span></td>
            <td class="small">${d.detail ? esc(d.detail) : '&mdash;'}</td>
          </tr>`).join('')}</tbody></table></div>` : '<p class="muted small">No Email or SMS dispatches recorded yet in this server session.</p>'}
      </div>`;
  }

  async function renderAudit() {
    const page = await get('/api/admin/audit-logs' + query({ page: 0, size: 30 }));
    body.innerHTML = `
      <div class="card"><div class="card-head"><h2>Recent audit trail (${page.totalItems})</h2></div>
        <div class="table-wrap"><table class="table-stack"><thead><tr><th>Time</th><th>Actor</th><th>Action</th><th>Entity</th><th>Details</th></tr></thead><tbody>
          ${page.items.map((a) => `<tr>
            <td class="nowrap small">${fmtDateTime(a.createdAt)}</td>
            <td class="small">${a.actorEmail ? esc(a.actorEmail) : '<span class="faint">System</span>'}</td>
            <td class="mono small">${esc(a.action)}</td>
            <td class="small">${esc(a.entityType)}</td>
            <td class="small">${a.details ? esc(a.details) : '&mdash;'}</td>
          </tr>`).join('')}</tbody></table></div>
      </div>`;
  }

  await loadTab();
});
