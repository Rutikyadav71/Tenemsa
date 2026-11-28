import axiosInstance from "../../../shared/api/axiosInstance";

export type FeedbackCategory = "IDEA" | "PROBLEM" | "PRAISE" | "QUESTION";
export type FeedbackStatus = "NEW" | "READ" | "PLANNED" | "DONE" | "DECLINED";

export interface FeedbackInput { rating: number; category: FeedbackCategory; area: string; message: string; wantedFeatures?: string; pagePath?: string }
export interface MyFeedback {
  id: number; rating: number; category: FeedbackCategory; area: string; message: string; wantedFeatures: string | null;
  status: FeedbackStatus; reply: string | null; createdAt: string; updatedAt: string;
}

export const AREAS: Array<[string, string]> = [
  ["GENERAL", "Tenemsa overall"], ["DASHBOARD", "Dashboard"], ["PEOPLE", "People and profiles"], ["ATTENDANCE", "Attendance"], ["LEAVE", "Leave"],
  ["PROJECTS", "Projects and tasks"], ["CHAT", "Chat"], ["DOCUMENTS", "Documents"], ["AI", "Tenemsa AI"], ["BILLING", "Billing and plans"],
  ["SETTINGS", "Settings and security"], ["OTHER", "Something else"],
];

export const submitFeedback = async (input: FeedbackInput) => (await axiosInstance.post<{ id: number; message: string }>("/api/feedback", input)).data;
export const myFeedback = async () => (await axiosInstance.get<MyFeedback[]>("/api/feedback/mine")).data;
