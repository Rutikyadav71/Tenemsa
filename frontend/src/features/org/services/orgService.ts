/**
 * API client for the Organisation page (/api/org): org chart, departments, onboarding/offboarding templates and the per-person checklists.
 * Checklist steps are owned by the person, their manager, HR or IT.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export interface OrgPerson { userId: number; empId: number | null; name: string; role: string; department: string | null; jobTitle: string | null; managerUserId: number | null; profileImageUrl: string | null }
export interface Department { id: number; name: string; headUserId: number | null; headName: string | null; people: number }
export type Owner = "EMPLOYEE" | "MANAGER" | "HR" | "IT";
export type Kind = "ONBOARDING" | "OFFBOARDING";
export interface Step { title: string; owner: Owner; dueDays: number }
export interface ChecklistItem { id: number; title: string; owner: Owner; dueDate: string | null; done: boolean; doneBy: string | null; doneAt: string | null }
export interface Checklist { id: number; userId: number; name: string; department: string | null; kind: Kind; startDate: string; total: number; done: number; complete: boolean; items?: ChecklistItem[] }

const base = "/api/org";
export const OWNER_LABEL: Record<Owner, string> = { EMPLOYEE: "The person", MANAGER: "Their manager", HR: "HR", IT: "IT" };

export async function getChart(): Promise<OrgPerson[]> { return (await axiosInstance.get<OrgPerson[]>(`${base}/chart`)).data; }
export async function listDepartments(): Promise<Department[]> { return (await axiosInstance.get<Department[]>(`${base}/departments`)).data; }
export async function saveDepartment(id: number | null, name: string, headUserId: number | null): Promise<void> {
  if (id) await axiosInstance.put(`${base}/departments/${id}`, { name, headUserId }); else await axiosInstance.post(`${base}/departments`, { name, headUserId });
}
export async function removeDepartment(id: number): Promise<void> { await axiosInstance.delete(`${base}/departments/${id}`); }

export async function getTemplate(kind: Kind): Promise<Step[]> { return (await axiosInstance.get<Step[]>(`${base}/templates/${kind.toLowerCase()}`)).data; }
export async function saveTemplate(kind: Kind, steps: Step[]): Promise<Step[]> { return (await axiosInstance.put<Step[]>(`${base}/templates/${kind.toLowerCase()}`, steps)).data; }

export async function listChecklists(): Promise<Checklist[]> { return (await axiosInstance.get<Checklist[]>(`${base}/checklists`)).data; }
export async function myChecklists(): Promise<Checklist[]> { return (await axiosInstance.get<Checklist[]>(`${base}/checklists/mine`)).data; }
export async function getChecklist(id: number): Promise<Checklist> { return (await axiosInstance.get<Checklist>(`${base}/checklists/${id}`)).data; }
export async function startChecklist(userId: number, kind: Kind, startDate?: string): Promise<Checklist> { return (await axiosInstance.post<Checklist>(`${base}/checklists`, { userId, kind, startDate: startDate || undefined })).data; }
export async function tick(itemId: number, done: boolean): Promise<Checklist> { return (await axiosInstance.put<Checklist>(`${base}/checklists/items/${itemId}`, { done })).data; }

/** A planned departure. The account is switched off the day after lastWorkingDay; payroll pays up to that day. */
export interface PlannedExit { userId: number; name: string; lastWorkingDay: string; reason: string | null; status: "ACTIVE" | "COMPLETED" }
export async function listExits(): Promise<PlannedExit[]> { return (await axiosInstance.get<PlannedExit[]>(`${base}/exits`)).data; }
export async function planExit(userId: number, lastWorkingDay: string, reason: string): Promise<PlannedExit[]> { return (await axiosInstance.post<PlannedExit[]>(`${base}/exits`, { userId, lastWorkingDay, reason: reason || undefined })).data; }
export async function cancelExit(userId: number): Promise<PlannedExit[]> { return (await axiosInstance.delete<PlannedExit[]>(`${base}/exits/${userId}`)).data; }
