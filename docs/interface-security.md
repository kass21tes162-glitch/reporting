# የኢንተርፌስ ደህንነት ማብራሪያ
### Bahir Dar University — Incident Reporting System

---

## 1. አጠቃላይ መግቢያ

ይህ ሰነድ ሲስተሙ ተጠቃሚዎቹን፣ ዳታቸውን፣ እና አፕሊኬሽኑን ሳይፈቅዱ ከሚያደርጉ ድርጊቶች (unauthorized access) ለመጠበቅ የሚጠቀምባቸውን ደህንነት ዘዴዎች ያስረዳል። ኮድ ሳይቀይሩ — ማብራሪያ ብቻ።

---

## 2. ሶስቱ ዋና ሚናዎች (Roles)

ሲስተሙ ሶስት የተጠቃሚ ሚናዎችን ብቻ ያውቃል።

| ሚና | ስም | ሙሉ ሥልጣን |
|---|---|---|
| `USER` | ተራ ተጠቃሚ | የራሱን ሪፖርት ያቀርባል፣ ሁኔታ ይከታተላል |
| `OFFICER` | ደህንነት ኦፊሰር | የተመደቡለትን ጉዳዮች ብቻ ያስተናግዳል |
| `ADMIN` | አስተዳዳሪ | ሁሉንም ዳታ ያያል፣ ሁሉንም ማናጀ ያደርጋል |

---

## 3. URL ደረጃ ቁጥጥር (URL-Level Authorization)

`SecurityConfig.java` ውስጥ ሲስተሙ ሶስት ዓይነት URL ቡድኖች አሉት።

### 3.1 ሳያስተዋውቁ ሊደርሱባቸው የሚችሉ (Public)

```
GET  /                       — ዋና ፔጅ
GET  /login.html             — ግቤት ፎርም
GET  /register.html          — ምዝገባ ፎርም
GET  /css/**, /js/**         — ስታቲክ ፋይሎች
GET  /api/categories         — ምድቦች ዝርዝር
GET  /api/emergency-contacts — ድንገተኛ ስልኮች
GET  /api/announcements      — የደህንነት ማስታወቂያዎች
POST /api/incidents/anonymous— ስም-አልባ ሪፖርት
POST /api/auth/register      — አዲስ ምዝገባ
POST /api/auth/forgot-password / reset-password — ፓስወርድ ዳግም ማስጀመሪያ
```

### 3.2 ለ ADMIN ብቻ

```
/api/admin/**  — ሁሉም የአስተዳዳሪ ዳሽቦርድ፣ ተጠቃሚ ማናጀመንት፣ Excel export
```

Spring Security `hasRole("ADMIN")` ቼኩ ስለሚሠራ፣ OFFICER ወይም USER ቢሞክሩ **403 Forbidden** ይቀበላሉ።

### 3.3 ሌሎች ሁሉ — ቢያንስ ግቤት ያስፈልጋሉ

```
/api/**  (ያልዘረዘሩት ሁሉ) — .anyRequest().authenticated()
```

---

## 4. ዘዴ ደረጃ ቁጥጥር (Method-Level Authorization) — `AccessPolicy.java`

URL ቁጥጥር ቢያልፍ ውስጣዊ ቼኮች አሉ። `AccessPolicy` ሁሉም ሰርቪሶች የሚጠቀሙበት ማዕከላዊ ደህንነት ቤተ-ሙከራ ነው።

| ዘዴ | ምን ያረጋግጣል |
|---|---|
| `isAdmin(user)` | ADMIN ሚና አለ ወይ? |
| `isStaff(user)` | ADMIN ወይም OFFICER ሚና አለ ወይ? |
| `requireAdmin(user, msg)` | ADMIN ካልሆነ **403** ይወረውራል |
| `requireStaff(user, msg)` | Staff ካልሆነ **403** ይወረውራል |
| `canViewIncident(viewer, incident)` | ተጠቃሚ ጉዳዩን ማየት ይፈቀድለታል ወይ? |
| `requireVisibleIncident(viewer, incident)` | ያልፈቀደ ከሆነ **404 Not Found** ይወረውራል (ሕልውናውን ለማስቀበር) |

### `canViewIncident` ሕጎች

```
ADMIN   → ሁሉንም ጉዳዮች ያያል
USER    → የራሱ ሪፖርቶችን ብቻ (ስም-አልባ ያልሆነ፣ ሪፖርተሩ ራሱ ሲሆን)
OFFICER → ለእሱ የተመደቡ ጉዳዮችን ብቻ
```

ፈቃድ ሲቀር **404** ይወረወራል — 403 ሳይሆን — ምክንያቱም 403 "ጉዳዩ አለ ግን ማየት አትችልም" ይናገራል፤ 404 ደግሞ ሕልውናውን ሙሉ ለሙሉ ይደብቃል።

---

## 5. ስሜ-አልባ ሪፖርት ደህንነት (Anonymous Reporting)

```
POST /api/incidents/anonymous
```

ሎጂን ሳይፈለግ ሪፖርት ማቅረብ ይቻላል። ሆኖም ሁለት ቁጥጥሮች አሉ።

1. **Rate Limit** — ከአንድ IP አድራሻ ከ 10 ሪፖርቶች ውጭ ሊሄዱ አይችሉም በ 15 ደቂቃ ውስጥ። ቢያልፉ **429 Too Many Requests** ይቀበላሉ።
2. **Object-level isolation** — የቀረበ ሪፖርት ስሙ-አልባ ስለሆነ ወደ ማናቸውም ተጠቃሚ አካውንት አይያያዝም። `canViewIncident` ቼኩ ስለሚሠራ ሌሎች ሊያዩት አይችሉም።

---

## 6. ብሩት ፎርስ ቁጥጥር (Brute-Force Protection) — `LoginRateLimiter.java`

ፓስወርድ ሲሞክሩ ሲስተሙ ሁለት መስፈርቶች ይቆጣጠራሉ።

| ልኬት | ወሰን | ቁጥጥር |
|---|---|---|
| `IP + Email` | 5 ሙከራ / 15 ደቂቃ | ሒሳብ ደረጃ ቁጥጥር |
| `IP ብቻ` | 15 ሙከራ / 15 ደቂቃ | Credential stuffing መከላከያ |

ወሰኑ ሲደርስ **429 Too Many Requests** + `Retry-After` header ይወጣሉ። ስኬታማ ሎጊን ሲሆን የ IP+Email ቆጠራ ወዲያው ይጸዳል።

---

## 7. CSRF ጥበቃ

**CSRF (Cross-Site Request Forgery)** — ያልፈቀዱ ፔጆች ተጠቃሚ ሳያውቅ ሲስተሙ ላይ ትዕዛዝ ሊልኩ ከሚሞክሩበት ጥቃት ጥበቃ ነው።

ሲስተሙ **SPA (Single Page Application) CSRF ሞዴል** ይጠቀማል።

1. `GET /api/auth/csrf` ሲጠሩ ሲስተሙ **`XSRF-TOKEN`** cookie ይልካል።
2. ብሮውዘሩ ፎርም ሲልክ፣ ያ token **`X-XSRF-TOKEN`** header ውስጥ ተካቶ ይሄዳል።
3. ሲስተሙ ሁለቱን ያወዳድራቸዋል — ካልተመሳሰሉ ጥያቄው ይቀርላል።

ሌላ ፔጅ (ሌላ origin) ያ cookie ማንበብ ስለማይችሉ ጥቃቱ አይሰራም።

---

## 8. Session ቁጥጥር — `ActiveAccountFilter.java`

ሎጊን ተደርጎ session ሲኖር፣ **ፊሪኩዌስት ሁሉ** ሶስት ቼኮች ያልፋሉ።

```
1. ተጠቃሚው አሁን ደረጃ active ነው ወይ?
2. ሚናው (role) session ሲፈጠር ከነበረው ጋር ተመሳሳይ ነው ወይ?
3. session version ቀይሯል ወይ? (ፓስወርድ/ሚና ለውጥ)
```

ማናቸውም ቼኩ ቢወድቅ:
- Session ወዲያው ይሰረዛል
- **401 Unauthorized** ይወጣል
- ተጠቃሚ ዳግም ሎጊን እንዲያደርግ ይጠየቃል

ይህ ዘዴ **Admin ተጠቃሚ ሲያቦዝናቸው** ወይም **ሚናቸው ሲቀያየር** ያ ሰው ዳግም ሳይሎጊን ወደ ሲስተሙ ሊቀጥሉ አይችሉም።

---

## 9. Google OAuth2 ደህንነት — `GoogleOAuth2UserService.java`

Google ሒሳብ ሲጠቀሙ አምስት ቁልፍ ሕጎች አሉ።

| ሕግ | ምክንያት |
|---|---|
| **Email ብቻ ሲስቱ አካውንት አያያይዝም** | Email hijacking attack ይከላከላል |
| **Google `sub` (subject) ብቻ ያረጋግጣል** | Stable፣ immutable identifier ስለሆነ |
| **OFFICER / ADMIN ሒሳቦች አይያያዙም** | Staff ሒሳቦች ፓስወርድ ያስፈልጋቸዋል |
| **አዲስ Google ሒሳቦች ሁልጊዜ `USER` ሆነው ይፈጠራሉ** | Privilege escalation ይከለክላል |
| **Email ያልተረጋገጠ Google ሒሳብ ይከለከላሉ** | Unverified email attack ይከለክላሉ |

**አካውንት linking ሒደት:**
```
1. Google ሒሳብ ሲሞክሩ email ያለ LOCAL ሒሳብ ቢኖር
2. ሲስተሙ "Pending Link" session ውስጥ ያስቀምጣል (5 ደቂቃ ብቻ)
3. ተጠቃሚ ፓስወርዱን ሲጠቀም ownership ያረጋግጣሉ
4. ሲስተሙ Google sub-ን ወደ ሒሳቡ ያያይዛል
```

---

## 10. ፓስወርድ ደህንነት

ፓስወርዶች ዳታቤዙ ውስጥ **bcrypt** hash ሆነው ይቀመጣሉ — plain text አይደለም። bcrypt:
- Salt auto-generate ያደርጋል
- Brute-force ዘዴ ቀስ የሚያደርግ ውስብስብ computation ያስፈልጋል
- Hash ቢሰረቅ original ፓስወርዱ ማወቅ አይቻልም

---

## 11. CORS ቁጥጥር

ሲስተሙ `/api/**` ወደ ጥቃቅን allowed origins ብቻ ምላሽ ይሰጣል (default: `localhost:5173`, `localhost:3000`)። ሌሎች domains ብሮውዘሩ ስለሚከለከሉ API-ን cross-site ሊጠቀሙ አይችሉም።

Production ላይ `ucsirs.cors.allowed-origins` environment variable ትክክለኛ domain ሊሞላ ይገባዋል።

---

## 12. ምስጢር ዳሽቦርድ — ማጠቃለያ ሠንጠረዥ

| ደህንነት ዘዴ | ምን ይጠብቃል | የት |
|---|---|---|
| URL Authorization | ያልፈቀዱ endpoint ድረስ | `SecurityConfig.java` |
| Method Authorization | Object ደረጃ ፈቃድ | `AccessPolicy.java` |
| Rate Limiting (Login) | Brute-force ፓስወርድ ሙከራ | `LoginRateLimiter.java` |
| Rate Limiting (Anon) | Anonymous report spam | `SecurityConfig.java` |
| CSRF Protection | Cross-site form attack | `SecurityConfig.java` |
| Session Invalidation | ሩቅ session control | `ActiveAccountFilter.java` |
| Google Link Rules | Account hijacking | `GoogleOAuth2UserService.java` |
| bcrypt hashing | ፓስወርድ ሰርቆ መጠቀም | `SecurityConfig.java` |
| Object-level 404 | ሕልውና መደበቅ | `AccessPolicy.java` |
| CORS restriction | Cross-site API abuse | `SecurityConfig.java` |

---

*ሰነዱ የሲስተሙን ዋና ደህንነት ዘዴዎች ያስረዳል ብቻ — ኮድ ምንም ቀይሯቸው የለም።*
