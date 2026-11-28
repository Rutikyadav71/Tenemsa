import { LuBriefcase, LuLock, LuUsers } from "react-icons/lu";

/** Says, on every card, who can see what is inside it. */
export default function PrivacyTag({ kind, company, self }: { kind: "public" | "private" | "work"; company?: string; self?: boolean }) {
  if (kind === "private") return <span className="pr-tag pr-tag-private"><LuLock size={12} aria-hidden="true" />{self ? "Only you, HR and the owner" : "Visible to you as HR or owner"}</span>;
  if (kind === "work") return <span className="pr-tag"><LuBriefcase size={12} aria-hidden="true" />Set by HR</span>;
  return <span className="pr-tag"><LuUsers size={12} aria-hidden="true" />Everyone{company ? ` at ${company}` : ""}</span>;
}
