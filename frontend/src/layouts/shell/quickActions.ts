import type { IconType } from "react-icons";
import {
  LuBookOpen, LuCalendarDays, LuClipboardCheck, LuClock3, LuFileText, LuFolderKanban, LuIdCard, LuMegaphone, LuMessageSquare,
  LuPenLine, LuPlug, LuSparkles, LuUserPlus, LuVideo, LuChartColumn, LuCreditCard,
} from "react-icons/lu";
import { can } from "../../shared/lib/roles";
import type { Workspace } from "../../shared/lib/roles";

/**
 * The things people do most, in one list. The top bar's "New" menu and the dashboard's shortcut tiles both read it,
 * so a feature is reachable from where the person is working, not only from the side menu.
 * An action is shown only when the person holds one of its permissions and the page exists in their workspace.
 */
export interface QuickAction {
  id: string; label: string; hint: string; path: string; icon: IconType;
  perms?: string[]; workspaces?: Workspace[];
  /** "do" actions start something (shown in the New menu); "go" shortcuts only open a page (dashboard tiles). */
  kind: "do" | "go";
}

export const QUICK_ACTIONS: QuickAction[] = [
  { id: "apply-leave", label: "Apply for leave", hint: "Ask for time off", path: "apply-leave", icon: LuCalendarDays, perms: ["leave:apply:self"], kind: "do" },
  { id: "attendance", label: "Check in / attendance", hint: "Mark today, see your month", path: "attendance", icon: LuClock3, perms: ["attendance:manage:any", "attendance:view:team", "attendance:mark:self"], kind: "do" },
  { id: "message", label: "Message someone", hint: "Open chat", path: "chat", icon: LuMessageSquare, perms: ["chat:use"], kind: "do" },
  { id: "find-person", label: "Find a colleague", hint: "Directory, skills, birthdays", path: "people", icon: LuIdCard, kind: "do" },
  { id: "ask-ai", label: "Ask Tenemsa AI", hint: "Questions about your own data", path: "assistant", icon: LuSparkles, perms: ["ai:assistant:self"], kind: "do" },
  { id: "write-ai", label: "Write with AI", hint: "Draft a message or update", path: "writer", icon: LuPenLine, perms: ["ai:use"], kind: "do" },
  { id: "new-project", label: "Open projects", hint: "Boards, sprints, backlog", path: "projects", icon: LuFolderKanban, perms: ["project:view"], kind: "do" },
  { id: "add-employee", label: "Add employee", hint: "Create or invite a person", path: "add", icon: LuUserPlus, perms: ["user:create"], workspaces: ["admin"], kind: "do" },
  { id: "announce", label: "Send announcement", hint: "Tell everyone, a role or a team", path: "announcements", icon: LuMegaphone, perms: ["announcement:send"], workspaces: ["admin"], kind: "do" },
  { id: "upload-doc", label: "Add a document", hint: "Policies and files", path: "documents", icon: LuFileText, perms: ["document:view"], kind: "do" },
  { id: "meeting", label: "Summarise a meeting", hint: "Turn notes into tasks", path: "meetings", icon: LuVideo, perms: ["ai:use"], kind: "do" },
  // shortcuts that only open a page
  { id: "approve", label: "Review leave", hint: "Approve or decline requests", path: "leaves", icon: LuClipboardCheck, perms: ["leave:view:any"], workspaces: ["admin"], kind: "go" },
  { id: "approve-team", label: "Team leave", hint: "Requests from your team", path: "team-leaves", icon: LuClipboardCheck, perms: ["leave:approve:team"], kind: "go" },
  { id: "ask-docs", label: "Ask documents", hint: "Answers with sources", path: "ask-docs", icon: LuBookOpen, perms: ["kb:ask"], kind: "go" },
  { id: "insights", label: "Insights", hint: "Charts and reports", path: "insights", icon: LuChartColumn, kind: "go" },
  { id: "connections", label: "Connected apps", hint: "GitHub, Google, Microsoft", path: "connections", icon: LuPlug, kind: "go" },
  { id: "billing", label: "Plan and billing", hint: "Plan, usage, invoices", path: "billing", icon: LuCreditCard, perms: ["billing:view"], workspaces: ["admin"], kind: "go" },
];

export function visibleActions(workspace: Workspace, kind?: QuickAction["kind"]): QuickAction[] {
  return QUICK_ACTIONS.filter(a =>
    (!kind || a.kind === kind) &&
    (!a.workspaces || a.workspaces.includes(workspace)) &&
    (!a.perms || can(...a.perms)));
}
export const actionPath = (workspace: Workspace, a: QuickAction) => `/${workspace}/${a.path}`;
