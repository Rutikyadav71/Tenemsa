import axiosInstance from "../../../shared/api/axiosInstance";

export interface ReportInfo { key: string; title: string; description: string; usesRange: boolean; usesYear: boolean }
export interface ReportTable { key: string; title: string; note: string; columns: string[]; rows: string[][] }
export interface ReportParams { from?: string; to?: string; year?: number }

export const listReports = async () => (await axiosInstance.get<ReportInfo[]>("/api/reports")).data;
export const runReport = async (key: string, p: ReportParams) => (await axiosInstance.get<ReportTable>(`/api/reports/${key}`, { params: p })).data;

function save(blob: Blob, name: string) {
  const url = URL.createObjectURL(blob); const a = document.createElement("a");
  a.href = url; a.download = name; a.click(); URL.revokeObjectURL(url);
}
export async function downloadCsv(key: string, p: ReportParams): Promise<void> {
  const res = await axiosInstance.get<Blob>(`/api/reports/${key}/csv`, { params: p, responseType: "blob" });
  save(res.data, `${key}.csv`);
}
export async function downloadAll(): Promise<void> {
  const res = await axiosInstance.get<Blob>("/api/reports/export/all", { responseType: "blob" });
  save(res.data, `company-export-${new Date().toISOString().slice(0, 10)}.zip`);
}
