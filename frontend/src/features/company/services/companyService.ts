import axiosInstance from "../../../shared/api/axiosInstance";
import type {
  AuthResponse, CompanyInfo, CompanyRegisterInput, WorkspaceLookup,
} from "../../../shared/types/models";

const LAST_WORKSPACE_KEY = "lastWorkspace";

/** Create a company + its Owner account; returns a signed-in session. */
export async function registerCompany(input: CompanyRegisterInput): Promise<AuthResponse> {
  const res = await axiosInstance.post<AuthResponse>("/api/companies/register", input);
  return res.data;
}

/** Step 1 of sign-up: checks the details and the human check, then emails a code. Nothing is created yet. */
export async function startRegistration(input: CompanyRegisterInput & { captcha: unknown; website: string }) {
  const res = await axiosInstance.post<{ challengeId: string; maskedEmail: string; expiresInSeconds: number; resendAfterSeconds: number }>("/api/companies/register/start", input);
  return res.data;
}

/** Step 2: the emailed code creates the workspace and signs the Owner in. */
export async function verifyRegistration(challengeId: string, code: string): Promise<AuthResponse> {
  const res = await axiosInstance.post<AuthResponse>("/api/companies/register/verify", { challengeId, code });
  return res.data;
}

export async function resendRegistration(challengeId: string) {
  const res = await axiosInstance.post<{ challengeId: string; maskedEmail: string; expiresInSeconds: number; resendAfterSeconds: number }>("/api/companies/register/resend", { challengeId });
  return res.data;
}

/** Type-ahead for "find your workspace": publicly listed companies matching what was typed. */
export async function searchWorkspaces(q: string, signal?: AbortSignal): Promise<WorkspaceLookup[]> {
  const res = await axiosInstance.get<WorkspaceLookup[]>("/api/companies/search", { params: { q: q.trim() }, signal });
  return res.data;
}

/** Public lookup used by the "find your workspace" screen. Returns null when not found. */
export async function lookupWorkspace(slug: string): Promise<WorkspaceLookup | null> {
  try {
    const res = await axiosInstance.get<WorkspaceLookup>("/api/companies/lookup", {
      params: { slug: slug.trim().toLowerCase() },
    });
    return res.data;
  } catch (err: any) {
    if (err.response?.status === 404) return null;
    throw err;
  }
}

export async function getMyCompany(): Promise<CompanyInfo> {
  const res = await axiosInstance.get<CompanyInfo>("/api/companies/me");
  return res.data;
}

export async function updateMyCompany(name: string): Promise<CompanyInfo> {
  const res = await axiosInstance.put<CompanyInfo>("/api/companies/me", { name });
  return res.data;
}

// Remembering the last workspace is a per-browser convenience only (never trusted by the server).
export function rememberWorkspace(slug: string): void {
  try { localStorage.setItem(LAST_WORKSPACE_KEY, slug); } catch { /* storage unavailable */ }
}
export function getRememberedWorkspace(): string {
  try { return localStorage.getItem(LAST_WORKSPACE_KEY) || ""; } catch { return ""; }
}

/** The organisation's profile: brand, about, contact, location. Everyone in the company can read it. */
export interface CompanyProfile {
  id: number; name: string; slug: string; logoUrl: string | null; brandColor: string | null; tagline: string | null; description: string | null;
  legalName: string | null; industry: string | null; companySize: string | null; foundedYear: number | null; website: string | null;
  contactEmail: string | null; phone: string | null; address: string | null; city: string | null; country: string | null; timezone: string | null;
  linkedinUrl: string | null; listedPublicly: boolean; createdAt: string; memberCount: number; plan: string;
}
export type CompanyProfileInput = Partial<Omit<CompanyProfile, "id" | "slug" | "logoUrl" | "createdAt" | "memberCount" | "plan">>;

export async function getCompanyProfile(): Promise<CompanyProfile> {
  return (await axiosInstance.get<CompanyProfile>("/api/companies/me/profile")).data;
}
export async function saveCompanyProfile(input: CompanyProfileInput): Promise<CompanyProfile> {
  return (await axiosInstance.put<CompanyProfile>("/api/companies/me/profile", input)).data;
}
export async function uploadCompanyLogo(file: File): Promise<CompanyProfile> {
  const fd = new FormData(); fd.append("file", file);
  return (await axiosInstance.post<CompanyProfile>("/api/companies/me/logo", fd)).data;
}
export async function removeCompanyLogo(): Promise<CompanyProfile> {
  return (await axiosInstance.delete<CompanyProfile>("/api/companies/me/logo")).data;
}
