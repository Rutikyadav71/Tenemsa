/**
 * Profile screen for the signed-in person (editable, with a "how others see me" preview that hides private sections) and, when `person` is set,
 * for a colleague by user ID (read-only, except work details for people allowed to set them).
 */
import { useCallback, useEffect, useMemo, useState } from "react";
import { Link, useParams } from "react-router-dom";
import { LuArrowLeft, LuEye, LuPencil, LuSettings } from "react-icons/lu";
import { Button, ErrorState, PageHeader, Skeleton, Tabs, type TabItem } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import type { Workspace } from "../../../shared/lib/roles";
import { profileService } from "../services/profileService";
import IdentityCard from "../components/IdentityCard";
import StrengthCard from "../components/StrengthCard";
import { AboutCard, ContactCard, EmergencyCard, PersonalCard, WorkCard, type SectionProps } from "../components/Sections";
import type { ProfileData } from "../types";
import "./profile.css";

type TabId = "overview" | "work" | "personal";
const SECTION_TAB: Record<string, TabId> = { about: "overview", contact: "work", personal: "personal", emergency: "personal" };

/**
 * One profile screen for everyone: your own (editable, with a "how others see me" preview) and a colleague's
 * (read only, except work details for people allowed to set them).
 */
export default function ProfilePage({ workspace, person = false }: { workspace: Workspace; person?: boolean }) {
  const params = useParams();
  const targetId = person ? Number(params.userId) : null;
  const [p, setP] = useState<ProfileData | null>(null);
  const [error, setError] = useState("");
  const [tab, setTab] = useState<TabId>("overview");
  const [preview, setPreview] = useState(false);
  const [open, setOpen] = useState<{ section: string; n: number }>({ section: "", n: 0 });

  const load = useCallback(() => {
    setError(""); setP(null);
    (targetId ? profileService.person(targetId) : profileService.me())
      .then(setP).catch(e => setError(errorMessage(e, "We couldn't load this profile.")));
  }, [targetId]);
  useEffect(() => { load(); }, [load]);
  useEffect(() => { if (p) document.title = `${p.name} · Tenemsa`; return () => { document.title = "Tenemsa"; }; }, [p?.name]); // eslint-disable-line react-hooks/exhaustive-deps

  const onSaved = useCallback((next: ProfileData) => {
    setP(next);
    if (next.self) { // keep the name and photo shown in the top bar and menus in step
      for (const k of ["name", "adminName"]) if (localStorage.getItem(k) !== null) localStorage.setItem(k, next.name);
    }
  }, []);
  const onPhoto = useCallback((url: string) => {
    setP(cur => cur ? { ...cur, profileImageUrl: url } : cur);
    for (const k of ["profileImageUrl", "adminProfileImageUrl"]) localStorage.setItem(k, url);
  }, []);

  // "How others see me": the same page with everything private, every edit button and the strength ring taken away.
  const shown = useMemo<ProfileData | null>(() => {
    if (!p) return null;
    if (!preview) return p;
    return { ...p, self: false, canSeePrivate: false, personal: null, emergency: null, completeness: null,
      birthday: p.personal?.showBirthday ? p.birthday : null };
  }, [p, preview]);

  if (error) return <div><PageHeader title={person ? "Profile" : "My profile"} /><ErrorState message={error} onRetry={load} /></div>;
  if (!p || !shown) return <ProfileSkeleton />;

  const isMine = p.self;
  const canEditSelf = isMine && !preview;
  const canEditWork = p.canEditWork && !preview;
  const tabs: TabItem<TabId>[] = [{ id: "overview", label: "Overview" }, { id: "work", label: "Work and location" }, ...(shown.canSeePrivate ? [{ id: "personal" as TabId, label: "Personal" }] : [])];
  const active = tabs.some(t => t.id === tab) ? tab : "overview";

  const jump = (section: string) => {
    setTab(SECTION_TAB[section] ?? "overview");
    setOpen(o => ({ section, n: o.n + 1 }));
    window.setTimeout(() => document.getElementById(`pr-${section}`)?.scrollIntoView({ behavior: "smooth", block: "center" }), 60);
  };
  const common = (section: string): Omit<SectionProps, "p" | "canEdit"> => ({
    openRequest: open.section === section ? open.n : 0, onSaved, workspace,
    saveSelf: profileService.update, saveWork: profileService.updateWork,
  });

  return (
    <div className="pr-page">
      <PageHeader
        title={isMine ? "My profile" : p.name}
        subtitle={isMine ? (preview ? "This is what your colleagues see." : "Keep your details up to date. Each card saves on its own.") : `${p.companyName}`}
        actions={isMine ? (
          <div className="pr-actions">
            <div className="pr-seg" role="group" aria-label="Profile view">
              <button type="button" aria-pressed={!preview} onClick={() => setPreview(false)}><LuPencil size={14} aria-hidden="true" />Edit</button>
              <button type="button" aria-pressed={preview} onClick={() => setPreview(true)}><LuEye size={14} aria-hidden="true" />How others see me</button>
            </div>
            <Link to={`/${workspace}/settings`}><Button variant="secondary" icon={<LuSettings size={15} aria-hidden="true" />}>Settings</Button></Link>
          </div>
        ) : <Link to={`/${workspace}/people`}><Button variant="secondary" icon={<LuArrowLeft size={15} aria-hidden="true" />}>All people</Button></Link>}
      />
      <div className="pr-layout">
        <div className="pr-side">
          <IdentityCard p={shown} editable={canEditSelf} showStrength={canEditSelf} workspace={workspace} onPhoto={onPhoto} />
          {canEditSelf && p.completeness && <StrengthCard c={p.completeness} onPick={jump} />}
        </div>
        <div className="pr-main">
          <Tabs tabs={tabs} value={active} onChange={setTab} label="Profile sections" />
          <div className="pr-panel" key={active} role="tabpanel">
            {active === "overview" && <AboutCard p={shown} canEdit={canEditSelf} {...common("about")} />}
            {active === "work" && <>
              <WorkCard p={shown} canEdit={canEditWork} {...common("work")} />
              <ContactCard p={shown} canEdit={canEditSelf} {...common("contact")} />
            </>}
            {active === "personal" && shown.personal && shown.emergency && <>
              {isMine && !preview && <p className="pr-note pr-note-top">Only you, your company's owner and HR can see this tab.</p>}
              <PersonalCard p={shown} canEdit={canEditSelf} {...common("personal")} />
              <EmergencyCard p={shown} canEdit={canEditSelf} {...common("emergency")} />
            </>}
          </div>
        </div>
      </div>
    </div>
  );
}

function ProfileSkeleton() {
  return (
    <div className="pr-page" aria-busy="true" aria-label="Loading profile">
      <Skeleton width={180} height={28} />
      <div className="pr-layout" style={{ marginTop: 18 }}>
        <div className="pr-side"><Skeleton height={420} radius={16} /></div>
        <div className="pr-main"><Skeleton height={38} radius={10} /><div style={{ height: 14 }} /><Skeleton height={260} radius={16} /></div>
      </div>
    </div>
  );
}
