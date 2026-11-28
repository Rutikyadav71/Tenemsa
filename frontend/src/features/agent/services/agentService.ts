/**
 * API client for the AI agent's proposals on support tickets and recruitment candidates. The agent only proposes actions (assign, reply, create task, move stage...);
 * nothing is applied until a person approves, choosing which actions to accept, or rejects the proposal.
 */
import axiosInstance from "../../../shared/api/axiosInstance";

export type ActionType = "ASSIGN" | "SET_PRIORITY" | "SET_CATEGORY" | "REPLY" | "CREATE_TASK" | "MOVE_STAGE" | "ADD_NOTE";
export interface AgentAction {
  type: ActionType; assigneeEmpId: number | null; assigneeName: string | null; priority: string | null; category: string | null; reply: string | null;
  projectId: number | null; projectName: string | null; title: string | null; description: string | null; reason: string | null; stage: string | null; note: string | null;
}
export interface Proposal {
  id: number; subjectType: string; subjectId: number; subject: string; status: "PENDING" | "APPROVED" | "REJECTED"; summary: string; actions: AgentAction[];
  model: string | null; promptVersion: string | null; decidedAt: string | null; outcome: string | null; createdAt: string;
}

const d = "/api/agent";
export const proposeForTicket = async (ticketId: number) => (await axiosInstance.post<Proposal>(`${d}/tickets/${ticketId}/propose`)).data;
export const ticketProposals = async (ticketId: number) => (await axiosInstance.get<Proposal[]>(`${d}/proposals`, { params: { ticketId } })).data;
export const proposeForCandidate = async (id: number) => (await axiosInstance.post<Proposal>(`${d}/candidates/${id}/propose`)).data;
export const candidateProposals = async (id: number) => (await axiosInstance.get<Proposal[]>(`${d}/proposals`, { params: { candidateId: id } })).data;
export const approveProposal = async (id: number, accept: number[], replyText?: string) => (await axiosInstance.post<Proposal>(`${d}/proposals/${id}/approve`, { accept, replyText })).data;
export const rejectProposal = async (id: number, reason?: string) => (await axiosInstance.post<Proposal>(`${d}/proposals/${id}/reject`, { reason })).data;

export function describe(a: AgentAction): string {
  switch (a.type) {
    case "ASSIGN": return `Assign the ticket to ${a.assigneeName}`;
    case "SET_PRIORITY": return `Set priority to ${a.priority?.toLowerCase()}`;
    case "SET_CATEGORY": return `Move to the ${a.category} category`;
    case "REPLY": return "Reply to the requester";
    case "CREATE_TASK": return `Create task "${a.title}" in ${a.projectName}`;
    case "MOVE_STAGE": return `Move the candidate to ${a.stage?.toLowerCase()}${a.stage === "REJECTED" && a.note ? ` (reason: ${a.note})` : ""}`;
    case "ADD_NOTE": return `Add a note: ${a.note}`;
  }
}
