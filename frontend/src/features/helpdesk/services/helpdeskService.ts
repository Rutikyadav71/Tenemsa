/**
 * API client for the helpdesk (/api/helpdesk tickets, comments, requester close/reopen, desk summary) and the asset register (/api/assets: list, assign, return, status, history).
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export type TicketStatus = "OPEN" | "IN_PROGRESS" | "WAITING" | "RESOLVED" | "CLOSED";
export interface Ticket {
  id: number; subject: string; category: string; priority: "LOW" | "MEDIUM" | "HIGH"; status: TicketStatus; requesterEmpId: number; requester: string;
  assigneeEmpId: number | null; assignee: string | null; createdAt: string; updatedAt: string; stale: boolean;
}
export interface TicketComment { id: number; author: string; body: string; internal: boolean; at: string; mine: boolean }
export interface TicketDetail extends Ticket { body: string; resolvedAt: string | null; comments: TicketComment[]; isRequester: boolean }
export interface DeskSummary { OPEN: number; IN_PROGRESS: number; WAITING: number; RESOLVED: number; CLOSED: number; unassigned: number; stale: number }

export type AssetStatus = "AVAILABLE" | "ASSIGNED" | "IN_REPAIR" | "RETIRED";
export interface Asset {
  id: number; tag: string; name: string; category: string; serialNumber: string | null; purchaseDate: string | null; warrantyUntil: string | null; warrantyDaysLeft: number | null;
  warrantySoon: boolean; warrantyExpired: boolean; status: AssetStatus; notes: string | null; holderEmpId: number | null; holder: string | null; holderInactive: boolean; assignedAt: string | null;
}
export interface AssetHistoryItem { id: number; action: string; person: string | null; by: string; note: string | null; at: string }
export interface AssetSummary { AVAILABLE: number; ASSIGNED: number; IN_REPAIR: number; RETIRED: number; warrantySoon: number; holderInactive: number }
export interface AssetInput { tag?: string; name: string; category: string; serialNumber?: string; purchaseDate?: string; warrantyUntil?: string; notes?: string }

export const TICKET_CATEGORIES = ["IT", "HR", "FINANCE", "FACILITIES", "OTHER"];
export const ASSET_CATEGORIES = ["LAPTOP", "DESKTOP", "PHONE", "MONITOR", "ACCESSORY", "FURNITURE", "SOFTWARE", "OTHER"];
export const label = (s: string) => s === "IT" || s === "HR" ? s : s.charAt(0) + s.slice(1).toLowerCase().replace(/_/g, " ");
export const STATUS_TONE: Record<TicketStatus, "info" | "warning" | "success" | "neutral" | "accent"> = { OPEN: "info", IN_PROGRESS: "accent", WAITING: "warning", RESOLVED: "success", CLOSED: "neutral" };
export const ASSET_TONE: Record<AssetStatus, "success" | "accent" | "warning" | "neutral"> = { AVAILABLE: "success", ASSIGNED: "accent", IN_REPAIR: "warning", RETIRED: "neutral" };
export const hDate = (s: string) => new Date(s.length > 10 ? s : `${s}T12:00:00`).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" });
export const hTime = (s: string) => new Date(s).toLocaleString(undefined, { day: "numeric", month: "short", hour: "2-digit", minute: "2-digit" });

const d = "/api/helpdesk";
export const listTickets = async (scope: "mine" | "all", status?: string, q?: string) => (await axiosInstance.get<Ticket[]>(`${d}/tickets`, { params: { scope, status: status || undefined, q: q || undefined } })).data;
export const getTicket = async (id: number) => (await axiosInstance.get<TicketDetail>(`${d}/tickets/${id}`)).data;
export const createTicket = async (t: { category: string; subject: string; body: string; priority: string }) => (await axiosInstance.post<{ id: number }>(`${d}/tickets`, t)).data;
export const commentTicket = async (id: number, body: string, internal: boolean) => { await axiosInstance.post(`${d}/tickets/${id}/comments`, { body, internal }); };
export const updateTicket = async (id: number, u: { status?: string; priority?: string; category?: string; assigneeEmpId?: number; unassign?: boolean }) => (await axiosInstance.put<TicketDetail>(`${d}/tickets/${id}`, u)).data;
export const requesterAction = async (id: number, action: "close" | "reopen") => (await axiosInstance.post<TicketDetail>(`${d}/tickets/${id}/requester-action`, { action })).data;
export const deskSummary = async () => (await axiosInstance.get<DeskSummary>(`${d}/summary`)).data;

export const listAssets = async (status?: string, q?: string) => (await axiosInstance.get<Asset[]>("/api/assets", { params: { status: status || undefined, q: q || undefined } })).data;
export const myAssets = async () => (await axiosInstance.get<Asset[]>("/api/assets/mine")).data;
export const assetSummary = async () => (await axiosInstance.get<AssetSummary>("/api/assets/summary")).data;
export const assetHistory = async (id: number) => (await axiosInstance.get<AssetHistoryItem[]>(`/api/assets/${id}/history`)).data;
export const createAsset = async (a: AssetInput) => { await axiosInstance.post("/api/assets", a); };
export const updateAsset = async (id: number, a: Partial<AssetInput>) => { await axiosInstance.put(`/api/assets/${id}`, a); };
export const assignAsset = async (id: number, empId: number, note?: string) => { await axiosInstance.post(`/api/assets/${id}/assign`, { empId, note }); };
export const returnAsset = async (id: number, note?: string) => { await axiosInstance.post(`/api/assets/${id}/return`, { note }); };
export const setAssetStatus = async (id: number, status: string, note?: string) => { await axiosInstance.post(`/api/assets/${id}/status`, { status, note }); };
