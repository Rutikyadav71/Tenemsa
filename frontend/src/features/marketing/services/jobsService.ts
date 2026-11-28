/**
 * API client for the public Tenemsa Jobs board and company directory (no sign-in): job search with facets, single jobs, batch lookup and job alerts.
 * Also holds the filter shape and label/salary/date helpers shared by the jobs pages.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export interface Pay { workMode: "ONSITE" | "HYBRID" | "REMOTE"; salaryMin: number | null; salaryMax: number | null; salaryCurrency: string | null; salaryPeriod: "YEAR" | "MONTH" | "HOUR" | null }
export interface BoardCompany { name: string; slug: string; logoUrl: string; brandColor: string | null; tagline: string | null; industry: string | null; size: string | null; city: string | null; website: string | null }
export interface BoardJob extends Pay { id: number; title: string; department: string | null; location: string | null; employmentType: string; snippet: string; postedAt: string; company: BoardCompany; description?: string }
export interface BoardPage { items: BoardJob[]; total: number; page: number; pages: number; size: number }
export interface Facets { types: Record<string, number>; workModes: Record<string, number>; locations: string[]; departments: string[]; companies: { slug: string; name: string; jobs: number }[] }
export interface Filters { q: string; location: string; type: string; workMode: string; department: string; company: string; posted: string; sort: string; page: number }

export const EMPTY_FILTERS: Filters = { q: "", location: "", type: "", workMode: "", department: "", company: "", posted: "", sort: "", page: 0 };
export const MODE_LABEL: Record<string, string> = { ONSITE: "On-site", HYBRID: "Hybrid", REMOTE: "Remote" };
export const TYPE_LABEL: Record<string, string> = { FULL_TIME: "Full time", PART_TIME: "Part time", CONTRACT: "Contract", INTERN: "Internship" };

export const searchJobs = async (f: Filters, size = 10) =>
  (await axiosInstance.get<BoardPage>("/api/public/jobs", { params: { ...f, size } })).data;
export const getFacets = async () => (await axiosInstance.get<Facets>("/api/public/jobs/facets")).data;
export const getJob = async (id: number) => (await axiosInstance.get<BoardJob>(`/api/public/jobs/${id}`)).data;

/** "today", "3 days ago", "2 months ago" */
export function ago(iso: string): string {
  const days = Math.max(0, Math.floor((Date.now() - new Date(iso.endsWith("Z") ? iso : iso + "Z").getTime()) / 86_400_000));
  if (days === 0) return "today";
  if (days === 1) return "yesterday";
  if (days < 30) return `${days} days ago`;
  const m = Math.floor(days / 30);
  return m === 1 ? "1 month ago" : `${m} months ago`;
}

export const getBatch = async (ids: number[]) => ids.length === 0 ? [] : (await axiosInstance.get<BoardJob[]>("/api/public/jobs/batch", { params: { ids: ids.join(",") } })).data;

export interface DirectoryCompany extends BoardCompany { openJobs: number }
export interface Directory { items: DirectoryCompany[]; total: number; page: number; pages: number; size: number }
export const getCompanies = async (q: string, page: number, size = 12) => (await axiosInstance.get<Directory>("/api/public/companies", { params: { q, page, size } })).data;

export interface AlertInput { email: string; keywords?: string; location?: string; workMode?: string; type?: string; department?: string; company?: string; frequency: "DAILY" | "WEEKLY"; website?: string }
export const createAlert = async (a: AlertInput) => { await axiosInstance.post("/api/public/jobs/alerts", a); };
export const alertAction = async (action: "confirm" | "unsubscribe", token: string) => (await axiosInstance.post<{ ok: boolean }>(`/api/public/jobs/alerts/${action}`, { token })).data.ok;

const SYMBOL: Record<string, string> = { INR: "₹", USD: "$", EUR: "€", GBP: "£", AED: "AED ", SGD: "S$", AUD: "A$", CAD: "C$" };
const PERIOD: Record<string, string> = { YEAR: "a year", MONTH: "a month", HOUR: "an hour" };
const num = (n: number, cur: string, period: string): string => {
  if (cur === "INR" && period === "YEAR" && n >= 100000) { const l = n / 100000; return `${Number.isInteger(l) ? l : l.toFixed(1)}`; }
  if (n >= 10000) { const k = n / 1000; return `${Number.isInteger(k) ? k : k.toFixed(1)}K`; }
  return n.toLocaleString("en-IN");
};
/** "₹8–12 lakh a year", "$80K–120K a year", or "" when the company shows no pay. */
export function salaryText(j: Pay): string {
  if (!j.salaryMin || !j.salaryMax || !j.salaryCurrency || !j.salaryPeriod) return "";
  const sym = SYMBOL[j.salaryCurrency] ?? `${j.salaryCurrency} `;
  const lakh = j.salaryCurrency === "INR" && j.salaryPeriod === "YEAR" && j.salaryMin >= 100000;
  const a = num(j.salaryMin, j.salaryCurrency, j.salaryPeriod), b = num(j.salaryMax, j.salaryCurrency, j.salaryPeriod);
  return `${sym}${a}–${lakh ? "" : sym}${b}${lakh ? " lakh" : ""} ${PERIOD[j.salaryPeriod]}`;
}
