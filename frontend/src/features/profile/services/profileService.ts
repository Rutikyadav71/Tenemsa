import axiosInstance from "../../../shared/api/axiosInstance";
import type { Celebration, Directory, ProfileData, ProfileUpdate, WorkUpdate } from "../types";

export const profileService = {
  me: () => axiosInstance.get<ProfileData>("/api/profile/me").then(r => r.data),
  person: (userId: number) => axiosInstance.get<ProfileData>(`/api/profile/${userId}`).then(r => r.data),
  update: (body: ProfileUpdate) => axiosInstance.patch<ProfileData>("/api/profile/me", body).then(r => r.data),
  updateWork: (userId: number, body: WorkUpdate) => axiosInstance.put<ProfileData>(`/api/profile/${userId}/work`, body).then(r => r.data),
  directory: (params: { q?: string; department?: string; page?: number; size?: number }) =>
    axiosInstance.get<Directory>("/api/profile/directory", { params }).then(r => r.data),
  celebrations: (days = 30) => axiosInstance.get<Celebration[]>("/api/profile/celebrations", { params: { days } }).then(r => r.data),
};
