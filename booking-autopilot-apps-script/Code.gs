/**
 * Демо: заявки сами в таблицу, календарь и подтверждение клиенту.
 * Работает в Google Sheets, привязанной к Google Form.
 *
 * Поля формы (названия вопросов должны совпадать):
 *   Name, Email, Phone, Service, Date, Time, Address, Notes
 * Date: вопрос типа «Дата», Time: вопрос типа «Время».
 */

// ===== Настройки =====
const CONFIG = {
  BUSINESS_NAME: 'Demo Cleaning Co.',      // имя бизнеса в письмах
  OWNER_EMAIL: '',                          // пусто = почта владельца таблицы
  CALENDAR_ID: 'primary',                   // календарь, куда ставить заявки
  DURATION_MIN: 120,                        // длительность записи по умолчанию
  DIGEST_HOUR: 7,                           // во сколько слать список на день
  TIMEZONE: 'America/Toronto'
};

/** Один раз запустить вручную: ставит триггеры. */
function setup() {
  const ss = SpreadsheetApp.getActive();
  ScriptApp.getProjectTriggers().forEach(t => ScriptApp.deleteTrigger(t));
  ScriptApp.newTrigger('onFormSubmit').forSpreadsheet(ss).onFormSubmit().create();
  ScriptApp.newTrigger('sendDailyDigest').timeBased()
    .everyDays(1).atHour(CONFIG.DIGEST_HOUR).inTimezone(CONFIG.TIMEZONE).create();
  ensureStatusColumn_();
  toast_('Готово: триггеры поставлены.');
}

/** Срабатывает на каждую новую заявку. */
function onFormSubmit(e) {
  const v = normalize_(e.namedValues);
  const start = parseStart_(v.Date, v.Time);
  const end = new Date(start.getTime() + CONFIG.DURATION_MIN * 60000);

  // 1. Календарь
  const cal = CalendarApp.getCalendarById(CONFIG.CALENDAR_ID) || CalendarApp.getDefaultCalendar();
  const ev = cal.createEvent(
    `${v.Service || 'Booking'}: ${v.Name}`,
    start, end,
    { location: v.Address || '', description: describe_(v) }
  );

  // 2. Подтверждение клиенту
  if (v.Email) {
    MailApp.sendEmail({
      to: v.Email,
      subject: `${CONFIG.BUSINESS_NAME}: we got your request`,
      body:
        `Hi ${v.Name},\n\n` +
        `Thanks for your request. Here is what we have:\n\n` +
        `Service: ${v.Service}\nDate: ${fmt_(start)}\nAddress: ${v.Address}\n\n` +
        `We'll confirm shortly. Just reply to this email if anything changes.\n\n` +
        `${CONFIG.BUSINESS_NAME}`
    });
  }

  // 3. Уведомление владельцу
  MailApp.sendEmail({
    to: ownerEmail_(),
    subject: `New request: ${v.Service} on ${fmt_(start)}`,
    body: describe_(v) + `\n\nAdded to calendar.`
  });

  // 4. Статус в таблице
  const sheet = e.range.getSheet();
  const col = ensureStatusColumn_();
  sheet.getRange(e.range.getRow(), col).setValue('New (calendar + email sent)');
  sheet.getRange(e.range.getRow(), col + 1).setValue(ev.getId());
}

/** Каждое утро: список заявок на сегодня владельцу. */
function sendDailyDigest() {
  const cal = CalendarApp.getCalendarById(CONFIG.CALENDAR_ID) || CalendarApp.getDefaultCalendar();
  const now = new Date();
  const from = new Date(now.getFullYear(), now.getMonth(), now.getDate());
  const to = new Date(from.getTime() + 24 * 3600 * 1000);
  const events = cal.getEvents(from, to).filter(ev => ev.getDescription().indexOf('[booking]') !== -1);
  const lines = events.map(ev =>
    `${Utilities.formatDate(ev.getStartTime(), CONFIG.TIMEZONE, 'HH:mm')}  ${ev.getTitle()}  ${ev.getLocation()}`);
  MailApp.sendEmail({
    to: ownerEmail_(),
    subject: `Today: ${events.length} booking(s)`,
    body: lines.length ? lines.join('\n') : 'No bookings today.'
  });
}

// ===== Вспомогательное =====
function normalize_(nv) {
  const out = {};
  ['Name', 'Email', 'Phone', 'Service', 'Date', 'Time', 'Address', 'Notes'].forEach(k => {
    out[k] = (nv[k] && nv[k][0] ? String(nv[k][0]).trim() : '');
  });
  return out;
}

function parseStart_(dateStr, timeStr) {
  // Google Forms отдаёт дату как M/D/YYYY или YYYY-MM-DD, время как HH:MM[:SS] [AM/PM]
  let y, m, d;
  if (/^\d{4}-\d{2}-\d{2}/.test(dateStr)) {
    [y, m, d] = dateStr.slice(0, 10).split('-').map(Number);
  } else {
    const p = dateStr.split(/[\/.]/).map(Number);
    [m, d, y] = p;
  }
  let hh = 9, mm = 0;
  const t = (timeStr || '').match(/(\d{1,2}):(\d{2})(?::\d{2})?\s*(AM|PM)?/i);
  if (t) {
    hh = Number(t[1]); mm = Number(t[2]);
    if (t[3]) { const pm = t[3].toUpperCase() === 'PM'; if (pm && hh < 12) hh += 12; if (!pm && hh === 12) hh = 0; }
  }
  return new Date(y, m - 1, d, hh, mm);
}

function describe_(v) {
  return `[booking]\nName: ${v.Name}\nPhone: ${v.Phone}\nEmail: ${v.Email}\n` +
         `Service: ${v.Service}\nAddress: ${v.Address}\nNotes: ${v.Notes}`;
}

function fmt_(d) { return Utilities.formatDate(d, CONFIG.TIMEZONE, 'EEE, MMM d, h:mm a'); }

function ownerEmail_() { return CONFIG.OWNER_EMAIL || Session.getEffectiveUser().getEmail(); }

function ensureStatusColumn_() {
  const sheet = SpreadsheetApp.getActive().getSheets()[0];
  const lastCol = Math.max(sheet.getLastColumn(), 1);
  const headers = sheet.getRange(1, 1, 1, lastCol).getValues()[0];
  let idx = headers.indexOf('Status');
  if (idx === -1) {
    idx = lastCol;
    sheet.getRange(1, idx + 1).setValue('Status');
    sheet.getRange(1, idx + 2).setValue('Calendar event');
  }
  return idx + 1;
}

function toast_(msg) { try { SpreadsheetApp.getActive().toast(msg); } catch (e) {} }
