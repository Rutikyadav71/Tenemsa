import { NAV_GROUPS, isAllowed, toPath, type NavItem } from "./navConfig";
import type { Workspace } from "../../shared/lib/roles";

/**
 * "Where do I usually go from here?" for each page.
 * Instead of sending people back to the side menu, every page lists the few features that belong to the job being done on it,
 * worded as the task ("Review leave requests"), not the page name. Items point at menu entries by id, so permissions and
 * workspace rules stay in one place (navConfig): a person only sees links they are allowed to use.
 * Keys are menu ids, plus "profile" for the My profile page.
 */
type Rel = [id: string, label: string];

export const RELATED: Record<string, Rel[]> = {
  employees: [["add-employee", "Add someone"], ["invitations", "Invite by email"], ["roles", "Change roles"], ["people", "Open directory"], ["leaves", "Leave requests"], ["attendance", "Check attendance"]],
  "add-employee": [["invitations", "Invite by email instead"], ["employees", "See all employees"], ["roles", "Set up roles"]],
  invitations: [["add-employee", "Add someone directly"], ["employees", "See all employees"], ["roles", "Change roles"]],
  "teams-admin": [["employees", "Pick members from employees"], ["team-leaves", "Team leave"], ["projects", "Team projects"], ["announcements", "Announce to a team"]],
  "teams-user": [["people", "Find a colleague"], ["team-leaves", "Approve team leave"], ["projects", "Team projects"], ["chat", "Message the team"]],
  roles: [["employees", "See employees"], ["audit", "Check who changed what"], ["invitations", "Invite by email"]],
  projects: [["meetings", "Turn meeting notes into tasks"], ["writer", "Write a status update"], ["insights", "Project insights"], ["teams-user", "Teams"], ["teams-admin", "Teams"], ["chat", "Discuss in chat"]],
  meetings: [["projects", "Go to the project"], ["writer", "Draft the follow-up"], ["chat", "Share in chat"]],
  attendance: [["apply-leave", "Apply for leave"], ["leaves", "Review leave requests"], ["team-leaves", "Review team leave"], ["insights", "Attendance insights"]],
  "apply-leave": [["attendance", "Check my attendance"], ["my-leaves", "My leave history"], ["people", "See who is around"]],
  leaves: [["attendance", "See attendance"], ["employees", "Open employees"], ["insights", "Leave insights"], ["announcements", "Announce a holiday"]],
  "team-leaves": [["attendance", "Team attendance"], ["teams-user", "My teams"], ["chat", "Message the team"]],
  people: [["chat", "Start a chat"], ["teams-user", "Teams"], ["announcements", "Send an announcement"], ["profile", "Edit my profile"]],
  announcements: [["writer", "Draft it with AI Writer"], ["people", "Look up people"], ["employees", "Pick recipients"]],
  notifications: [["apply-leave", "Apply for leave"], ["team-leaves", "Team leave"], ["chat", "Open chat"]],
  assistant: [["ask-docs", "Ask documents"], ["ask-apps", "Ask my apps"], ["writer", "AI Writer"], ["ai-usage", "AI usage"]],
  "ask-docs": [["documents", "Browse documents"], ["knowledge", "Manage the knowledge base"], ["assistant", "Ask about my own data"]],
  knowledge: [["ask-docs", "Try asking a question"], ["documents", "Documents"], ["ai-usage", "AI usage"]],
  documents: [["knowledge", "Add to the knowledge base"], ["ask-docs", "Ask documents"], ["announcements", "Announce a new policy"]],
  writer: [["announcements", "Send as an announcement"], ["chat", "Share in chat"], ["meetings", "Start from a meeting"]],
  "ai-usage": [["billing", "Plan and AI tokens"], ["company", "AI switch in settings"], ["assistant", "Open AI Assistant"]],
  connections: [["ask-apps", "Ask my apps"], ["assistant", "AI Assistant"]],
  "ask-apps": [["connections", "Connect another app"], ["assistant", "AI Assistant"]],
  insights: [["employees", "Open employees"], ["leaves", "Leave requests"], ["projects", "Projects"], ["attendance", "Attendance"]],
  audit: [["employees", "Open employees"], ["roles", "Roles & admins"]],
  billing: [["ai-usage", "AI usage"], ["company", "Company settings"], ["employees", "People in your plan"]],
  profile: [["attendance", "My attendance"], ["apply-leave", "Apply for leave"], ["teams-user", "My teams"], ["people", "Directory"]],
};

export interface RelatedLink { id: string; label: string; to: string; item: NavItem }

const byId = (() => { const m = new Map<string, NavItem>(); NAV_GROUPS.forEach(g => g.items.forEach(i => { if (!m.has(i.id) || (i.workspaces?.length === 1)) m.set(i.id, i); })); return m; })();

export function relatedFor(key: string | undefined, workspace: Workspace, currentId?: string): RelatedLink[] {
  if (!key || !RELATED[key]) return [];
  const seen = new Set<string>(); const out: RelatedLink[] = [];
  for (const [id, label] of RELATED[key]) {
    // "teams-admin"/"teams-user" are two entries for one page; resolve whichever exists in this workspace.
    const candidates = NAV_GROUPS.flatMap(g => g.items).filter(i => i.id === id && isAllowed(i, workspace));
    const item = candidates[0] ?? (id === "profile" ? { id: "profile", label: "My profile", path: "profile" } as NavItem : byId.get(id) && isAllowed(byId.get(id)!, workspace) ? byId.get(id)! : undefined);
    if (!item || item.id === currentId) continue;
    const to = id === "profile" ? `/${workspace}/profile` : toPath(workspace, item);
    if (seen.has(to)) continue; seen.add(to);
    out.push({ id, label, to, item });
  }
  return out.slice(0, 5);
}
