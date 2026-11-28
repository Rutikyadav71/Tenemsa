/**
 * The editable cards on a profile: About, Contact, Work, Personal and Emergency. About and Contact are visible company-wide, Work is set by HR,
 * and Personal and Emergency are private (the person, HR and the owner only). The person edits their own cards; Work is edited by whoever has canEditWork.
 */
import { useCallback, type ReactNode } from "react";
import { Link } from "react-router-dom";
import { LuBriefcase, LuDroplet, LuGithub, LuGlobe, LuHeartPulse, LuHouse, LuLinkedin, LuLock, LuMapPin, LuPhone, LuSparkles, LuUser } from "react-icons/lu";
import { Avatar, Field, Input, Select, Textarea } from "../../../shared/ui";
import EditableCard, { useEditor } from "./EditableCard";
import PrivacyTag from "./PrivacyTag";
import SkillsInput from "./SkillsInput";
import PersonPicker, { type Picked } from "./PersonPicker";
import { BLOOD_GROUPS, EMPLOYMENT_TYPES, GENDERS, ROLE_LABEL, WORK_MODES, sameText, hasValue, labelOf, localTime, longDate, tenure, timeZones } from "../lib/format";
import type { ProfileData, ProfileUpdate, WorkUpdate } from "../types";

export interface SectionProps {
  p: ProfileData;
  /** Whether this card may be edited by the person looking at it (the person themselves, never while previewing). */
  canEdit: boolean;
  /** Bumped when the "profile strength" list asks this card to open. */
  openRequest?: number;
  onSaved: (next: ProfileData) => void;
  saveSelf: (patch: ProfileUpdate) => Promise<ProfileData>;
  saveWork: (userId: number, body: WorkUpdate) => Promise<ProfileData>;
  workspace: string;
}

const Row = ({ icon, label, children }: { icon?: ReactNode; label: string; children: ReactNode }) => (
  <div className="pr-row"><dt>{icon}{label}</dt><dd>{children}</dd></div>
);
const Empty = ({ self, text }: { self: boolean; text: string }) => <span className="pr-empty">{self ? text : "Not added"}</span>;
const val = (v: string | null | undefined) => (hasValue(v) ? v : "");
const hostLabel = (u: string) => { try { return new URL(u).hostname.replace(/^www\./, "") + new URL(u).pathname.replace(/\/$/, ""); } catch { return u; } };

/* ---------------------------------------------------------------- About */
export function AboutCard({ p, canEdit, openRequest, onSaved, saveSelf }: SectionProps) {
  const a = p.about;
  const initial = useCallback(() => ({
    name: p.name, pronouns: val(a.pronouns), headline: val(a.headline), bio: val(a.bio), skills: a.skills,
    linkedinUrl: val(a.linkedinUrl), githubUrl: val(a.githubUrl), websiteUrl: val(a.websiteUrl),
  }), [p.name, a]);
  const ed = useEditor(initial, async d => onSaved(await saveSelf({ ...d })), openRequest);
  const links = [
    a.linkedinUrl && { icon: <LuLinkedin size={15} aria-hidden="true" />, label: "LinkedIn", url: a.linkedinUrl },
    a.githubUrl && { icon: <LuGithub size={15} aria-hidden="true" />, label: "GitHub", url: a.githubUrl },
    a.websiteUrl && { icon: <LuGlobe size={15} aria-hidden="true" />, label: "Website", url: a.websiteUrl },
  ].filter(Boolean) as { icon: ReactNode; label: string; url: string }[];
  const d = ed.draft;
  return (
    <EditableCard id="about" icon={<LuUser size={17} aria-hidden="true" />} title="About" tag={<PrivacyTag kind="public" company={p.companyName} />} canEdit={canEdit} editor={ed}
      view={
        <div className="pr-about">
          {hasValue(a.bio) ? <p className="pr-bio">{a.bio}</p> : <p className="pr-bio"><Empty self={p.self} text="Tell your colleagues a little about yourself: what you do, what you enjoy, how to work with you." /></p>}
          <h4>Skills</h4>
          {a.skills.length ? <ul className="pr-chips">{a.skills.map(s => <li className="pr-chip" key={s}>{s}</li>)}</ul> : <Empty self={p.self} text="Add the things you are good at, so people know who to ask." />}
          {links.length > 0 && <>
            <h4>Links</h4>
            <ul className="pr-links">{links.map(l => <li key={l.label}><a href={l.url} target="_blank" rel="noopener noreferrer">{l.icon}{hostLabel(l.url)}</a></li>)}</ul>
          </>}
        </div>
      }
      form={
        <>
          <div className="pr-grid2">
            <Field label="Display name" required><Input value={d.name} onChange={e => ed.setDraft({ ...d, name: e.target.value })} maxLength={100} /></Field>
            <Field label="Pronouns" hint="Optional, for example she/her"><Input value={d.pronouns} onChange={e => ed.setDraft({ ...d, pronouns: e.target.value })} maxLength={30} /></Field>
          </div>
          <Field label="Headline" hint="One line under your name"><Input value={d.headline} onChange={e => ed.setDraft({ ...d, headline: e.target.value })} maxLength={120} placeholder="Backend developer who likes tidy databases" /></Field>
          <Field label="About you" hint={`${d.bio.length} / 600`}><Textarea rows={5} value={d.bio} onChange={e => ed.setDraft({ ...d, bio: e.target.value })} maxLength={600} /></Field>
          <Field label="Skills" hint="Up to 15. They are searchable in the People directory."><SkillsInput value={d.skills} onChange={skills => ed.setDraft({ ...d, skills })} /></Field>
          <Field label="LinkedIn"><Input value={d.linkedinUrl} onChange={e => ed.setDraft({ ...d, linkedinUrl: e.target.value })} placeholder="linkedin.com/in/your-name" maxLength={200} /></Field>
          <div className="pr-grid2">
            <Field label="GitHub"><Input value={d.githubUrl} onChange={e => ed.setDraft({ ...d, githubUrl: e.target.value })} placeholder="github.com/your-name" maxLength={200} /></Field>
            <Field label="Website"><Input value={d.websiteUrl} onChange={e => ed.setDraft({ ...d, websiteUrl: e.target.value })} placeholder="https://" maxLength={200} /></Field>
          </div>
        </>
      } />
  );
}

/* ---------------------------------------------------------- Contact + place */
export function ContactCard({ p, canEdit, openRequest, onSaved, saveSelf }: SectionProps) {
  const c = p.contact;
  const initial = useCallback(() => ({ phone: val(c.phone), city: val(c.city), country: val(c.country), timezone: val(c.timezone), workMode: val(c.workMode) }), [c]);
  const ed = useEditor(initial, async d => onSaved(await saveSelf({ ...d })), openRequest);
  const lt = localTime(c.timezone);
  const place = [c.city, c.country].filter(hasValue).join(", ");
  const d = ed.draft;
  return (
    <EditableCard id="contact" icon={<LuMapPin size={17} aria-hidden="true" />} title="Contact and location" tag={<PrivacyTag kind="public" company={p.companyName} />} canEdit={canEdit} editor={ed}
      view={
        <dl className="pr-rows">
          <Row icon={<LuHouse size={14} aria-hidden="true" />} label="Work email"><a href={`mailto:${p.email}`}>{p.email}</a></Row>
          <Row icon={<LuPhone size={14} aria-hidden="true" />} label="Work phone">{hasValue(c.phone) ? <a href={`tel:${c.phone.replace(/[^+\d]/g, "")}`}>{c.phone}</a> : <Empty self={p.self} text="Add a number" />}</Row>
          <Row icon={<LuMapPin size={14} aria-hidden="true" />} label="Based in">{place || <Empty self={p.self} text="Say where you are" />}</Row>
          <Row icon={<LuSparkles size={14} aria-hidden="true" />} label="Local time">{lt ? <>{lt.time} <span className="pr-muted">· {lt.diff}</span></> : <Empty self={p.self} text="Choose your time zone" />}</Row>
          <Row icon={<LuBriefcase size={14} aria-hidden="true" />} label="Works">{hasValue(c.workMode) ? labelOf(WORK_MODES, c.workMode) : <Empty self={p.self} text="Office, hybrid or remote" />}</Row>
        </dl>
      }
      form={
        <>
          <Field label="Work email" hint="Set by your company. Ask HR or an admin to change it."><Input value={p.email} disabled readOnly /></Field>
          <div className="pr-grid2">
            <Field label="Work phone"><Input type="tel" value={d.phone} onChange={e => ed.setDraft({ ...d, phone: e.target.value })} placeholder="+91 98765 43210" maxLength={20} /></Field>
            <Field label="How do you work?"><Select value={d.workMode} onChange={e => ed.setDraft({ ...d, workMode: e.target.value })}><option value="">Not set</option>{WORK_MODES.map(w => <option key={w.value} value={w.value}>{w.label}</option>)}</Select></Field>
          </div>
          <div className="pr-grid2">
            <Field label="City"><Input value={d.city} onChange={e => ed.setDraft({ ...d, city: e.target.value })} maxLength={80} /></Field>
            <Field label="Country"><Input value={d.country} onChange={e => ed.setDraft({ ...d, country: e.target.value })} maxLength={80} /></Field>
          </div>
          <Field label="Time zone" hint="Colleagues see your local time next to your name."><Select value={d.timezone} onChange={e => ed.setDraft({ ...d, timezone: e.target.value })}><option value="">Not set</option>{timeZones().map(z => <option key={z} value={z}>{z.replace(/_/g, " ")}</option>)}</Select></Field>
        </>
      } />
  );
}

/* ------------------------------------------------------------------ Work */
export function WorkCard({ p, canEdit, openRequest, onSaved, saveWork, workspace }: SectionProps) {
  const w = p.work;
  const initial = useCallback(() => ({
    jobTitle: val(w.jobTitle), employmentType: val(w.employmentType), dateOfJoining: val(w.dateOfJoining),
    manager: (w.reportsTo ? { userId: w.reportsTo.userId, name: w.reportsTo.name } : null) as Picked | null,
  }), [w]);
  const ed = useEditor(initial, async d => onSaved(await saveWork(p.userId, { jobTitle: d.jobTitle, employmentType: d.employmentType, dateOfJoining: d.dateOfJoining, reportsToUserId: d.manager?.userId ?? null })), openRequest);
  const d = ed.draft;
  const who = p.self ? "Ask HR to add this" : "Not added";
  return (
    <EditableCard id="work" icon={<LuBriefcase size={17} aria-hidden="true" />} title="Work" tag={<PrivacyTag kind="work" />} canEdit={canEdit} editor={ed} editLabel="Set"
      view={
        <dl className="pr-rows">
          <Row label="Job title">{val(w.jobTitle) || <span className="pr-empty">{who}</span>}</Row>
          <Row label="Department">{val(p.department) || <span className="pr-empty">Not added</span>}</Row>
          {!sameText(w.jobTitle, ROLE_LABEL[p.role] ?? p.role) && <Row label="Role">{ROLE_LABEL[p.role] ?? p.role}</Row>}
          <Row label="Employment">{hasValue(w.employmentType) ? labelOf(EMPLOYMENT_TYPES, w.employmentType) : <span className="pr-empty">{who}</span>}</Row>
          <Row label="Joined">{w.dateOfJoining ? <>{longDate(w.dateOfJoining)} <span className="pr-muted">· {tenure(w.dateOfJoining)}</span></> : <span className="pr-empty">{who}</span>}</Row>
          <Row label="Reports to">{w.reportsTo
            ? <Link className="pr-person" to={`/${workspace}/people/${w.reportsTo.userId}`}><Avatar name={w.reportsTo.name} src={w.reportsTo.profileImageUrl} size={24} />{w.reportsTo.name}{w.reportsTo.jobTitle && <span className="pr-muted"> · {w.reportsTo.jobTitle}</span>}</Link>
            : <span className="pr-empty">{who}</span>}</Row>
          <Row label="Employee ID">{p.empId != null ? `#${p.empId}` : "—"}</Row>
        </dl>
      }
      form={
        <>
          <Field label="Job title"><Input value={d.jobTitle} onChange={e => ed.setDraft({ ...d, jobTitle: e.target.value })} maxLength={100} placeholder="Senior accountant" /></Field>
          <div className="pr-grid2">
            <Field label="Employment type"><Select value={d.employmentType} onChange={e => ed.setDraft({ ...d, employmentType: e.target.value })}><option value="">Not set</option>{EMPLOYMENT_TYPES.map(t => <option key={t.value} value={t.value}>{t.label}</option>)}</Select></Field>
            <Field label="Joining date"><Input type="date" value={d.dateOfJoining} onChange={e => ed.setDraft({ ...d, dateOfJoining: e.target.value })} /></Field>
          </div>
          <Field label="Reports to" hint="Type at least two letters of their name."><PersonPicker value={d.manager} onChange={manager => ed.setDraft({ ...d, manager })} excludeUserId={p.userId} /></Field>
          <p className="pr-note">Department and role are changed from Employees.</p>
        </>
      } />
  );
}

/* -------------------------------------------------------------- Personal */
export function PersonalCard({ p, canEdit, openRequest, onSaved, saveSelf }: SectionProps) {
  const x = p.personal!;
  const initial = useCallback(() => ({
    personalEmail: val(x.personalEmail), personalPhone: val(x.personalPhone), dateOfBirth: val(x.dateOfBirth),
    showBirthday: x.showBirthday, gender: val(x.gender), bloodGroup: val(x.bloodGroup), address: val(x.address),
  }), [x]);
  const ed = useEditor(initial, async d => onSaved(await saveSelf({ ...d })), openRequest);
  const d = ed.draft;
  return (
    <EditableCard id="personal" icon={<LuLock size={17} aria-hidden="true" />} title="Personal details" tag={<PrivacyTag kind="private" self={p.self} />} canEdit={canEdit} editor={ed}
      view={
        <dl className="pr-rows">
          <Row label="Personal email">{val(x.personalEmail) || <Empty self={p.self} text="Add an address" />}</Row>
          <Row label="Personal phone">{val(x.personalPhone) || <Empty self={p.self} text="Add a number" />}</Row>
          <Row label="Date of birth">{x.dateOfBirth ? <>{longDate(x.dateOfBirth)} <span className="pr-muted">· {x.showBirthday ? "day and month shown to colleagues" : "hidden from colleagues"}</span></> : <Empty self={p.self} text="Add your date of birth" />}</Row>
          <Row label="Gender">{hasValue(x.gender) ? labelOf(GENDERS, x.gender) : <Empty self={p.self} text="Optional" />}</Row>
          <Row icon={<LuDroplet size={14} aria-hidden="true" />} label="Blood group">{val(x.bloodGroup) || <Empty self={p.self} text="Optional" />}</Row>
          <Row label="Home address">{val(x.address) ? <span style={{ whiteSpace: "pre-line" }}>{x.address}</span> : <Empty self={p.self} text="Add your address" />}</Row>
        </dl>
      }
      form={
        <>
          <div className="pr-grid2">
            <Field label="Personal email"><Input type="email" value={d.personalEmail} onChange={e => ed.setDraft({ ...d, personalEmail: e.target.value })} maxLength={200} /></Field>
            <Field label="Personal phone"><Input type="tel" value={d.personalPhone} onChange={e => ed.setDraft({ ...d, personalPhone: e.target.value })} maxLength={20} /></Field>
          </div>
          <div className="pr-grid2">
            <Field label="Date of birth"><Input type="date" value={d.dateOfBirth} onChange={e => ed.setDraft({ ...d, dateOfBirth: e.target.value })} /></Field>
            <Field label="Gender" hint="Optional"><Select value={d.gender} onChange={e => ed.setDraft({ ...d, gender: e.target.value })}><option value="">Not set</option>{GENDERS.map(g => <option key={g.value} value={g.value}>{g.label}</option>)}</Select></Field>
          </div>
          <label className="pr-switch"><input type="checkbox" checked={d.showBirthday} onChange={e => ed.setDraft({ ...d, showBirthday: e.target.checked })} /><span>Let colleagues see my birthday (day and month only, never the year)</span></label>
          <Field label="Blood group" hint="Optional. Useful in an emergency."><Select value={d.bloodGroup} onChange={e => ed.setDraft({ ...d, bloodGroup: e.target.value })}><option value="">Not set</option>{BLOOD_GROUPS.map(b => <option key={b} value={b}>{b}</option>)}</Select></Field>
          <Field label="Home address"><Textarea rows={3} value={d.address} onChange={e => ed.setDraft({ ...d, address: e.target.value })} maxLength={300} /></Field>
        </>
      } />
  );
}

/* ------------------------------------------------------------- Emergency */
export function EmergencyCard({ p, canEdit, openRequest, onSaved, saveSelf }: SectionProps) {
  const x = p.emergency!;
  const initial = useCallback(() => ({ emergencyName: val(x.name), emergencyRelation: val(x.relation), emergencyPhone: val(x.phone) }), [x]);
  const ed = useEditor(initial, async d => onSaved(await saveSelf({ ...d })), openRequest);
  const d = ed.draft;
  return (
    <EditableCard id="emergency" icon={<LuHeartPulse size={17} aria-hidden="true" />} title="Emergency contact" tag={<PrivacyTag kind="private" self={p.self} />} canEdit={canEdit} editor={ed}
      view={
        <dl className="pr-rows">
          <Row label="Name">{val(x.name) || <Empty self={p.self} text="Who should we call?" />}</Row>
          <Row label="Relationship">{val(x.relation) || <Empty self={p.self} text="For example, Mother" />}</Row>
          <Row label="Phone">{hasValue(x.phone) ? <a href={`tel:${x.phone.replace(/[^+\d]/g, "")}`}>{x.phone}</a> : <Empty self={p.self} text="Add a number" />}</Row>
        </dl>
      }
      form={
        <>
          <div className="pr-grid2">
            <Field label="Name"><Input value={d.emergencyName} onChange={e => ed.setDraft({ ...d, emergencyName: e.target.value })} maxLength={100} /></Field>
            <Field label="Relationship"><Input value={d.emergencyRelation} onChange={e => ed.setDraft({ ...d, emergencyRelation: e.target.value })} maxLength={50} /></Field>
          </div>
          <Field label="Phone"><Input type="tel" value={d.emergencyPhone} onChange={e => ed.setDraft({ ...d, emergencyPhone: e.target.value })} maxLength={20} placeholder="+91 98765 43210" /></Field>
        </>
      } />
  );
}
