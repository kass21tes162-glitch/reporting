# UCSIRS — ፍሮንት ኤንድ API ግንኙነቶቹ ሙሉ ሰነድ
## እያንዳንዱ ፋይሉ ምን API ይጠቀሙ — ዳታ ከየት ወደ የት

---

## 1. ፍሮንት ኤንድ ያሉ ፋይሎቹ አጠቃላይ

```
static/
├── js/
│   ├── api.js              ← ሁሉም HTTP ጥሪዎቹ ማዕከል
│   ├── shell.js            ← Navigation, Session, Idle timeout
│   ├── geo.js              ← GPS + Google Maps URL parser
│   ├── charts.js           ← SVG charts (donut, bar, column)
│   ├── ui.js               ← UI helpers (toast, modal, pager...)
│   ├── icons.js            ← SVG icons
│   ├── page.js             ← startPage() helper
│   ├── incident-list.js    ← ሪፖርቶቹ ዝርዝር (reusable)
│   ├── incident-detail.js  ← ሪፖርቱ ዝርዝር (reusable)
│   ├── incident-collab.js  ← Comments/Evidence/Witnesses/SLA
│   └── pages/              ← እያንዳንዱ ገጽ logic
│       ├── login.js
│       ├── register.js
│       ├── forgot-password.js
│       ├── index.js
│       ├── dashboard-user.js
│       ├── dashboard-officer.js
│       ├── dashboard-admin.js
│       ├── list-page.js
│       ├── details-page.js
│       ├── submit-incident.js
│       ├── users.js
│       ├── categories.js
│       ├── notifications.js
│       ├── profile.js
│       ├── safety.js
│       ├── officer-shifts.js
│       └── admin-ops.js
```

---

## 2. `api.js` — ሁሉም HTTP ጥሪዎቹ ማዕከል

ይህ ፋይሉ ሌሎቹ ሁሉ ፋይሎቹ ሲጠቀሙ የሚያልፉበት ማዕከል ነው። ምንም ፋይሉ ቀጥታ `fetch()` አይጠቀምም — ሁሉም `api.js` ያልፋሉ።

### ምን ያደርጋሉ?

**CSRF ቶከን አሰባሰቡ:**
```
POST/PUT/DELETE ሲሆን → XSRF-TOKEN cookie ፈልጉ
ካልሆነ → GET /api/auth/csrf ሄዶ ቶከን ያምጣሉ
ቶከኑን X-XSRF-TOKEN header ላይ ያስቀምጣሉ
```

**401 ሲሆን:**
```
Session ካለቀ → /login.html?expired=1 ያዛውሩ
```

**403 + CSRF ሲሆን:**
```
ቶከኑ ካለቀ → ራስ-ሰር ቶከን ታድሶ ደጋፍ ያደርጋሉ
```

### ዋናዎቹ Functions:

| Function | HTTP | ምሳሌ |
|---|---|---|
| `get(path)` | GET | `get('/api/incidents')` |
| `post(path, json)` | POST JSON | `post('/api/incidents', data)` |
| `put(path, json)` | PUT JSON | `put('/api/profile', data)` |
| `patch(path, json)` | PATCH JSON | `patch('/api/shifts/1/status', data)` |
| `del(path)` | DELETE | `del('/api/notifications/1')` |
| `login(email, pw)` | POST form | `login('a@b.com', 'pass')` |
| `logout()` | POST | session ሰርዞ login.html |
| `query(params)` | — | `?status=OPEN&page=0` |

---

## 3. `shell.js` — Navigation እና Session

### ምን API ይጠቀሙ?

| API | መቼ |
|---|---|
| `GET /api/auth/me` | ሁሉም ገጽ ሲጀምሩ — ሚናቸው ፈቃዱን ያረጋጋሉ |
| `GET /api/notifications/unread-count` | ሁሉም ገጽ ሲጀምሩ + ሁሉም 60 ሰከንድ |
| `POST /api/auth/logout` | Sign out ቁልፍ ሲጫኑ |

### ምን ያደርጋሉ?

**ሚና Guard:**
```
ተጠቃሚ ወደ /admin/dashboard.html ሲሄዱ
  → GET /api/auth/me
  → role == 'ADMIN'? ✅ ቀጥሉ
  → role == 'USER'? ❌ → /user/dashboard.html
```

**Navigation:**
```
USER  → Dashboard, Submit, My Reports, Notifications, Profile
OFFICER → Dashboard, Assigned, Shifts, Notifications, Profile
ADMIN → Dashboard, Incidents, Users, Categories, Ops, Notifications, Profile
```

**Idle Timeout:**
```
15 ደቂቃ ምንም ቢቀምጡ → logout(idle=1)
14 ደቂቃ ሲሞሉ → Modal warning
```

---

## 4. `geo.js` — GPS እና Google Maps

### ምን API ይጠቀሙ?
ምንም ባክ ኤንድ API አይጠቀምም — Browser built-in `navigator.geolocation` ብቻ ነው።

### ምን ያደርጋሉ?

**`detectAccuratePosition()`:**
```
navigator.geolocation.watchPosition() ተጠቅሞ
→ ትክክለኛ GPS fix ሲያገኙ (accuracy ≤ 50m) ወዲያው ይሰጣሉ
→ ካልሆነ 6 ሰከንዱ ዘግይቶ ምርጥ fix ይሰጣሉ
→ 12 ሰከንዱ ካለፈ → timeout
```

**`parseGoogleMapsCoords(url)`:**
```
4 ዓይነቶቹ URLs ያነቡ:
1. https://maps.google.com/...@11.5975,37.3955
2. https://maps.google.com/?q=11.5975,37.3955
3. https://maps.google.com/...!3d11.5975!4d37.3955
4. "11.5975, 37.3955" (plain coordinates)
5. "11°36'00.0"N 37°24'00.0"E" (DMS format)
```

---

## 5. `login.js` — መግቢያ ገጽ

### API ጥሪዎቹ:

| ሲሆን | API | ምላሹ |
|---|---|---|
| ገጽ ሲጀምሩ | `GET /api/auth/me` | ቀድሞ ገብተዋሉ? → dashboard |
| Submit ሲጫኑ | `POST /api/auth/login` | 200 → dashboard / 401 → error |

### ዳታ ፍሰቱ:
```
[ተጠቃሚ email+password ጽፈው Submit]
         │
         ▼
  validation (empty check)
         │
         ▼
  api.js → ensureCsrf() → GET /api/auth/csrf (ካልሆነ)
         │
         ▼
  POST /api/auth/login
  Body: username=email&password=... (form-encoded)
         │
         ├── 200 → window.location.href = result.redirect
         └── 401 → "Invalid email or password." error message
```

**Query params ሲፈትሹ:**
```
?idle=1    → "signed out due to inactivity" message
?expired=1 → "session has expired" message
?out=1     → "signed out successfully" message
?reset=1   → "password reset successfully" message
```

---

## 6. `register.js` — ምዝገባ ገጽ

### API ጥሪዎቹ:

| ሲሆን | API | ምላሹ |
|---|---|---|
| ገጽ ሲጀምሩ | `GET /api/auth/me` | ቀድሞ ገብተዋሉ? → dashboard |
| Submit ሲጫኑ | `POST /api/auth/register` | 201 → login.html?registered=1 |

### ዳታ ፍሰቱ:
```
[Submit ሲጫኑ]
         │
         ▼
  Client-side validation:
  - fullName: 2-100 chars (optional)
  - email: valid format, required
  - job: required (STUDENT/LECTURER/OTHER)
  - phone: digits + + () - only
  - password: 5-72, upper+lower+digit
  - confirmPassword: matches password
         │
         ▼
  POST /api/auth/register
  Body JSON: {fullName, email, job, phone, password, confirmPassword}
         │
         ├── 201 → /login.html?registered=1
         ├── 400 → field errors ያሳያሉ
         └── 409 → "email already exists" message
```

---

## 7. `forgot-password.js` — ይለፍ ቃሉ ዳግም

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| Email submit | `POST /api/auth/forgot-password` |
| Reset submit | `POST /api/auth/reset-password` |

### ዳታ ፍሰቱ:
```
Step 1: Email ያስገቡ
  POST /api/auth/forgot-password
  Body: { email: "abebe@bdu.edu.et" }
  ← "If account exists, code sent" (ምንም ቢሆን ተመሳሳይ message → no enumeration)

Step 2: Code + New password
  POST /api/auth/reset-password
  Body: { email, code, newPassword, confirmPassword }
  ← 200 → /login.html?reset=1
  ← 400 → field errors (wrong code, expired, etc.)
```

---

## 8. `dashboard-user.js` — ተማሪ ዳሽቦርዱ

### API ጥሪዎቹ:

| API | ምላሹ | ምን ያሳያሉ |
|---|---|---|
| `GET /api/dashboard` | Dashboard JSON | ሁሉም stats |

### ምን ይሳያሉ?
```
Dashboard JSON ሲደርሱ:
  totals.total       → "My reports" stat card
  totals.awaitingAction → "Waiting" stat card
  totals.open        → "In handling" stat card
  totals.resolved+closed → "Finished" stat card
  byStatus           → donut chart
  recent (6 items)   → ቅርብ ሪፖርቶቹ ሠንጠረዥ
```

---

## 9. `dashboard-officer.js` — ሰራተኛ ዳሽቦርዱ

### API ጥሪዎቹ:

| API | ምላሹ | ምን ያሳያሉ |
|---|---|---|
| `GET /api/dashboard` | Dashboard JSON | ለሰራተኛ scope |

### ምን ይሳያሉ?
```
totals.total      → "Assigned to me" stat
totals.awaitingAction → "To handle" stat
totals.criticalOpen → "Critical open" stat
totals.resolved+closed → "Completed" stat
byStatus          → donut chart
byPriority        → donut chart
recent (6 items)  → ቅርብ assignments
```

---

## 10. `dashboard-admin.js` — አስተዳዳሪ ዳሽቦርዱ

### API ጥሪዎቹ:

| API | ምላሹ | ምን ያሳያሉ |
|---|---|---|
| `GET /api/dashboard` | Full Dashboard JSON | ሁሉም stats |

### ምን ይሳያሉ?
```
totals            → 4 stat cards
byStatus          → donut chart
byPriority        → donut chart
byCategory        → bar list
recent (6 items)  → ሠንጠረዥ
monthlyTrend      → column chart (6 ወር)
officerWorkload   → officer ሠንጠረዥ
avgResolutionHours → "Avg 24.5h to close"
```

---

## 11. `charts.js` — SVG ቻርቶቹ

ምንም API አይጠቀምም። ዳሽቦርዱ ዳታ ወደ SVG ቀያሪ ብቻ ነው።

| Function | ምን ያደርጋሉ |
|---|---|
| `donut(items, opts)` | ዶናት ቻርቱ (byStatus, byPriority) |
| `barList(items)` | Horizontal bars (byCategory) |
| `columns(items)` | Column chart (monthlyTrend) |

---

## 12. `incident-list.js` — ሪፖርቶቹ ዝርዝር (Reusable)

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| ገጽ ሲጀምሩ + filter ሲቀይሩ | `GET /api/incidents?...` |
| ምድቦቹ ለ filter | `GET /api/categories` |
| ሰራተኞቹ ለ filter (ADMIN) | `GET /api/admin/officers` |
| Export CSV | `GET /api/admin/incidents/export?...` |
| አንድ ሪፖርቱ ሰርዝ | `DELETE /api/admin/incidents/{id}` |
| Exported ሰርዝ | `DELETE /api/admin/incidents/exported?...` |

### Filter → API ፍሰቱ:
```
[ተጠቃሚ filter ሲቀይሩ]
         │
         ▼
  debounce (350ms)
         │
         ▼
  GET /api/incidents?
    q=library&
    status=IN_PROGRESS&
    priority=HIGH&
    categoryId=1&
    officerId=uuid&
    from=2026-12-01&
    to=2026-12-31&
    sort=newest&
    page=0&size=10
         │
         ▼
  PageResponse<Summary> JSON
         │
         ▼
  HTML table ሠሩ + pagination
```

### Export → Delete Lifecycle:
```
"Export Excel" ሲጫኑ
  → GET /api/admin/incidents/export?... (blob)
  → CSV ፋይሉ ዳውንሎድ
  → incidents.exportedAt ታሰተካከለ

"Delete exported" ሲጫኑ
  → confirmDialog (destructive)
  → DELETE /api/admin/incidents/exported?...
  → { deleted: 15 }
```

---

## 13. `incident-detail.js` — ሪፖርቱ ዝርዝር (Reusable)

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| ሪፖርቱ ሲጀምሩ | `GET /api/incidents/{id}` |
| Assign ሲጫኑ | `GET /api/admin/officers` |
| Category change | `GET /api/categories` |
| Status ሲቀይሩ | `POST /api/incidents/{id}/status` |
| Officer assign | `POST /api/incidents/{id}/assign` |
| Priority ሲቀይሩ | `PUT /api/incidents/{id}/priority` |
| Category ሲቀይሩ | `PUT /api/incidents/{id}/category` |
| Note ሲጨምሩ | `POST /api/incidents/{id}/updates` |
| ሪፖርቱ ሲሰርዙ | `DELETE /api/admin/incidents/{id}` |

### Status Change ፍሰቱ:
```
[ADMIN "Start review" ቁልፍ ሲጫኑ]
         │
         ▼
  statusDialog() modal ይከፈታሉ
  - note ( አማራጭ ወይም ግዴታ)
  - visibleToReporter checkbox
         │
         ▼
  POST /api/incidents/{id}/status
  Body: { status: "UNDER_REVIEW", note: "...", visibleToReporter: true }
         │
         ▼
  Detail JSON ← render(updated)
  toast("Status updated to Under Review.")
```

---

## 14. `incident-collab.js` — ትብብር ፓናሎቹ

### API ጥሪዎቹ (ሁሉም `GET /api/incidents/{id}/...`):

| Panel | Load API | Actions API |
|---|---|---|
| **Comments** | `GET /comments` | `POST /comments`, `DELETE /comments/{id}` |
| **Witnesses** | `GET /witnesses` | `POST /witnesses`, `PUT /witnesses/{id}` |
| **Evidence** | `GET /evidence` | `POST /evidence`, `POST /evidence/{id}/verify` |
| **Escalations** | `GET /escalations` | `POST /escalations`, `POST /escalations/{id}/acknowledge` |
| **SLA** | `GET /sla` | — |
| **Feedback** | `GET /feedback` | `POST /feedback` |

### Escalation → Acknowledge ፍሰቱ:
```
[OFFICER "Escalate incident" ሲጫኑ]
  POST /api/incidents/{id}/escalations
  Body: { newPriority: "CRITICAL", reason: "Student injured" }
  ← EscalationDto { acknowledged: false }

[ADMIN "Acknowledge" ሲጫኑ]
  POST /api/incidents/{id}/escalations/{escalationId}/acknowledge
  Body: {} (empty)
  ← EscalationDto { acknowledged: true, acknowledgedByName: "Admin A" }
```

---

## 15. `submit-incident.js` — ሪፖርቱ ማቅረቢያ

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| ገጽ ሲጀምሩ | `GET /api/categories` |
| GPS "Find nearest" | `GET /api/campus-locations/nearest?lat=...&lng=...` |
| Submit | `POST /api/incidents` (multipart) |

### ፎቶ Drag-and-drop ፍሰቱ:
```
[ፎቶ ሲቅዱ ወይም drag ሲያደርጉ]
         │
         ▼
  Client-side validation:
  - type: image/jpeg ወይም image/png ብቻ
  - size: 5MB max
  - count: 3 max
         │
         ▼
  URL.createObjectURL() → preview thumbnail
         │
         ▼
  [Submit ሲጫኑ]
  FormData ሠሩ:
  fd.append('categoryId', ...)
  fd.append('location', ...)
  fd.append('description', ...)
  fd.append('latitude', coords.lat) // GPS ካለ
  fd.append('longitude', coords.lng)
  files.forEach(f => fd.append('images', f, f.name))
         │
         ▼
  POST /api/incidents (multipart/form-data)
         │
         ├── 201 → /user/incident-details.html?id=uuid
         └── 400 → field errors
```

---

## 16. `users.js` — ተጠቃሚ አስተዳደር (ADMIN)

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| Load + search | `GET /api/admin/users?q=...&role=...&status=...&page=...` |
| Create | `POST /api/admin/users` |
| Edit | `PUT /api/admin/users/{id}` |
| Password reset | `PUT /api/admin/users/{id}/password` |
| Reset email | `POST /api/admin/users/{id}/password-reset-email` |
| Activate/Deactivate | `PATCH /api/admin/users/{id}/status` |

### Password Reset Email ፍሰቱ:
```
[ADMIN "Reset email" ቁልፍ ሲጫኑ]
  confirmDialog("Issue reset code and email it to Abebe?")
         │
         ▼
  POST /api/admin/users/{id}/password-reset-email
  Body: {}
         │
         ├── res.emailSent: true  → toast("success")
         └── res.emailSent: false → toast("info - no email configured")
```

---

## 17. `categories.js` — ምድብ አስተዳደር (ADMIN)

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| Load | `GET /api/admin/categories` |
| Create | `POST /api/admin/categories` |
| Edit | `PUT /api/admin/categories/{id}` |
| Activate/Deactivate | `PUT /api/admin/categories/{id}` (active: true/false) |
| Delete | `DELETE /api/admin/categories/{id}` |

---

## 18. `notifications.js` — ማሳወቂያዎቹ

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| Load | `GET /api/notifications?unreadOnly=...&page=...` |
| Mark one read | `POST /api/notifications/{id}/read` |
| Mark all read | `POST /api/notifications/read-all` |
| Delete one | `DELETE /api/notifications/{id}` |
| Delete all | `DELETE /api/notifications` |

### "Open" ቁልፍ ፍሰቱ:
```
[ያልተነበበ notification ላይ "Open" ሲጫኑ]
  event.preventDefault()
         │
         ▼
  POST /api/notifications/{id}/read (background)
         │
         ▼
  window.location.href = detail page (IncidentId ጨምሮ)
```

---

## 19. `profile.js` — ፕሮፋይሉ

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| ፕሮፋይሉ load | `GET /api/profile` |
| ፕሮፋይሉ save | `PUT /api/profile` |
| Password change | `PUT /api/profile/password` |

### Password Change ፍሰቱ:
```
[Submit ሲጫኑ]
  PUT /api/profile/password
  Body: { currentPassword, newPassword, confirmPassword }
         │
         ├── 204 → toast("Updated. Please sign in again.")
         │          900ms ደላይ → /login.html?out=1
         └── 400 → field errors
```

---

## 20. `safety.js` — Campus Safety Hub

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| ሁሉም ሲጀምሩ (parallel) | `GET /api/announcements` |
| | `GET /api/emergency-contacts` |
| | `GET /api/campus-locations` |
| GPS "nearest zone" | `GET /api/campus-locations/nearest?latitude=...&longitude=...` |

### GPS Nearest ፍሰቱ:
```
["Find nearest campus zone" ሲጫኑ]
  detectAccuratePosition() ← geo.js
         │
         ▼
  GPS fix ሲያገኙ:
  GET /api/campus-locations/nearest?
    latitude=11.597500&
    longitude=37.395500
         │
         ▼
  { location: { name: "BiT Main Library", code: "BIT-LIB" },
    distanceKm: 0.045 }
         │
         ▼
  accuracy > 300m? → "Approximate location" warning
  accuracy ≤ 300m? → "Nearest: BiT Main Library (0.05 km)" success
```

---

## 21. `officer-shifts.js` — ፈረቃ እና Devices (OFFICER/ADMIN)

### API ጥሪዎቹ:

| ሲሆን | API |
|---|---|
| Load (parallel) | `GET /api/shifts` |
| | `GET /api/shifts/on-duty` |
| | `GET /api/devices` |
| Check-in/Complete | `PATCH /api/shifts/{id}/status` |
| Heartbeat "Ping" | `POST /api/devices/{id}/heartbeat` |
| Deactivate device | `DELETE /api/devices/{id}` |
| Register device | `POST /api/devices` |

---

## 22. `admin-ops.js` — Campus Ops & Audit (ADMIN)

### 6 Tabs እና API ጥሪዎቹ:

**Tab 1 — Announcements:**
| ሲሆን | API |
|---|---|
| Load | `GET /api/admin/announcements` + `GET /api/admin/campus-locations` |
| Publish | `POST /api/admin/announcements` |
| Delete | `DELETE /api/admin/announcements/{id}` |

**Tab 2 — Campus Locations:**
| ሲሆን | API |
|---|---|
| Load | `GET /api/admin/campus-locations` |
| Add | `POST /api/admin/campus-locations` |
| Deactivate | `DELETE /api/admin/campus-locations/{id}` |

**Tab 3 — Emergency Contacts:**
| ሲሆን | API |
|---|---|
| Load | `GET /api/admin/emergency-contacts` |
| Add | `POST /api/admin/emergency-contacts` |
| Delete | `DELETE /api/admin/emergency-contacts/{id}` |

**Tab 4 — SLA Policies:**
| ሲሆን | API |
|---|---|
| Load | `GET /api/admin/sla-policies` + `GET /api/admin/sla-policies/breaches` + `GET /api/categories` |
| Create | `POST /api/admin/sla-policies` |
| Delete | `DELETE /api/admin/sla-policies/{id}` |

**Tab 5 — Shifts & Devices:**
| ሲሆን | API |
|---|---|
| Load | `GET /api/shifts` + `GET /api/admin/officers` + `GET /api/admin/campus-locations` + `GET /api/admin/devices` |
| Schedule | `POST /api/admin/shifts` |
| Cancel shift | `PATCH /api/shifts/{id}/status` |

**Tab 6 — Audit Logs:**
| ሲሆን | API |
|---|---|
| Load | `GET /api/admin/audit-logs?page=0&size=30` |

---

## 23. ሁሉም API ጥሪዎቹ ማጠቃለያ

| ፋይሉ | ጠቅላላ API ጥሪዎቹ |
|---|---|
| `login.js` | 1 |
| `register.js` | 2 |
| `forgot-password.js` | 2 |
| `dashboard-user.js` | 1 |
| `dashboard-officer.js` | 1 |
| `dashboard-admin.js` | 1 |
| `incident-list.js` | 5 |
| `incident-detail.js` | 9 |
| `incident-collab.js` | 12 |
| `submit-incident.js` | 3 |
| `users.js` | 6 |
| `categories.js` | 5 |
| `notifications.js` | 5 |
| `profile.js` | 3 |
| `safety.js` | 4 |
| `officer-shifts.js` | 6 |
| `admin-ops.js` | 15 |
| `shell.js` | 3 |
| **ጠቅላላ** | **~84 API calls** |

---

## 24. ዋናዎቹ Design Patterns

### XSS ጥበቃ — ሁሉም ቦታ
```javascript
// ምንም user ዳታ ቀጥታ HTML ላይ አይሄድም
area.innerHTML = `<td>${esc(user.fullName)}</td>`; // ✅
area.innerHTML = `<td>${user.fullName}</td>`;       // ❌ አይጠቀምም
```

### Parallel API Calls — ፍጥነቱ
```javascript
// አንድ ጊዜ ሁሉም ያምጣሉ
const [announcements, contacts, locations] = await Promise.all([
  get('/api/announcements'),
  get('/api/emergency-contacts'),
  get('/api/campus-locations')
]);
```

### Optimistic UI — Toast + Reload
```javascript
await del('/api/notifications/1');
toast('Deleted.', 'success');  // ወዲያው ያሳያሉ
load();                         // ዝርዝሩ ታድሶ ያሳያሉ
```

### Confirm Dialog — Destructive Actions
```javascript
if (!(await confirmDialog({
  title: 'Delete incident',
  confirmText: 'Delete',
  danger: true
}))) return; // ሰርዝ ቢጫኑ ብቻ ይቀጥሉ
```

---

*ሰነዱ የተዘጋጀው ከ source code ቀጥተኛ ትንተና (Kiro AI) — ታኅሣሥ 2026 ዓ.ም.*
