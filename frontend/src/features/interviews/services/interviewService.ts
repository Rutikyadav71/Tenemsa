/**
 * API client for interviews (/api/interviews): schedule, reschedule, cancel, record an outcome, submit panel feedback and fetch interview or candidate reports.
 * Date-time inputs are converted from the person's local time to an exact instant before being sent.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export const MODES = [
  { value: "MEET", label: "Google Meet", online: true },
  { value: "ZOOM", label: "Zoom", online: true },
  { value: "TEAMS", label: "Microsoft Teams", online: true },
  { value: "ONSITE", label: "In person", online: false },
  { value: "PHONE", label: "Phone call", online: false },
  { value: "OTHER", label: "Other link", online: false },
] as const;
export type Mode = (typeof MODES)[number]["value"];
export type Status = "SCHEDULED" | "COMPLETED" | "CANCELLED" | "NO_SHOW";
export type Recommendation = "STRONG_YES" | "YES" | "NO" | "STRONG_NO";
export const RECOMMENDATIONS: { value: Recommendation; label: string }[] = [
  { value: "STRONG_YES", label: "Strong yes" }, { value: "YES", label: "Yes" }, { value: "NO", label: "No" }, { value: "STRONG_NO", label: "Strong no" },
];

export interface PanelMember { empId: number; name: string; submitted: boolean }
export interface Interview {
  id: number; candidateId: number; candidate: string; candidateEmail?: string; opening: string; round: string; startsAt: string; durationMin: number;
  mode: Mode; meetingUrl: string | null; location: string | null; notes: string | null; status: Status;
  panel: PanelMember[]; feedbackCount: number; onPanel: boolean; mySubmitted: boolean;
}
export interface ScheduleInput { candidateId: number; round: string; startsAt: string; durationMin: number; mode: Mode; interviewers: number[]; location?: string; meetingUrl?: string; notes?: string }
export interface FeedbackInput { rating: number; recommendation: Recommendation; strengths?: string; concerns?: string; notes?: string }
export interface Scorecard { empId: number; name: string; rating: number; recommendation: Recommendation; strengths: string | null; concerns: string | null; notes: string | null; submittedAt: string }
export type Verdict = "PENDING" | "RECOMMEND_HIRE" | "LEAN_HIRE" | "LEAN_NO_HIRE" | "RECOMMEND_NO_HIRE";
export interface Summary { submitted: number; expected: number; tally: Record<Recommendation, number>; averageRating: number | null; verdict: Verdict; split?: boolean; strengths?: string[]; concerns?: string[] }
export interface Report { interview: Interview; scorecards: Scorecard[]; summary: Summary; pending: string[]; text: string }
export interface CandidateReport { candidate: { id: number; name: string; stage: string }; rounds: Report[]; overall: Summary }

export const VERDICT: Record<Verdict, { label: string; tone: "neutral" | "success" | "warning" | "danger" }> = {
  PENDING: { label: "Waiting for feedback", tone: "neutral" }, RECOMMEND_HIRE: { label: "Recommend hiring", tone: "success" },
  LEAN_HIRE: { label: "Leaning towards hiring", tone: "success" }, LEAN_NO_HIRE: { label: "Leaning against hiring", tone: "warning" }, RECOMMEND_NO_HIRE: { label: "Recommend not hiring", tone: "danger" },
};
export const modeLabel = (m: string) => MODES.find(x => x.value === m)?.label ?? m;
export const when = (iso: string) => new Date(iso).toLocaleString(undefined, { weekday: "short", day: "numeric", month: "short", hour: "numeric", minute: "2-digit" });
/** A value from a datetime-local input (the person's own time) as an exact instant for the server. */
export const toInstant = (local: string) => new Date(local).toISOString();

export const listInterviews = async (p: { candidateId?: number; status?: string; upcoming?: boolean } = {}) =>
  (await axiosInstance.get<Interview[]>("/api/interviews", { params: p })).data;
export const scheduleInterview = async (i: ScheduleInput) => (await axiosInstance.post<Interview>("/api/interviews", i)).data;
export const rescheduleInterview = async (id: number, startsAt: string, durationMin?: number) => (await axiosInstance.put<Interview>(`/api/interviews/${id}/reschedule`, { startsAt, durationMin })).data;
export const cancelInterview = async (id: number) => (await axiosInstance.post<Interview>(`/api/interviews/${id}/cancel`)).data;
export const setOutcome = async (id: number, outcome: "COMPLETED" | "NO_SHOW") => (await axiosInstance.post<Interview>(`/api/interviews/${id}/outcome`, { outcome })).data;
export const submitFeedback = async (id: number, f: FeedbackInput) => (await axiosInstance.post<Interview>(`/api/interviews/${id}/feedback`, f)).data;
export const getReport = async (id: number) => (await axiosInstance.get<Report>(`/api/interviews/${id}/report`)).data;
export const getCandidateReport = async (candidateId: number) => (await axiosInstance.get<CandidateReport>(`/api/interviews/candidate/${candidateId}/report`)).data;
