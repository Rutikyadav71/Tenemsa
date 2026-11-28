/**
 * API client for payroll: company statutory settings (PF, ESI, professional tax), per-employee salary structures, monthly runs and payslips.
 * A run is DRAFT until finalised; loss-of-pay days can be adjusted per payslip, and employees read their own payslips via myPayslips. Amounts are in INR.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export interface PayrollSettings { pfEnabled: boolean; pfCeiling: number; pfRate: number; esiEnabled: boolean; esiLimit: number; esiEmployeeRate: number; esiEmployerRate: number; ptMode: "NONE" | "MAHARASHTRA" | "FIXED"; ptFixed: number; lopForAbsence: boolean }
export interface Preview { gross: number; pfEmployee: number; esiEmployee: number; profTax: number; tds: number; totalDeductions: number; netPay: number; pfEmployer: number; esiEmployer: number; edliAdmin: number; employerCost: number }
export interface StructureRow {
  empId: number; name: string; department: string | null; hasStructure: boolean; basic?: number; hra?: number; special?: number; other?: number; regime?: "NEW" | "OLD";
  declaredAnnual?: number; ptExempt?: boolean; warnings?: string[]; preview?: Preview;
}
export interface StructureInput { basic: number; hra: number; special: number; other: number; regime: string; declaredAnnual: number; ptExempt: boolean }
export interface Payslip {
  id: number; empId: number; name: string; daysInPeriod: number; lopDays: number; paidDays: number; basic: number; hra: number; special: number; other: number; gross: number; pfEmployee: number; esiEmployee: number;
  profTax: number; tds: number; totalDeductions: number; netPay: number; pfEmployer: number; esiEmployer: number; edliAdmin: number; employerCost: number; regime: string; period?: string;
}
export interface RunSummary { id: number; period: string; status: "DRAFT" | "FINALISED"; createdAt: string; finalisedAt: string | null; people: number; gross: number; netPay: number; employerCost: number }
export interface RunDetail extends RunSummary { payslips: Payslip[]; totals: { pfEmployee: number; pfEmployer: number; esi: number; profTax: number; tds: number }; missing: string[] }

export const inr = (v: number | undefined | null) => v == null ? "" : new Intl.NumberFormat("en-IN", { style: "currency", currency: "INR", maximumFractionDigits: 2 }).format(v);
export const periodLabel = (p: string) => new Date(`${p}-01T12:00:00`).toLocaleDateString(undefined, { month: "long", year: "numeric" });

const b = "/api/payroll";
export const getSettings = async () => (await axiosInstance.get<PayrollSettings>(`${b}/settings`)).data;
export const saveSettings = async (s: Partial<PayrollSettings>) => (await axiosInstance.put<PayrollSettings>(`${b}/settings`, s)).data;
export const listStructures = async () => (await axiosInstance.get<StructureRow[]>(`${b}/structures`)).data;
export const saveStructure = async (empId: number, s: StructureInput) => (await axiosInstance.put<StructureRow>(`${b}/structures/${empId}`, s)).data;
export const listRuns = async () => (await axiosInstance.get<RunSummary[]>(`${b}/runs`)).data;
export const createRun = async (period: string) => (await axiosInstance.post<{ id: number }>(`${b}/runs`, { period })).data;
export const getRun = async (id: number) => (await axiosInstance.get<RunDetail>(`${b}/runs/${id}`)).data;
export const setLop = async (id: number, slipId: number, lopDays: number) => (await axiosInstance.put<RunDetail>(`${b}/runs/${id}/payslips/${slipId}`, { lopDays })).data;
export const finalise = async (id: number) => (await axiosInstance.post<RunDetail>(`${b}/runs/${id}/finalise`)).data;
export const deleteRun = async (id: number) => { await axiosInstance.delete(`${b}/runs/${id}`); };
export async function downloadRegister(id: number, period: string): Promise<void> {
  const res = await axiosInstance.get<Blob>(`${b}/runs/${id}/csv`, { responseType: "blob" });
  const url = URL.createObjectURL(res.data); const a = document.createElement("a"); a.href = url; a.download = `payroll-${period}.csv`; a.click(); URL.revokeObjectURL(url);
}
export const myPayslips = async () => (await axiosInstance.get<Payslip[]>(`${b}/my`)).data;
