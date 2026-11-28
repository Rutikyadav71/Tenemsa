import type { Workspace } from "../../../shared/lib/roles";

/** Where the Message button goes: the chat page opens the conversation with this person. */
export const chatLink = (workspace: Workspace, userId: number) => `/${workspace}/chat?with=${userId}`;

/** Whether the signed-in person may chat at all (same permission the Chat menu item needs). */
export function canMessage(): boolean {
  try { return (JSON.parse(localStorage.getItem("permissions") || "[]") as string[]).includes("chat:use"); } catch { return false; }
}

/** The signed-in person's own user id, to avoid offering "Message" on your own card. */
export const myUserId = (): number => Number(localStorage.getItem("id"));
