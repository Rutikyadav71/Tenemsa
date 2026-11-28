/**
 * Left-hand identity card on a profile: photo, name, headline, role and quick contact facts. The photo can be changed when the profile is editable;
 * a "message" shortcut shows only on other people's profiles when the viewer may use chat.
 */
import { Link } from "react-router-dom";
import { LuBriefcase, LuCake, LuMessageSquare, LuCheck, LuClock, LuCopy, LuGithub, LuGlobe, LuLinkedin, LuMail, LuMapPin, LuPhone } from "react-icons/lu";
import axiosInstance from "../../../shared/api/axiosInstance";
import ProfileImageUpload from "../../../shared/components/ProfileImageUpload";
import { Avatar, Badge, useToast } from "../../../shared/ui";
import { chatLink, canMessage } from "../lib/chat";
import { useEffect, useState, type ReactNode } from "react";
import AvatarRing from "./AvatarRing";
import { ROLE_LABEL, WORK_MODES, dayMonth, hasValue, labelOf, localTime, tenure, uniqueLabels } from "../lib/format";
import type { ProfileData } from "../types";

/** The left-hand card: photo with progress ring, name, headline and the quick facts people look for first. */
export default function IdentityCard({ p, editable, showStrength, workspace, onPhoto }: {
  p: ProfileData; editable: boolean; showStrength: boolean; workspace: "admin" | "user"; onPhoto: (url: string) => void;
}) {
  const toast = useToast();
  const [copied, setCopied] = useState(false);
  const [, tick] = useState(0);
  useEffect(() => { const t = window.setInterval(() => tick(n => n + 1), 30000); return () => window.clearInterval(t); }, []);

  const copy = async () => {
    try { await navigator.clipboard.writeText(p.email); setCopied(true); window.setTimeout(() => setCopied(false), 1600); toast.success("Email copied"); }
    catch { toast.error("Couldn't copy. Select the address and copy it yourself."); }
  };
  const uploadAdmin = async (file: File): Promise<string> => {
    const fd = new FormData(); fd.append("file", file, "profile.jpg");
    return (await axiosInstance.post(`/api/upload/admin-profile/${p.userId}`, fd)).data.url as string;
  };

  const c = p.contact, a = p.about;
  const lt = localTime(c.timezone);
  const place = [c.city, c.country].filter(hasValue).join(", ");
  const roleLabel = ROLE_LABEL[p.role] ?? p.role;
  const title = hasValue(p.work.jobTitle) ? p.work.jobTitle! : "";
  const headline = hasValue(a.headline) ? a.headline! : (title || roleLabel);
  // Each label is shown once: a job title of "Employee" must not appear again as the role badge.
  const badges = uniqueLabels([headline, roleLabel, p.department, hasValue(c.workMode) ? labelOf(WORK_MODES, c.workMode) : ""]).slice(1);
  const msg = !p.self && canMessage();
  const photo = editable
    ? <ProfileImageUpload empId={workspace === "admin" ? p.userId : (p.empId ?? 0)} currentUrl={p.profileImageUrl} name={p.name} onUpload={onPhoto} size={104} editable showHint={false} badgeSize={34} badgeOffset={-9} onError={m => toast.error(m)}
        customUploadFn={workspace === "admin" ? uploadAdmin : undefined} />
    : <Avatar name={p.name} src={p.profileImageUrl} size={104} />;

  const fact = (icon: ReactNode, label: string, body: ReactNode) => <li><span className="pr-fact-ic" aria-hidden="true">{icon}</span><span className="pr-fact-body"><small>{label}</small>{body}</span></li>;

  return (
    <aside className="pr-id" aria-label="Profile summary">
      <div className="pr-banner" aria-hidden="true" />
      <div className="pr-id-body">
        <AvatarRing percent={showStrength && p.completeness ? p.completeness.percent : null} size={128}>{photo}</AvatarRing>
        <h2 className="pr-name">{p.name}{hasValue(a.pronouns) && <small>{a.pronouns}</small>}</h2>
        <p className="pr-headline">{headline}</p>
        <div className="pr-badges">
          {badges.map(b => <Badge key={b} tone={b === roleLabel ? "accent" : b === labelOf(WORK_MODES, c.workMode) ? "info" : undefined}>{b}</Badge>)}
        </div>
        {!p.self && (
          <div className="pr-cta">
            {msg && <Link to={chatLink(workspace, p.userId)} className="tn-btn tn-btn-primary pr-cta-main"><LuMessageSquare size={16} aria-hidden="true" /> Message</Link>}
            <a href={`mailto:${p.email}`} className="tn-btn tn-btn-secondary"><LuMail size={16} aria-hidden="true" /> Email</a>
          </div>
        )}
        <ul className="pr-facts">
          {fact(<LuMail size={15} />, "Email", <span className="pr-copyrow"><a href={`mailto:${p.email}`}>{p.email}</a><button type="button" onClick={copy} aria-label="Copy email address">{copied ? <LuCheck size={14} /> : <LuCopy size={14} />}</button></span>)}
          {hasValue(c.phone) && fact(<LuPhone size={15} />, "Phone", <a href={`tel:${c.phone.replace(/[^+\d]/g, "")}`}>{c.phone}</a>)}
          {place && fact(<LuMapPin size={15} />, "Based in", <span>{place}</span>)}
          {lt && fact(<LuClock size={15} />, "Local time", <span>{lt.time} <em>{lt.diff}</em></span>)}
          {p.work.dateOfJoining && fact(<LuBriefcase size={15} />, "With the company", <span>{tenure(p.work.dateOfJoining)}</span>)}
          {p.birthday && fact(<LuCake size={15} />, "Birthday", <span>{dayMonth(p.birthday)}</span>)}
          {p.work.reportsTo && fact(<LuBriefcase size={15} />, "Reports to", <Link to={`/${workspace}/people/${p.work.reportsTo.userId}`}>{p.work.reportsTo.name}</Link>)}
        </ul>
        {(a.linkedinUrl || a.githubUrl || a.websiteUrl) && (
          <div className="pr-social">
            {a.linkedinUrl && <a href={a.linkedinUrl} target="_blank" rel="noopener noreferrer" aria-label="LinkedIn"><LuLinkedin size={17} /></a>}
            {a.githubUrl && <a href={a.githubUrl} target="_blank" rel="noopener noreferrer" aria-label="GitHub"><LuGithub size={17} /></a>}
            {a.websiteUrl && <a href={a.websiteUrl} target="_blank" rel="noopener noreferrer" aria-label="Website"><LuGlobe size={17} /></a>}
          </div>
        )}
      </div>
    </aside>
  );
}
