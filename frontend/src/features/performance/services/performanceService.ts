/**
 * API client for the Performance area (/api/performance): goals with key results and check-ins, review cycles with self and manager reviews,
 * one-to-one meetings, and peer feedback. Goal progress is derived from key results; a manager's review stays hidden from the employee until shared.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export type GoalStatus = "ON_TRACK" | "AT_RISK" | "BEHIND" | "DONE";
export interface KeyResult { id: number; title: string; start: number; target: number; current: number; unit: string | null; percent: number }
export interface GoalCheckin { id: number; status: GoalStatus; progress: number; note: string | null; author: string; at: string }
export interface Goal {
  id: number; title: string; description: string | null; period: string; dueDate: string | null; status: GoalStatus; progress: number; visibility: "COMPANY" | "PRIVATE";
  ownerEmpId: number; ownerName: string; parentGoalId: number | null; parentTitle: string | null; keyResults: KeyResult[];
  checkins?: GoalCheckin[]; canEdit?: boolean; canCheckin?: boolean;
}
export interface GoalInput { title: string; description?: string; periodLabel?: string; dueDate?: string; parentGoalId?: number | null; visibility?: string; keyResults?: { title: string; startValue: number; targetValue: number; unit?: string }[] }

export interface Cycle { id: number; name: string; startDate: string; endDate: string; status: "DRAFT" | "OPEN" | "CLOSED"; reviews: number; selfDone: number; managerDone: number; shared: number }
export interface Review {
  id: number; cycleId: number; cycleName: string; cycleStatus: Cycle["status"]; dueDate: string; empId: number; person: string; managerEmpId: number | null; manager: string | null;
  selfRating: number | null; selfText: string | null; selfSubmitted: boolean; managerSubmitted: boolean; shared: boolean; managerRating: number | null; managerText: string | null;
}
export interface MeetingItem { id: number; kind: "AGENDA" | "ACTION"; body: string; done: boolean; by: string }
export interface Meeting { id: number; date: string; withEmpId: number; with: string; iAmManager: boolean; notes: string | null; items: MeetingItem[] }
export interface PeerItem { id: number; kind: "PRAISE" | "SUGGESTION"; message: string; anonymous: boolean; at: string; from: string; to: string; toEmpId: number }

const b = "/api/performance";
export const STATUS_LABEL: Record<GoalStatus, string> = { ON_TRACK: "On track", AT_RISK: "At risk", BEHIND: "Behind", DONE: "Done" };
export const STATUS_TONE: Record<GoalStatus, "success" | "warning" | "danger" | "accent"> = { ON_TRACK: "success", AT_RISK: "warning", BEHIND: "danger", DONE: "accent" };

export const listGoals = async (scope: string, period?: string) => (await axiosInstance.get<Goal[]>(`${b}/goals`, { params: { scope, period: period || undefined } })).data;
export const getGoal = async (id: number) => (await axiosInstance.get<Goal>(`${b}/goals/${id}`)).data;
export const createGoal = async (g: GoalInput) => (await axiosInstance.post<Goal>(`${b}/goals`, g)).data;
export const updateGoal = async (id: number, g: Partial<GoalInput> & { status?: string }) => (await axiosInstance.put<Goal>(`${b}/goals/${id}`, g)).data;
export const deleteGoal = async (id: number) => { await axiosInstance.delete(`${b}/goals/${id}`); };
export const addKeyResult = async (id: number, k: { title: string; startValue: number; targetValue: number; unit?: string }) => (await axiosInstance.post<Goal>(`${b}/goals/${id}/key-results`, k)).data;
export const setKeyResult = async (id: number, value: number) => (await axiosInstance.put<Goal>(`${b}/key-results/${id}`, { value })).data;
export const deleteKeyResult = async (id: number) => (await axiosInstance.delete<Goal>(`${b}/key-results/${id}`)).data;
export const checkin = async (id: number, c: { status?: string; progress?: number; note?: string }) => (await axiosInstance.post<Goal>(`${b}/goals/${id}/checkins`, c)).data;

export const listCycles = async () => (await axiosInstance.get<Cycle[]>(`${b}/cycles`)).data;
export const createCycle = async (c: { name: string; startDate: string; endDate: string }) => { await axiosInstance.post(`${b}/cycles`, c); };
export const openCycle = async (id: number) => { await axiosInstance.post(`${b}/cycles/${id}/open`); };
export const closeCycle = async (id: number) => { await axiosInstance.post(`${b}/cycles/${id}/close`); };
export const myReviews = async () => (await axiosInstance.get<Review[]>(`${b}/reviews/mine`)).data;
export const teamReviews = async (cycleId?: number) => (await axiosInstance.get<Review[]>(`${b}/reviews/team`, { params: { cycleId } })).data;
export const saveSelf = async (id: number, r: { rating?: number | null; text?: string; submit: boolean }) => { await axiosInstance.put(`${b}/reviews/${id}/self`, r); };
export const saveManager = async (id: number, r: { rating?: number | null; text?: string; submit: boolean }) => { await axiosInstance.put(`${b}/reviews/${id}/manager`, r); };
export const shareReview = async (id: number) => { await axiosInstance.post(`${b}/reviews/${id}/share`); };

export const listMeetings = async () => (await axiosInstance.get<Meeting[]>(`${b}/one-on-ones`)).data;
export const scheduleMeeting = async (withEmpId: number, date: string) => { await axiosInstance.post(`${b}/one-on-ones`, { withEmpId, date }); };
export const saveNotes = async (id: number, notes: string) => { await axiosInstance.put(`${b}/one-on-ones/${id}/notes`, { notes }); };
export const addItem = async (id: number, kind: string, body: string) => { await axiosInstance.post(`${b}/one-on-ones/${id}/items`, { kind, body }); };
export const tickItem = async (id: number, done: boolean) => { await axiosInstance.put(`${b}/one-on-ones/items/${id}`, { done }); };
export const deleteItem = async (id: number) => { await axiosInstance.delete(`${b}/one-on-ones/items/${id}`); };

export const giveFeedback = async (f: { toEmpId: number; kind: string; message: string; anonymous: boolean }) => { await axiosInstance.post(`${b}/peer-feedback`, f); };
export const feedbackList = async (which: "received" | "given" | "team") => (await axiosInstance.get<PeerItem[]>(`${b}/peer-feedback/${which}`)).data;

export const currentPeriod = () => { const d = new Date(); return `${d.getFullYear()}-Q${Math.floor(d.getMonth() / 3) + 1}`; };
export const pDate = (s: string) => new Date(`${s.slice(0, 10)}T12:00:00`).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
