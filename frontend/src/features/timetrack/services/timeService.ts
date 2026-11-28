/**
 * API client for time tracking (/api/time): log, edit and delete entries, weekly view, summaries, team workload, sprint roadmap and CSV export.
 * parseDuration turns typed text such as "1.5", "1:30" or "1h 30m" into minutes.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export interface TimeRow { id: number; date: string; minutes: number; note: string | null; issueId: number | null; issueKey: string | null; issueTitle: string | null; projectId: number; projectName: string; empId?: number; person?: string }
export interface Summary { totalMinutes: number; byPerson: { empId: number; name: string; minutes: number }[]; byProject: { projectId: number; name: string; minutes: number }[]; byDay: { date: string; minutes: number }[] }
export interface Load { empId: number; name: string; open: number; points: number; overdue: number; dueSoon: number; loggedMinutes7d: number }
export interface Workload { people: Load[]; unassigned: number; openTotal: number }
export interface RoadSprint { id: number; name: string; goal: string | null; status: "PLANNED" | "ACTIVE" | "COMPLETED"; startDate: string | null; endDate: string | null; issues: number; done: number; points: number }
export interface RoadProject { id: number; key: string; name: string; sprints: RoadSprint[] }

const base = "/api/time";
export async function logTime(b: { issueId?: number | null; projectId?: number | null; date: string; minutes: number; note?: string }): Promise<void> { await axiosInstance.post(`${base}/entries`, b); }
export async function changeTime(id: number, b: { date?: string; minutes?: number; note?: string }): Promise<void> { await axiosInstance.put(`${base}/entries/${id}`, b); }
export async function deleteTime(id: number): Promise<void> { await axiosInstance.delete(`${base}/entries/${id}`); }
export async function getWeek(start: string): Promise<TimeRow[]> { return (await axiosInstance.get<TimeRow[]>(`${base}/week`, { params: { start } })).data; }
export async function getSummary(from: string, to: string, projectId?: number): Promise<Summary> { return (await axiosInstance.get<Summary>(`${base}/summary`, { params: { from, to, projectId } })).data; }
export async function getWorkload(projectId?: number): Promise<Workload> { return (await axiosInstance.get<Workload>(`${base}/workload`, { params: { projectId } })).data; }
export async function getRoadmap(): Promise<RoadProject[]> { return (await axiosInstance.get<RoadProject[]>(`${base}/roadmap`)).data; }
export async function exportCsv(from: string, to: string): Promise<void> {
  const res = await axiosInstance.get<Blob>(`${base}/export`, { params: { from, to }, responseType: "blob" });
  const url = URL.createObjectURL(res.data); const a = document.createElement("a");
  a.href = url; a.download = `timesheets-${from}-to-${to}.csv`; a.click(); URL.revokeObjectURL(url);
}

// ---- helpers ----
export const iso = (d: Date) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
export const mondayOf = (d: Date) => { const x = new Date(d); x.setHours(12, 0, 0, 0); x.setDate(x.getDate() - ((x.getDay() + 6) % 7)); return x; };
export const addDays = (d: Date, n: number) => { const x = new Date(d); x.setDate(x.getDate() + n); return x; };
export const fmtMinutes = (m: number) => { const h = Math.floor(m / 60), r = m % 60; return h ? (r ? `${h}h ${r}m` : `${h}h`) : `${r}m`; };

/** Accepts "1.5", "1:30", "1h 30m", "90m", "2h". Returns minutes, or null when it can't be read. */
export function parseDuration(text: string): number | null {
  const t = text.trim().toLowerCase();
  if (!t) return null;
  let m = /^(\d+):(\d{1,2})$/.exec(t); if (m) return Number(m[1]) * 60 + Number(m[2]);
  m = /^(?:(\d+(?:\.\d+)?)\s*h(?:ours?|rs?)?)?\s*(?:(\d+)\s*m(?:in(?:ute)?s?)?)?$/.exec(t);
  if (m && (m[1] || m[2])) return Math.round(Number(m[1] || 0) * 60) + Number(m[2] || 0);
  if (/^\d+(\.\d+)?$/.test(t)) return Math.round(Number(t) * 60);
  return null;
}
