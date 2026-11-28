/**
 * API client for the leave policy (/api/leave-policy): leave types and allowances, the holiday calendar, yearly balances, leave previews and manual balance adjustments.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export interface LeaveType {
  id: number; name: string; daysPerYear: number; carryForwardMax: number;
  unlimited: boolean; paid: boolean; active: boolean; color: string | null;
}
export interface Holiday { id: number; date: string; name: string }
export interface BalanceLine {
  leaveTypeId: number; name: string; color: string | null; unlimited: boolean; paid: boolean;
  allowance: number; carriedForward: number; adjustments: number; used: number; pending: number; available: number | null;
}
export interface Preview { days: number; available: number | null; unlimited: boolean; fits: boolean; problem: string | null }
export interface Adjustment { id: number; leaveTypeId: number; year: number; days: number; reason: string; by: string; at: string }
export type TypeInput = Partial<Pick<LeaveType, "name" | "daysPerYear" | "carryForwardMax" | "unlimited" | "paid" | "active" | "color">>;

const base = "/api/leave-policy";

export async function listTypes(all = false): Promise<LeaveType[]> { return (await axiosInstance.get<LeaveType[]>(`${base}/types`, { params: { all } })).data; }
export async function createType(b: TypeInput): Promise<LeaveType> { return (await axiosInstance.post<LeaveType>(`${base}/types`, b)).data; }
export async function updateType(id: number, b: TypeInput): Promise<LeaveType> { return (await axiosInstance.put<LeaveType>(`${base}/types/${id}`, b)).data; }
export async function removeType(id: number): Promise<"deleted" | "deactivated"> { return (await axiosInstance.delete<{ result: "deleted" | "deactivated" }>(`${base}/types/${id}`)).data.result; }

export async function listHolidays(year: number): Promise<Holiday[]> { return (await axiosInstance.get<Holiday[]>(`${base}/holidays`, { params: { year } })).data; }
export async function addHoliday(date: string, name: string): Promise<Holiday> { return (await axiosInstance.post<Holiday>(`${base}/holidays`, { date, name })).data; }
export async function removeHoliday(id: number): Promise<void> { await axiosInstance.delete(`${base}/holidays/${id}`); }

export async function getBalance(year?: number, empId?: number): Promise<BalanceLine[]> {
  return (await axiosInstance.get<{ lines: BalanceLine[] }>(`${base}/balance`, { params: { year, empId } })).data.lines;
}
export async function previewLeave(leaveTypeId: number, start: string, end: string, empId?: number): Promise<Preview> {
  return (await axiosInstance.get<Preview>(`${base}/preview`, { params: { leaveTypeId, start, end, empId } })).data;
}
export async function adjustBalance(b: { empId: number; leaveTypeId: number; year: number; days: number; reason: string }): Promise<void> { await axiosInstance.post(`${base}/balance/adjust`, b); }
export async function listAdjustments(empId: number): Promise<Adjustment[]> { return (await axiosInstance.get<Adjustment[]>(`${base}/balance/adjustments`, { params: { empId } })).data; }

export const fmtDays = (n: number) => (Number.isInteger(n) ? String(n) : n.toFixed(1));
