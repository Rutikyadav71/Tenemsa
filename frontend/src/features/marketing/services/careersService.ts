import axiosInstance from "../../../shared/api/axiosInstance";

import type { Pay } from "./jobsService";
export interface PublicJob extends Pay { id: number; title: string; department: string | null; location: string | null; employmentType: string; description: string; postedAt: string }
export interface CompanyProfile { name: string; slug: string; logoUrl: string; brandColor: string | null; tagline: string | null; description: string | null; industry: string | null; size: string | null; city: string | null; country: string | null; website: string | null; linkedinUrl: string | null; foundedYear: number | null; openJobs: number }
export interface CareersPage { company: CompanyProfile; openings: PublicJob[] }

export const getCareers = async (slug: string) => (await axiosInstance.get<CareersPage>(`/api/public/careers/${encodeURIComponent(slug)}`)).data;
export const applyForJob = async (a: { slug: string; openingId: number; name: string; email: string; phone?: string; cover?: string; website?: string; cv?: File | null }) => {
  const f = new FormData();
  f.append("slug", a.slug); f.append("openingId", String(a.openingId)); f.append("name", a.name); f.append("email", a.email);
  if (a.phone) f.append("phone", a.phone); if (a.cover) f.append("cover", a.cover); f.append("website", a.website ?? "");
  if (a.cv) f.append("cv", a.cv);
  await axiosInstance.post("/api/public/careers/apply", f);
};
