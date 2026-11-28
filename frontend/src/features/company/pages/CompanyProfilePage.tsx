/**
 * Company profile page: name, logo, brand colour, contact and legal details, and whether the company is listed publicly.
 * Anyone can view it; only users with the company:manage permission can edit. Logos are squared and capped at 512px in the browser before upload.
 */
import { useCallback, useEffect, useRef, useState, type FormEvent, type ReactNode } from "react";
import { LuBuilding2, LuCamera, LuGlobe, LuLinkedin, LuMail, LuMapPin, LuPhone, LuTrash2, LuUsers, LuCalendar } from "react-icons/lu";
import { can } from "../../../shared/lib/roles";
import { setBrand } from "../../../shared/lib/identity";
import { Badge, Button, Card, CardHeader, CompanyLogo, ErrorState, Field, Input, PageHeader, Select, SkeletonList, Textarea, useToast } from "../../../shared/ui";
import { getCompanyProfile, removeCompanyLogo, saveCompanyProfile, uploadCompanyLogo, type CompanyProfile, type CompanyProfileInput } from "../services/companyService";
import "./company.css";

const SIZES = ["1-10", "11-50", "51-200", "201-500", "501-1000", "1000+"];
const INDUSTRIES = ["Technology", "Finance", "Healthcare", "Education", "Manufacturing", "Retail", "Media", "Consulting", "Non-profit", "Government", "Other"];
const SWATCHES = ["#5B5BD6", "#0d9488", "#16a34a", "#d97706", "#dc2626", "#7c3aed", "#db2777", "#0284c7"];

/** Squares the picture and caps it at 512px so every logo fits its tile and uploads stay small. */
async function squareLogo(file: File): Promise<File> {
  const bmp = await createImageBitmap(file);
  const side = Math.min(bmp.width, bmp.height), out = Math.min(512, side);
  const canvas = document.createElement("canvas"); canvas.width = canvas.height = out;
  const ctx = canvas.getContext("2d");
  if (!ctx) return file;
  ctx.drawImage(bmp, (bmp.width - side) / 2, (bmp.height - side) / 2, side, side, 0, 0, out, out);
  const blob = await new Promise<Blob | null>(r => canvas.toBlob(r, "image/png"));
  return blob ? new File([blob], "logo.png", { type: "image/png" }) : file;
}

const Row = ({ icon, label, children }: { icon: ReactNode; label: string; children?: ReactNode }) =>
  children ? <div className="co-fact"><span className="co-fact-ico" aria-hidden="true">{icon}</span><div><small>{label}</small><div>{children}</div></div></div> : null;

const clean = (s: string | null | undefined) => (s || "").trim();
const href = (u: string) => (/^https?:\/\//i.test(u) ? u : `https://${u}`);

export default function CompanyProfilePage() {
  const toast = useToast();
  const canEdit = can("company:manage");
  const [p, setP] = useState<CompanyProfile | null>(null);
  const [failed, setFailed] = useState(false);
  const [form, setForm] = useState<CompanyProfileInput>({});
  const [saving, setSaving] = useState(false);
  const [busyLogo, setBusyLogo] = useState(false);
  const file = useRef<HTMLInputElement>(null);

  const apply = (c: CompanyProfile) => {
    setP(c);
    setForm({ name: c.name, brandColor: c.brandColor || "", tagline: c.tagline || "", description: c.description || "", legalName: c.legalName || "", industry: c.industry || "",
      companySize: c.companySize || "", foundedYear: c.foundedYear ?? undefined, website: c.website || "", contactEmail: c.contactEmail || "", phone: c.phone || "",
      address: c.address || "", city: c.city || "", country: c.country || "", timezone: c.timezone || "", linkedinUrl: c.linkedinUrl || "", listedPublicly: c.listedPublicly });
    setBrand({ name: c.name, logoUrl: c.logoUrl || "", color: c.brandColor || "" });
  };
  const load = useCallback(() => { setFailed(false); getCompanyProfile().then(apply).catch(() => setFailed(true)); }, []);
  useEffect(load, [load]);

  const set = <K extends keyof CompanyProfileInput>(k: K, v: CompanyProfileInput[K]) => setForm(f => ({ ...f, [k]: v }));
  const text = (k: keyof CompanyProfileInput) => ({ value: (form[k] as string | undefined) ?? "", onChange: (e: { target: { value: string } }) => set(k, e.target.value as never) });

  const save = async (e: FormEvent) => {
    e.preventDefault();
    if (!clean(form.name)) { toast.error("Company name can't be empty."); return; }
    setSaving(true);
    try { apply(await saveCompanyProfile({ ...form, foundedYear: form.foundedYear ? Number(form.foundedYear) : undefined })); toast.success("Company profile saved."); }
    catch (err) { toast.fail(err, "We couldn't save the company profile."); }
    finally { setSaving(false); }
  };

  const pickLogo = async (f?: File) => {
    if (!f) return;
    if (!/^image\/(png|jpe?g|webp)$/i.test(f.type)) { toast.error("Please choose a PNG, JPG or WebP image."); return; }
    if (f.size > 8 * 1024 * 1024) { toast.error("That picture is too large. Please keep it under 8 MB."); return; }
    setBusyLogo(true);
    try { apply(await uploadCompanyLogo(await squareLogo(f))); toast.success("Logo updated."); }
    catch (err) { toast.fail(err, "We couldn't upload the logo."); }
    finally { setBusyLogo(false); if (file.current) file.current.value = ""; }
  };
  const dropLogo = async () => {
    setBusyLogo(true);
    try { apply(await removeCompanyLogo()); toast.success("Logo removed. The default one is shown instead."); }
    catch (err) { toast.fail(err, "We couldn't remove the logo."); }
    finally { setBusyLogo(false); }
  };

  if (failed) return <ErrorState message="We couldn't load the company profile." onRetry={load} />;
  if (!p) return <div className="co-page"><SkeletonList rows={4} /></div>;

  const place = [clean(p.city), clean(p.country)].filter(Boolean).join(", ");
  const accent = /^#[0-9a-f]{6}$/i.test(p.brandColor || "") ? p.brandColor! : undefined;

  return (
    <div className="co-page">
      <PageHeader title="Company" subtitle={canEdit ? "How your organisation appears to your team and on the sign-in page." : "About your organisation."} />

      <Card pad={false} className="co-hero" style={accent ? ({ "--co-accent": accent } as React.CSSProperties) : undefined}>
        <div className="co-hero-band" aria-hidden="true" />
        <div className="co-hero-body">
          <div className="co-hero-logo">
            <CompanyLogo name={p.name} logoUrl={p.logoUrl} color={p.brandColor} size={92} radius={22} />
            {canEdit && (
              <button type="button" className="co-cam" onClick={() => file.current?.click()} disabled={busyLogo} aria-label="Change company logo" title="Change logo"><LuCamera size={15} /></button>
            )}
            <input ref={file} type="file" accept="image/png,image/jpeg,image/webp" hidden onChange={e => void pickLogo(e.target.files?.[0])} />
          </div>
          <div className="co-hero-text">
            <h2>{p.name}</h2>
            {clean(p.tagline) ? <p>{p.tagline}</p> : canEdit ? <p className="co-muted">Add a one-line tagline below.</p> : null}
            <div className="co-chips">
              <Badge tone="neutral"><LuUsers size={12} /> {p.memberCount} {p.memberCount === 1 ? "member" : "members"}</Badge>
              <Badge tone="neutral">{p.slug}</Badge>
              {place && <Badge tone="neutral"><LuMapPin size={12} /> {place}</Badge>}
            </div>
          </div>
          {canEdit && p.logoUrl && <Button variant="ghost" size="sm" onClick={dropLogo} disabled={busyLogo}><LuTrash2 size={14} /> Remove logo</Button>}
        </div>
      </Card>

      <div className="co-grid">
        <Card>
          <CardHeader title="About" />
          {clean(p.description) ? <p className="co-about">{p.description}</p> : <p className="co-muted">{canEdit ? "Tell your team what the company does." : "No description yet."}</p>}
          <div className="co-facts">
            <Row icon={<LuBuilding2 size={16} />} label="Legal name">{clean(p.legalName) || null}</Row>
            <Row icon={<LuBuilding2 size={16} />} label="Industry">{clean(p.industry) || null}</Row>
            <Row icon={<LuUsers size={16} />} label="Company size">{clean(p.companySize) ? `${p.companySize} people` : null}</Row>
            <Row icon={<LuCalendar size={16} />} label="Founded">{p.foundedYear ? String(p.foundedYear) : null}</Row>
          </div>
        </Card>
        <Card>
          <CardHeader title="Contact and location" />
          <div className="co-facts">
            <Row icon={<LuGlobe size={16} />} label="Website">{clean(p.website) && <a className="tn-link" href={href(p.website!)} target="_blank" rel="noopener noreferrer">{p.website}</a>}</Row>
            <Row icon={<LuMail size={16} />} label="Email">{clean(p.contactEmail) && <a className="tn-link" href={`mailto:${p.contactEmail}`}>{p.contactEmail}</a>}</Row>
            <Row icon={<LuPhone size={16} />} label="Phone">{clean(p.phone) || null}</Row>
            <Row icon={<LuMapPin size={16} />} label="Address">{[clean(p.address), place].filter(Boolean).join(", ") || null}</Row>
            <Row icon={<LuLinkedin size={16} />} label="LinkedIn">{clean(p.linkedinUrl) && <a className="tn-link" href={href(p.linkedinUrl!)} target="_blank" rel="noopener noreferrer">{p.linkedinUrl}</a>}</Row>
          </div>
          {![p.website, p.contactEmail, p.phone, p.address, place, p.linkedinUrl].some(clean) && <p className="co-muted">{canEdit ? "Add contact details below." : "No contact details yet."}</p>}
        </Card>
      </div>

      {canEdit && (
        <form onSubmit={save} className="co-form">
          <Card>
            <CardHeader title="Brand" subtitle="Shown in the sidebar, top bar, sign-in pages and the workspace finder." />
            <div className="co-two">
              <Field label="Company name" required><Input {...text("name")} maxLength={150} /></Field>
              <Field label="Tagline" hint="One line, 160 characters at most."><Input {...text("tagline")} maxLength={160} placeholder="Building the future of work" /></Field>
            </div>
            <Field label="Brand colour" hint="Used behind the default logo and as the accent on this page.">
              <div className="co-swatches" role="radiogroup" aria-label="Brand colour">
                {SWATCHES.map(c => (
                  <button key={c} type="button" role="radio" aria-checked={form.brandColor?.toLowerCase() === c.toLowerCase()} aria-label={c} className="co-swatch" style={{ background: c }} onClick={() => set("brandColor", c)} />
                ))}
                <input type="color" aria-label="Custom colour" className="co-color" value={/^#[0-9a-f]{6}$/i.test(form.brandColor || "") ? form.brandColor! : "#5B5BD6"} onChange={e => set("brandColor", e.target.value)} />
                {form.brandColor && <button type="button" className="tn-link" onClick={() => set("brandColor", "")}>Reset</button>}
              </div>
            </Field>
            <label className="co-toggle">
              <input type="checkbox" checked={!!form.listedPublicly} onChange={e => set("listedPublicly", e.target.checked)} />
              <span><b>Show my company in the workspace finder</b><small>People can find the company by typing its name on the sign-in page. Turn this off to keep it private; they will need the exact workspace address.</small></span>
            </label>
          </Card>
          <Card>
            <CardHeader title="About the company" />
            <Field label="Description" hint="Up to 1000 characters."><Textarea {...text("description")} rows={4} maxLength={1000} /></Field>
            <div className="co-two">
              <Field label="Legal name"><Input {...text("legalName")} maxLength={150} placeholder="Acme Industries Pvt. Ltd." /></Field>
              <Field label="Industry">
                <Select value={form.industry ?? ""} onChange={e => set("industry", e.target.value)}>
                  <option value="">Select…</option>{INDUSTRIES.map(i => <option key={i}>{i}</option>)}
                </Select>
              </Field>
              <Field label="Company size">
                <Select value={form.companySize ?? ""} onChange={e => set("companySize", e.target.value)}>
                  <option value="">Select…</option>{SIZES.map(i => <option key={i}>{i}</option>)}
                </Select>
              </Field>
              <Field label="Founded (year)"><Input type="number" min={1800} max={new Date().getFullYear()} value={form.foundedYear ?? ""} onChange={e => set("foundedYear", e.target.value ? Number(e.target.value) : undefined)} /></Field>
            </div>
          </Card>
          <Card>
            <CardHeader title="Contact and location" />
            <div className="co-two">
              <Field label="Website"><Input {...text("website")} maxLength={200} placeholder="acme.com" /></Field>
              <Field label="Contact email"><Input type="email" {...text("contactEmail")} maxLength={200} /></Field>
              <Field label="Phone"><Input {...text("phone")} maxLength={30} /></Field>
              <Field label="LinkedIn"><Input {...text("linkedinUrl")} maxLength={200} placeholder="linkedin.com/company/acme" /></Field>
              <Field label="City"><Input {...text("city")} maxLength={80} /></Field>
              <Field label="Country"><Input {...text("country")} maxLength={80} /></Field>
              <Field label="Time zone"><Input {...text("timezone")} maxLength={50} placeholder="Asia/Kolkata" /></Field>
            </div>
            <Field label="Street address"><Input {...text("address")} maxLength={300} /></Field>
            <div className="tn-form-actions"><Button type="submit" loading={saving}>Save company profile</Button></div>
          </Card>
        </form>
      )}
    </div>
  );
}
