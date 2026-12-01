// Azkar Band for iPhone + HUAWEI Band (runs in the free "Scriptable" app).
//
// Uses your iPhone's location to work out prayer times (offline), then
// schedules iPhone notifications for the next 2 days:
//   - a reminder before each prayer, and the prayer time itself + the next prayer
//   - أذكار الصباح after Fajr and أذكار المساء after Asr
// Huawei Health copies iPhone notifications to the band.
// Run it once a day (Shortcuts automation) so the times follow you when you travel.
//
// ---------- Settings (change and save) ----------
const SETTINGS = {
  method: "auto",          // "auto" = by country, or: umm_al_qura, mwl, egypt, karachi, isna,
                           // dubai, kuwait, qatar, gulf, turkey, jakim, kemenag, france
  hanafiAsr: false,        // true for Hanafi Asr
  prayerAlerts: true,      // notification at each prayer time
  remindBefore: 10,        // minutes before each prayer, 0 = off
  azkarAlerts: true,
  sabahOffset: 15,         // morning azkar: minutes after Fajr
  masaOffset: 15,          // evening azkar: minutes after Asr
  chunkChars: 180,         // max characters per band message (the band cuts longer text)
  pace: 1,                 // time between azkar messages: 1 = normal, 1.5 = slower, 0.7 = faster
  azkarUrl: "https://raw.githubusercontent.com/7ussain34-lab/azkar/main/azkar.json",
};
// -----------------------------------------------

const PRAYERS = ["الفجر", "الظهر", "العصر", "المغرب", "العشاء"];
const THREAD = "azkarband";

// ---------- Prayer-time calculation (PrayTimes.org algorithm) ----------
const METHODS = {
  umm_al_qura: { name: "Umm al-Qura, Makkah", fajr: 18.5, ishaMin: 90 },
  mwl: { name: "Muslim World League", fajr: 18, isha: 17 },
  egypt: { name: "Egyptian General Authority", fajr: 19.5, isha: 17.5 },
  karachi: { name: "Karachi", fajr: 18, isha: 18 },
  isna: { name: "ISNA (North America)", fajr: 15, isha: 15 },
  dubai: { name: "Dubai (UAE)", fajr: 18.2, isha: 18.2 },
  kuwait: { name: "Kuwait", fajr: 18, isha: 17.5 },
  qatar: { name: "Qatar", fajr: 18, ishaMin: 90 },
  gulf: { name: "Gulf Region", fajr: 19.5, ishaMin: 90 },
  turkey: { name: "Diyanet, Turkey", fajr: 18, isha: 17 },
  jakim: { name: "JAKIM, Malaysia", fajr: 20, isha: 18 },
  kemenag: { name: "Kemenag, Indonesia", fajr: 20, isha: 18 },
  france: { name: "UOIF, France", fajr: 12, isha: 12 },
};

function methodForCountry(cc) {
  const m = {
    SA: "umm_al_qura", YE: "umm_al_qura", AE: "dubai", KW: "kuwait", QA: "qatar",
    BH: "gulf", OM: "gulf", EG: "egypt", SD: "egypt", LY: "egypt", SY: "egypt",
    LB: "egypt", IQ: "egypt", JO: "egypt", PS: "egypt", PK: "karachi", IN: "karachi",
    BD: "karachi", AF: "karachi", US: "isna", CA: "isna", TR: "turkey", MY: "jakim",
    SG: "jakim", BN: "jakim", ID: "kemenag", FR: "france",
  };
  return m[(cc || "").toUpperCase()] || "mwl";
}

const rad = (d) => (d * Math.PI) / 180, deg = (r) => (r * 180) / Math.PI;
const dsin = (d) => Math.sin(rad(d)), dcos = (d) => Math.cos(rad(d)), dtan = (d) => Math.tan(rad(d));
const fix = (a, b) => { const r = a - b * Math.floor(a / b); return r < 0 ? r + b : r; };
const fixAngle = (a) => fix(a, 360), fixHour = (a) => fix(a, 24);

function julian(y, m, d) {
  if (m <= 2) { y -= 1; m += 12; }
  const A = Math.floor(y / 100), B = 2 - A + Math.floor(A / 4);
  return Math.floor(365.25 * (y + 4716)) + Math.floor(30.6001 * (m + 1)) + d + B - 1524.5;
}

/** Returns minutes after local midnight: [fajr, sunrise, dhuhr, asr, maghrib, isha]. */
function computeTimes(y, mo, d, lat, lng, tz, method, hanafi, ramadan) {
  const jDate = julian(y, mo, d) - lng / (15 * 24);
  const sunPos = (jd) => {
    const D = jd - 2451545.0;
    const g = fixAngle(357.529 + 0.98560028 * D);
    const q = fixAngle(280.459 + 0.98564736 * D);
    const L = fixAngle(q + 1.915 * dsin(g) + 0.020 * dsin(2 * g));
    const e = 23.439 - 0.00000036 * D;
    const RA = deg(Math.atan2(dcos(e) * dsin(L), dcos(L))) / 15;
    return { decl: deg(Math.asin(dsin(e) * dsin(L))), eqt: q / 15 - fixHour(RA) };
  };
  const midDay = (t) => fixHour(12 - sunPos(jDate + t).eqt);
  const sunAngleTime = (angle, t, ccw) => {
    const decl = sunPos(jDate + t).decl;
    const h = deg(Math.acos((-dsin(angle) - dsin(decl) * dsin(lat)) / (dcos(decl) * dcos(lat)))) / 15;
    return midDay(t) + (ccw ? -h : h);
  };
  const asrTime = (factor, t) => {
    const decl = sunPos(jDate + t).decl;
    return sunAngleTime(-deg(Math.atan(1 / (factor + dtan(Math.abs(lat - decl))))), t);
  };
  const shift = tz - lng / 15;
  let fajr = sunAngleTime(method.fajr, 5 / 24, true) + shift;
  const sunrise = sunAngleTime(0.833, 6 / 24, true) + shift;
  const dhuhr = midDay(12 / 24) + shift;
  const asr = asrTime(hanafi ? 2 : 1, 13 / 24) + shift;
  const sunset = sunAngleTime(0.833, 18 / 24) + shift;
  let isha = method.isha != null ? sunAngleTime(method.isha, 18 / 24) + shift : NaN;

  const night = fixHour(sunrise - sunset);   // high latitudes: angle-based rule
  if (!isNaN(night)) {
    const fp = (method.fajr / 60) * night;
    if (isNaN(fajr) || fixHour(sunrise - fajr) > fp) fajr = sunrise - fp;
    if (method.isha != null) {
      const ip = (method.isha / 60) * night;
      if (isNaN(isha) || fixHour(isha - sunset) > ip) isha = sunset + ip;
    }
  }
  const maghrib = sunset;
  if (method.ishaMin != null) isha = maghrib + ((ramadan && method.fajr === 18.5) ? 120 : method.ishaMin) / 60;
  return [fajr, sunrise, dhuhr, asr, maghrib, isha].map((h) => (isNaN(h) ? null : Math.floor(h * 60 + 0.5)));
}

function isRamadan(date) {
  try {
    const m = new Intl.DateTimeFormat("en-u-ca-islamic-umalqura", { month: "numeric" }).format(date);
    return parseInt(m, 10) === 9;
  } catch (e) { return false; }
}

function hijri(date) {
  try {
    return new Intl.DateTimeFormat("ar-SA-u-ca-islamic-umalqura-nu-latn",
      { day: "numeric", month: "long", year: "numeric" }).format(date);
  } catch (e) { return ""; }
}

/** Prayer times for a calendar day as Date objects: {prayers:[5 Dates], sunrise}. */
function dayTimes(loc, day, settings) {
  const id = settings.method === "auto" ? methodForCountry(loc.cc) : settings.method;
  const method = METHODS[id] || METHODS.mwl;
  const noon = new Date(day.getFullYear(), day.getMonth(), day.getDate(), 12);
  const tz = -noon.getTimezoneOffset() / 60;
  const mins = computeTimes(day.getFullYear(), day.getMonth() + 1, day.getDate(),
    loc.lat, loc.lng, tz, method, settings.hanafiAsr, isRamadan(noon));
  const midnight = new Date(day.getFullYear(), day.getMonth(), day.getDate());
  const at = (m) => (m == null ? null : new Date(midnight.getTime() + m * 60000));
  const all = mins.map(at);
  return { prayers: [all[0], all[2], all[3], all[4], all[5]], sunrise: all[1], methodName: method.name };
}

const addDays = (d, n) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n);
const hm = (d) => (d ? `${String(d.getHours()).padStart(2, "0")}:${String(d.getMinutes()).padStart(2, "0")}` : "--:--");
function until(from, to) {
  const m = Math.max(0, Math.round((to - from) / 60000));
  return m >= 60 ? `${Math.floor(m / 60)} س ${m % 60} د` : `${m} د`;
}

function nextPrayer(loc, now, settings) {
  for (let k = 0; k < 2; k++) {
    const t = dayTimes(loc, addDays(now, k), settings);
    for (let i = 0; i < 5; i++) if (t.prayers[i] && t.prayers[i] > now) return { i, at: t.prayers[i] };
  }
  return null;
}

function todayText(loc, now, settings) {
  const t = dayTimes(loc, now, settings);
  const lines = [hijri(now)];
  t.prayers.forEach((p, i) => {
    lines.push(`${PRAYERS[i]} ${hm(p)}`);
    if (i === 0) lines.push(`الشروق ${hm(t.sunrise)}`);
  });
  const n = nextPrayer(loc, now, settings);
  if (n) lines.push(`الصلاة القادمة: ${PRAYERS[n.i]} ${hm(n.at)} (بعد ${until(now, n.at)})`);
  return lines.join("\n");
}

// ---------- Azkar ----------
function timesAr(c) {
  if (c === 1) return "مرة واحدة";
  if (c === 2) return "مرتان";
  if (c >= 3 && c <= 10) return `${c} مرات`;
  return `${c} مرة`;
}

/** Splits long text into about-equal pieces of at most maxChars, at word boundaries. */
function splitText(text, maxChars) {
  const words = text.split(/(?<=\s)/);
  const count = Math.ceil(text.length / Math.max(40, maxChars - 20));
  const target = Math.ceil(text.length / count);
  const pieces = [];
  let cur = "";
  for (const w of words) {
    if (cur && (cur.length + w.length > maxChars || (cur.length + w.length > target && pieces.length < count - 1))) {
      pieces.push(cur.trim()); cur = "";
    }
    cur += w;
  }
  if (cur.trim()) pieces.push(cur.trim());
  return pieces;
}

/**
 * Azkar as short band messages: {text, repeats}. Each dhikr keeps its number;
 * a long one is split into "(1/3)" pieces; short ones are joined to save messages.
 */
function azkarParts(items, session, maxChars) {
  const blocks = [];
  let num = 0;
  for (const it of items) {
    if (it.only && it.only !== session) continue;
    const text = it.text || it[session];
    if (!text) continue;
    num++;
    const head = `${num}. ` + (it.title ? `${it.title}\n` : "");
    const tail = `\n🔁 ${timesAr(it.count || 1)}`;
    const whole = head + text + tail;
    if (whole.length <= maxChars) { blocks.push({ text: whole, repeats: it.count || 1, join: true }); continue; }
    const pieces = splitText(text, maxChars - head.length - tail.length - 8);
    pieces.forEach((pc, i) => blocks.push({
      text: `${head}(${i + 1}/${pieces.length}) ${pc}` + (i === pieces.length - 1 ? tail : " …"),
      repeats: i === pieces.length - 1 ? it.count || 1 : 1, join: false,
    }));
  }
  const parts = [];
  for (const b of blocks) {
    const last = parts[parts.length - 1];
    if (last && last.join && b.join && last.text.length + 2 + b.text.length <= maxChars) {
      last.text += `\n\n${b.text}`; last.repeats += b.repeats;
    } else parts.push({ ...b });
  }
  return parts;
}

/** Seconds to read a part before the next one comes (longer text and more repeats = more time). */
function readSeconds(part, pace) {
  const s = (part.text.length * 0.3 + (part.repeats - 1) * 2) * pace;
  return Math.round(Math.min(300, Math.max(20, s)));
}

/**
 * The azkar as notifications, in reading order: part 1 first, then each next
 * part when you have had time to read the one before.
 */
function azkarMessages(items, session, place, date, maxChars, pace) {
  const label = session === "sabah" ? "☀️ أذكار الصباح" : "🌇 أذكار المساء";
  const parts = azkarParts(items, session, maxChars);
  const n = parts.length;
  let offset = 0;
  return parts.map((p, k) => {
    const m = {
      title: `${label} ${k + 1}/${n}`,
      body: p.text + (k === n - 1 ? "\n✅ تقبل الله منا ومنكم 🤲" : ""),
      offsetSec: offset,
    };
    offset += readSeconds(p, pace);
    return m;
  });
}

/** Everything to schedule from now through the next 2 days (iOS keeps at most 64). */
function plan(loc, now, settings, items) {
  const out = [];
  const place = loc.city || `${loc.lat.toFixed(3)}, ${loc.lng.toFixed(3)}`;
  for (let k = 0; k < 3; k++) {
    const day = addDays(now, k);
    const t = dayTimes(loc, day, settings);
    t.prayers.forEach((p, i) => {
      if (!p) return;
      if (settings.prayerAlerts) {
        const after = new Date(p.getTime() + 60000);
        const n = nextPrayer(loc, after, settings);
        out.push({ at: p, title: `🕌 حان الآن وقت صلاة ${PRAYERS[i]}`, sound: true,
          body: `${PRAYERS[i]} ${hm(p)} · ${place}` + (n ? `\nالصلاة القادمة: ${PRAYERS[n.i]} ${hm(n.at)} (بعد ${until(p, n.at)})` : "") });
        if (settings.remindBefore > 0) {
          out.push({ at: new Date(p.getTime() - settings.remindBefore * 60000), sound: true,
            title: `⏳ ${PRAYERS[i]} بعد ${settings.remindBefore} د`,
            body: `صلاة ${PRAYERS[i]} الساعة ${hm(p)} · ${place}` });
        }
      }
    });
    if (settings.azkarAlerts && items) {
      for (const [session, base, off] of [["sabah", t.prayers[0], settings.sabahOffset], ["masa", t.prayers[2], settings.masaOffset]]) {
        if (!base) continue;
        const start = base.getTime() + off * 60000;
        for (const m of azkarMessages(items, session, place, day, settings.chunkChars, settings.pace)) {
          out.push({ at: new Date(start + m.offsetSec * 1000), title: m.title, body: m.body, sound: true, azkar: true });
        }
      }
    }
  }
  // iOS keeps at most 64 alerts: everything in the next 24 hours first, then later prayer alerts, then later azkar.
  const future = out.filter((e) => e.at > now).sort((a, b) => a.at - b.at);
  const dayEnd = now.getTime() + 24 * 3600 * 1000;
  const soon = future.filter((e) => e.at.getTime() <= dayEnd);
  const later = future.filter((e) => e.at.getTime() > dayEnd);
  const picked = [...soon, ...later.filter((e) => !e.azkar), ...later.filter((e) => e.azkar)].slice(0, 63);
  return picked.sort((a, b) => a.at - b.at);
}

// ---------- Scriptable glue ----------
let STEP = "start";

/** Country and city from the iPhone's time zone (no contacts or internet needed). */
function placeFromTimeZone() {
  let tz = "";
  try { tz = Intl.DateTimeFormat().resolvedOptions().timeZone || ""; } catch (e) {}
  const map = {
    "Asia/Riyadh": "SA", "Asia/Aden": "YE", "Asia/Dubai": "AE", "Asia/Kuwait": "KW",
    "Asia/Qatar": "QA", "Asia/Bahrain": "BH", "Asia/Muscat": "OM", "Africa/Cairo": "EG",
    "Africa/Khartoum": "SD", "Africa/Tripoli": "LY", "Asia/Damascus": "SY", "Asia/Beirut": "LB",
    "Asia/Baghdad": "IQ", "Asia/Amman": "JO", "Asia/Gaza": "PS", "Asia/Hebron": "PS",
    "Asia/Karachi": "PK", "Asia/Kolkata": "IN", "Asia/Calcutta": "IN", "Asia/Dhaka": "BD",
    "Asia/Kabul": "AF", "Europe/Istanbul": "TR", "Asia/Kuala_Lumpur": "MY", "Asia/Singapore": "SG",
    "Asia/Brunei": "BN", "Asia/Jakarta": "ID", "Europe/Paris": "FR",
  };
  let cc = map[tz] || "";
  if (!cc && tz.startsWith("America/")) cc = "US";
  const city = tz.includes("/") ? tz.split("/").pop().replace(/_/g, " ") : "";
  return { cc, city };
}
async function main() {
  const fm = FileManager.local();
  const dir = fm.documentsDirectory();
  const locFile = fm.joinPath(dir, "azkarband-place.json");
  const azkarFile = fm.joinPath(dir, "azkarband-azkar.json");
  const now = new Date();

  STEP = "location";
  // Location: fresh when possible, else the last saved one.
  let loc = fm.fileExists(locFile) ? JSON.parse(fm.readString(locFile)) : null;
  if (!config.runsInWidget) {
    try {
      Location.setAccuracyToThreeKilometers();
      const c = await Location.current();
      const moved = !loc || Math.abs(loc.lat - c.latitude) > 0.03 || Math.abs(loc.lng - c.longitude) > 0.03;
      if (moved || !loc.city) loc = { lat: c.latitude, lng: c.longitude, ...placeFromTimeZone() };
      fm.writeString(locFile, JSON.stringify(loc));
    } catch (e) { /* no location permission or no fix: keep the saved one */ }
  }
  if (!loc) {
    if (config.runsInWidget) { const w = new ListWidget(); w.addText("Open Azkar Band once in Scriptable"); Script.setWidget(w); }
    else { const a = new Alert(); a.title = "Location needed"; a.message = "Allow Scriptable to use your location (Settings → Scriptable → Location → While Using), then run again."; a.addAction("OK"); await a.present(); }
    return Script.complete();
  }

  if (config.runsInWidget) { Script.setWidget(widget(loc, now)); return Script.complete(); }

  STEP = "download azkar";
  // Azkar text: download the latest, fall back to the saved copy.
  let items = null;
  try {
    const j = await new Request(SETTINGS.azkarUrl).loadJSON();
    if (j && j.items) { items = j.items; fm.writeString(azkarFile, JSON.stringify(j)); }
  } catch (e) {}
  if (!items && fm.fileExists(azkarFile)) items = JSON.parse(fm.readString(azkarFile)).items;

  STEP = "notifications";
  // Replace this script's pending notifications with a fresh schedule.
  STEP = "notifications (clear old)";
  try {
    const pending = await Notification.allPending();
    const ours = pending.filter((n) => n.threadIdentifier === THREAD).map((n) => n.identifier);
    if (ours.length) await Notification.removePending(ours);
  } catch (e) {
    console.log(`Could not read pending notifications: ${e}`);
  }
  STEP = "notifications (schedule)";
  const events = plan(loc, now, SETTINGS, items);
  try {
    for (let k = 0; k < events.length; k++) await notify(events[k], `${THREAD}-${k}`);
  } catch (e) {
    const a = new Alert();
    a.title = "Turn on notifications for Scriptable";
    a.message = `${e}\n\niPhone Settings → Apps → Scriptable → Notifications → Allow Notifications.\nIf it is already on, also turn on Settings → Apps → Scriptable → Contacts (Scriptable sometimes reports a missing permission as "contacts"). Then run this again.`;
    a.addAction("OK");
    await a.present();
    return Script.complete();
  }

  STEP = "menu";
  if (config.runsFromHomeScreen || config.runsInApp) await menu(loc, now, items, events);
  else Script.setShortcutOutput(`Scheduled ${events.length} alerts for ${loc.city || "your location"}`);
  Script.complete();
}

let SIMPLE_NOTIFY = false;  // fallback if Scriptable rejects identifiers / silent sound

async function notify(e, id) {
  if (!SIMPLE_NOTIFY) {
    try {
      const n = new Notification();
      n.identifier = id;
      n.threadIdentifier = THREAD;
      n.title = e.title;
      n.body = e.body;
      if (!e.sound) n.sound = null;
      n.setTriggerDate(e.at);
      await n.schedule();
      return;
    } catch (err) {
      console.log(`Full notification failed (${err}); using simple notifications.`);
      SIMPLE_NOTIFY = true;
    }
  }
  const n = new Notification();
  n.title = e.title;
  n.body = e.body;
  n.setTriggerDate(e.at);
  await n.schedule();
}

async function menu(loc, now, items, events) {
  const place = loc.city || "your location";
  const a = new Alert();
  a.title = `🕌 ${place}`;
  a.message = todayText(loc, now, SETTINGS) +
    `\n\n✅ ${events.length} alerts scheduled for your band.` +
    (items ? "" : "\n⚠️ Azkar text could not be downloaded yet.");
  a.addAction("Send today's times to band");
  a.addAction("أذكار الصباح now");
  a.addAction("أذكار المساء now");
  a.addCancelAction("Done");
  const pick = await a.present();
  const soon = new Date(Date.now() + 5000);
  if (pick === 0) {
    await notify({ at: soon, title: `🕌 مواقيت اليوم · ${place}`, body: todayText(loc, now, SETTINGS), sound: true }, "azkarband-now");
  } else if ((pick === 1 || pick === 2) && items) {
    const ms = azkarMessages(items, pick === 1 ? "sabah" : "masa", place, now, SETTINGS.chunkChars, SETTINGS.pace);
    for (const m of ms) await notify({ at: new Date(soon.getTime() + m.offsetSec * 1000), title: m.title, body: m.body, sound: true }, `azkarband-now-${m.title}`);
  } else return;
  const b = new Alert();
  b.title = "Sending in 5 seconds";
  b.message = pick === 0 ? "Lock your iPhone now; it will show on your band."
    : `Lock your iPhone now. Part 1 comes in 5 seconds, then the next ones one by one.`;
  b.addAction("OK");
  await b.present();
}

function widget(loc, now) {
  const w = new ListWidget();
  w.backgroundColor = new Color("#0F6E56");
  const n = nextPrayer(loc, now, SETTINGS);
  const t = dayTimes(loc, now, SETTINGS);
  const head = w.addText(n ? `${PRAYERS[n.i]} ${hm(n.at)}` : "");
  head.font = Font.boldSystemFont(20); head.textColor = Color.white();
  if (n) { const s = w.addText(`بعد ${until(now, n.at)}`); s.font = Font.systemFont(13); s.textColor = Color.white(); }
  w.addSpacer(6);
  t.prayers.forEach((p, i) => {
    const l = w.addText(`${PRAYERS[i]}  ${hm(p)}`);
    l.font = Font.systemFont(11); l.textColor = new Color("#ffffff", n && n.i === i ? 1 : 0.75);
  });
  w.refreshAfterDate = new Date(now.getTime() + 5 * 60000);
  return w;
}

if (typeof module !== "undefined" && typeof Script === "undefined") {
  module.exports = { computeTimes, METHODS, dayTimes, plan, todayText, azkarMessages };
} else {
  try {
    await main();
  } catch (err) {
    console.error(`Step "${STEP}": ${err}`);
    if (!config.runsInWidget) {
      const a = new Alert();
      a.title = `Azkar Band error (step: ${STEP})`;
      a.message = String(err && err.stack ? `${err}\n${err.stack}` : err);
      a.addAction("OK");
      await a.present();
    }
    Script.complete();
  }
}

// ---- end of script (if you copied it, this line should be the last one) ----
