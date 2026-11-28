/**
 * API client for recruitment (/api/recruitment): job openings, candidates, pipeline stage moves, notes and scorecard scores, CV upload/download, and the public listing switch.
 * Also holds the pipeline stage list and label/date/file-size helpers used by the recruitment screens.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export const STAGES = ["APPLIED", "SCREEN", "INTERVIEW", "OFFER", "HIRED", "REJECTED"] as const;
export type Stage = (typeof STAGES)[number];
export interface Opening {
  id: number; title: string; department: string | null; location: string | null; employmentType: string; description: string; status: "DRAFT" | "OPEN" | "CLOSED";
  workMode: "ONSITE" | "HYBRID" | "REMOTE"; salaryMin: number | null; salaryMax: number | null; salaryCurrency: string | null; salaryPeriod: "YEAR" | "MONTH" | "HOUR" | null;
  createdAt: string; stages: Record<Stage, number>; candidates: number;
}
export interface OpeningInput { title: string; department?: string; location?: string; employmentType: string; description: string; status?: string; workMode?: string; salaryMin?: number | null; salaryMax?: number | null; salaryCurrency?: string; salaryPeriod?: string }
export interface Candidate { id: number; name: string; email: string; phone: string | null; origin: string; stage: Stage; rejectReason: string | null; appliedAt: string; updatedAt: string; averageScore: number | null; notes: number }
export interface CandidateNote { id: number; kind: "NOTE" | "INTERVIEW"; score: number | null; body: string; author: string; at: string }
export interface CandidateDetail extends Candidate { openingId: number; opening: string; history: CandidateNote[]; cv: { fileName: string; sizeBytes: number } | null }
export interface RecSummary { openOpenings: number; activeCandidates: number; interviewing: number; offers: number; hiredLast90Days: number }

export const label = (s: string) => s.charAt(0) + s.slice(1).toLowerCase().replace(/_/g, " ");
export const rDate = (s: string) => new Date(s).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });

const b = "/api/recruitment";
export const getSummary = async () => (await axiosInstance.get<RecSummary>(`${b}/summary`)).data;
export const listOpenings = async () => (await axiosInstance.get<Opening[]>(`${b}/openings`)).data;
export const createOpening = async (o: OpeningInput) => (await axiosInstance.post<{ id: number }>(`${b}/openings`, o)).data;
export const updateOpening = async (id: number, o: Partial<OpeningInput>) => { await axiosInstance.put(`${b}/openings/${id}`, o); };
export const deleteOpening = async (id: number) => { await axiosInstance.delete(`${b}/openings/${id}`); };
export const listCandidates = async (openingId: number, q?: string) => (await axiosInstance.get<Candidate[]>(`${b}/openings/${openingId}/candidates`, { params: { q: q || undefined } })).data;
export const addCandidate = async (c: { openingId: number; name: string; email: string; phone?: string; origin: string }) => { await axiosInstance.post(`${b}/candidates`, c); };
export const getCandidate = async (id: number) => (await axiosInstance.get<CandidateDetail>(`${b}/candidates/${id}`)).data;
/** Invites a HIRED candidate to join the company; returns whether the invitation email could be delivered. */
export const inviteHired = async (id: number, role: string) => (await axiosInstance.post<{ email: string; emailSent: boolean }>(`${b}/candidates/${id}/invite`, { role })).data;
export const moveStage = async (id: number, stage: string, reason?: string) => (await axiosInstance.post<CandidateDetail>(`${b}/candidates/${id}/stage`, { stage, reason })).data;
export const addNote = async (id: number, n: { kind: string; score?: number; body: string }) => (await axiosInstance.post<CandidateDetail>(`${b}/candidates/${id}/notes`, n)).data;
export const deleteCandidate = async (id: number) => { await axiosInstance.delete(`${b}/candidates/${id}`); };

export const uploadCv = async (id: number, file: File) => {
  const f = new FormData(); f.append("file", file);
  return (await axiosInstance.post<CandidateDetail>(`${b}/candidates/${id}/cv`, f)).data;
};
export const deleteCv = async (id: number) => (await axiosInstance.delete<CandidateDetail>(`${b}/candidates/${id}/cv`)).data;
export async function downloadCv(id: number, fileName: string): Promise<void> {
  const res = await axiosInstance.get<Blob>(`${b}/candidates/${id}/cv`, { responseType: "blob" });
  const url = URL.createObjectURL(res.data); const a = document.createElement("a"); a.href = url; a.download = fileName; a.click(); URL.revokeObjectURL(url);
}
export const fileSize = (n: number) => n < 1024 * 1024 ? `${Math.max(1, Math.round(n / 1024))} KB` : `${(n / 1024 / 1024).toFixed(1)} MB`;

export const getListing = async () => (await axiosInstance.get<{ listed: boolean; slug: string }>(`${b}/listing`)).data;
export const setListing = async (listed: boolean) => (await axiosInstance.put<{ listed: boolean; slug: string }>(`${b}/listing`, { listed })).data;
