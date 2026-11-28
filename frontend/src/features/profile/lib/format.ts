/**
 * Profile display helpers: role/work-mode/employment/gender option lists plus date, tenure and local-time formatting.
 * Dates are plain calendar dates, formatted in UTC so they never shift by time zone.
 */
export const ROLE_LABEL: Record<string, string> = {
  OWNER: "Owner", ADMIN: "Admin", HR: "HR", MANAGER: "Manager", EMPLOYEE: "Employee", INTERN: "Intern", SUPER_ADMIN: "Super admin",
};
export const WORK_MODES = [{ value: "OFFICE", label: "In the office" }, { value: "HYBRID", label: "Hybrid" }, { value: "REMOTE", label: "Remote" }];
export const EMPLOYMENT_TYPES = [{ value: "FULL_TIME", label: "Full time" }, { value: "PART_TIME", label: "Part time" }, { value: "CONTRACT", label: "Contract" }, { value: "INTERN", label: "Internship" }];
export const GENDERS = [{ value: "FEMALE", label: "Female" }, { value: "MALE", label: "Male" }, { value: "NON_BINARY", label: "Non-binary" }, { value: "PREFER_NOT_TO_SAY", label: "Prefer not to say" }];
export const BLOOD_GROUPS = ["A+", "A-", "B+", "B-", "AB+", "AB-", "O+", "O-"];

export const labelOf = (list: { value: string; label: string }[], v: string | null | undefined) => list.find(x => x.value === v)?.label ?? "";

const MONTHS = ["January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December"];
/** "03-14" becomes "14 March". */
export function dayMonth(mmdd: string | null | undefined): string {
  if (!mmdd) return "";
  const [m, d] = mmdd.split("-").map(Number);
  return m >= 1 && m <= 12 && d ? `${d} ${MONTHS[m - 1]}` : "";
}
/** "2024-04-01" becomes "1 Apr 2024". Dates carry no time of day, so they are formatted without a time zone shift. */
export function longDate(iso: string | null | undefined): string {
  if (!iso) return "";
  const [y, m, d] = iso.slice(0, 10).split("-").map(Number);
  return new Date(Date.UTC(y, m - 1, d)).toLocaleDateString("en-GB", { day: "numeric", month: "short", year: "numeric", timeZone: "UTC" });
}
/** "2 yrs 3 mos", "5 mos", "Starts in 12 days" or "Joined today". */
export function tenure(iso: string | null | undefined, now = new Date()): string {
  if (!iso) return "";
  const [y, m, d] = iso.slice(0, 10).split("-").map(Number);
  const start = new Date(Date.UTC(y, m - 1, d));
  const today = new Date(Date.UTC(now.getFullYear(), now.getMonth(), now.getDate()));
  const days = Math.round((start.getTime() - today.getTime()) / 86400000);
  if (days > 0) return `Starts in ${days} day${days === 1 ? "" : "s"}`;
  let months = (today.getUTCFullYear() - y) * 12 + (today.getUTCMonth() - (m - 1));
  if (today.getUTCDate() < d) months -= 1;
  if (months < 1) return days === 0 ? "Joined today" : "Less than a month";
  const yrs = Math.floor(months / 12), mos = months % 12;
  return [yrs ? `${yrs} yr${yrs === 1 ? "" : "s"}` : "", mos ? `${mos} mo${mos === 1 ? "" : "s"}` : ""].filter(Boolean).join(" ");
}

/** The time right now in someone's time zone, and how far it is from the viewer's. Returns null for an unknown zone. */
export function localTime(tz: string | null | undefined, now = new Date()): { time: string; diff: string } | null {
  if (!tz) return null;
  try {
    const time = new Intl.DateTimeFormat("en-IN", { hour: "numeric", minute: "2-digit", hour12: true, timeZone: tz }).format(now);
    const offset = (zone: string) => {
      const p = new Intl.DateTimeFormat("en-US", { timeZone: zone, hourCycle: "h23", year: "numeric", month: "numeric", day: "numeric", hour: "numeric", minute: "numeric", second: "numeric" }).formatToParts(now);
      const g = (t: string) => Number(p.find(x => x.type === t)?.value);
      return Date.UTC(g("year"), g("month") - 1, g("day"), g("hour"), g("minute"), g("second")) - now.getTime();
    };
    const mine = Intl.DateTimeFormat().resolvedOptions().timeZone;
    const mins = Math.round((offset(tz) - offset(mine)) / 60000);
    if (mins === 0) return { time, diff: "same time as you" };
    const abs = Math.abs(mins), h = Math.floor(abs / 60), mm = abs % 60;
    return { time, diff: `${h ? `${h} h` : ""}${h && mm ? " " : ""}${mm ? `${mm} min` : ""} ${mins > 0 ? "ahead of" : "behind"} you` };
  } catch { return null; }
}

/** All time zone names the browser knows, with the common Indian one first. */
export function timeZones(): string[] {
  const api = Intl as unknown as { supportedValuesOf?: (k: string) => string[] };
  const all = api.supportedValuesOf?.("timeZone") ?? ["Asia/Kolkata", "UTC", "Europe/London", "America/New_York", "America/Los_Angeles", "Asia/Dubai", "Asia/Singapore", "Australia/Sydney"];
  return ["Asia/Kolkata", ...all.filter(z => z !== "Asia/Kolkata")];
}

export const hasValue = (v: string | null | undefined): v is string => !!v && v.trim().length > 0;

/** Same text, ignoring case and spacing: "Employee" and "employee " are the same thing. */
export const sameText = (a?: string | null, b?: string | null) => !!a && !!b && a.trim().toLowerCase() === b.trim().toLowerCase();
/** Keeps the first of each label and drops later repeats, so a card never shows "Employee" twice. */
export function uniqueLabels(items: (string | null | undefined)[]): string[] {
  const seen = new Set<string>(); const out: string[] = [];
  for (const i of items) { const t = (i ?? "").trim(); const k = t.toLowerCase(); if (t && !seen.has(k)) { seen.add(k); out.push(t); } }
  return out;
}
