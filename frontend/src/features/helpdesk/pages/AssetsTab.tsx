/**
 * Asset register tab of the helpdesk: laptops, phones and equipment, who holds them, and counts such as in repair, warranty ending soon and held by people who have left.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { Alert, Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, Input, Modal, Select, SkeletonList, Textarea, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import { getChart, type OrgPerson } from "../../org/services/orgService";
import * as svc from "../services/helpdeskService";
import { ASSET_TONE, hDate, hTime, label, type Asset, type AssetHistoryItem } from "../services/helpdeskService";

export default function AssetsTab() {
  const [status, setStatus] = useState(""); const [q, setQ] = useState("");
  const [list, setList] = useState<Asset[]>([]); const [sum, setSum] = useState<svc.AssetSummary | null>(null);
  const [loading, setLoading] = useState(true); const [failed, setFailed] = useState(false);
  const [editing, setEditing] = useState<Asset | "new" | null>(null); const [openId, setOpenId] = useState<number | null>(null);

  const load = useCallback(async () => {
    setFailed(false); setLoading(true);
    try { const [l, s] = await Promise.all([svc.listAssets(status, q), svc.assetSummary()]); setList(l); setSum(s); } catch { setFailed(true); } finally { setLoading(false); }
  }, [status, q]);
  useEffect(() => { const t = setTimeout(() => void load(), q ? 250 : 0); return () => clearTimeout(t); }, [load, q]);

  return (
    <>
      {sum && (
        <div className="hd-stats">
          <div className="hd-stat"><b>{sum.AVAILABLE}</b><span>Available</span></div><div className="hd-stat"><b>{sum.ASSIGNED}</b><span>Assigned</span></div>
          <div className="hd-stat"><b>{sum.IN_REPAIR}</b><span>In repair</span></div><div className="hd-stat"><b>{sum.warrantySoon}</b><span>Warranty ends in 30 days</span></div>
          <div className="hd-stat"><b>{sum.holderInactive}</b><span>Held by people who left</span></div>
        </div>
      )}
      <Card pad={false}>
        <CardHeader title="Asset register" subtitle="Laptops, phones and equipment, and who has them." actions={<Button variant="primary" onClick={() => setEditing("new")}>Add asset</Button>} />
        <div className="hd-tools">
          <Select aria-label="Status" style={{ width: 150 }} value={status} onChange={e => setStatus(e.target.value)}><option value="">All</option>{["AVAILABLE", "ASSIGNED", "IN_REPAIR", "RETIRED"].map(s => <option key={s} value={s}>{label(s)}</option>)}</Select>
          <Input aria-label="Search" placeholder="Search tag, name or serial" style={{ maxWidth: 240 }} value={q} onChange={e => setQ(e.target.value)} />
        </div>
        {loading ? <div style={{ padding: 20 }}><SkeletonList rows={4} /></div> : failed ? <ErrorState message="Assets couldn't be loaded." onRetry={() => void load()} />
          : list.length === 0 ? <EmptyState title="No assets yet" text="Add equipment to start tracking who has what." />
          : list.map(a => (
            <button key={a.id} className="hd-row" onClick={() => setOpenId(a.id)}>
              <div className="hd-main"><b>{a.tag} · {a.name}</b><small>{label(a.category)}{a.holder ? ` · ${a.holder}` : ""}{a.warrantyUntil ? ` · warranty ${a.warrantyExpired ? "ended" : "to"} ${hDate(a.warrantyUntil)}` : ""}</small></div>
              <div className="hd-side">{a.holderInactive && <Badge tone="danger">Holder left</Badge>}{a.warrantySoon && <Badge tone="warning">Warranty soon</Badge>}<Badge tone={ASSET_TONE[a.status]}>{label(a.status)}</Badge></div>
            </button>))}
      </Card>
      {editing && <AssetForm asset={editing === "new" ? null : editing} onClose={() => setEditing(null)} onDone={() => { setEditing(null); void load(); }} />}
      {openId != null && <AssetModal asset={list.find(a => a.id === openId)!} onEdit={a => { setOpenId(null); setEditing(a); }} onClose={() => { setOpenId(null); void load(); }} />}
    </>
  );
}

function AssetForm({ asset, onClose, onDone }: { asset: Asset | null; onClose: () => void; onDone: () => void }) {
  const toast = useToast();
  const [f, setF] = useState({ tag: asset?.tag ?? "", name: asset?.name ?? "", category: asset?.category ?? "LAPTOP", serialNumber: asset?.serialNumber ?? "", purchaseDate: asset?.purchaseDate ?? "", warrantyUntil: asset?.warrantyUntil ?? "", notes: asset?.notes ?? "" });
  const [err, setErr] = useState(""); const [saving, setSaving] = useState(false);
  const save = async (e: FormEvent) => {
    e.preventDefault(); setErr("");
    if (!asset && f.tag.trim().length < 2) return setErr("Give the asset a tag, like LAP-001.");
    if (f.name.trim().length < 2) return setErr("Give the asset a name.");
    if (f.purchaseDate && f.warrantyUntil && f.warrantyUntil < f.purchaseDate) return setErr("The warranty can't end before the purchase date.");
    setSaving(true);
    try {
      const body = { name: f.name.trim(), category: f.category, serialNumber: f.serialNumber, purchaseDate: f.purchaseDate, warrantyUntil: f.warrantyUntil, notes: f.notes };
      if (asset) await svc.updateAsset(asset.id, body); else await svc.createAsset({ ...body, tag: f.tag.trim() });
      toast.success("Saved."); onDone();
    } catch (x) { setErr(errorMessage(x, "We couldn't save that asset.")); } finally { setSaving(false); }
  };
  return (
    <Modal open title={asset ? `Edit ${asset.tag}` : "Add asset"} onClose={onClose} dismissible={!saving}
      footer={<><Button variant="ghost" onClick={onClose} disabled={saving}>Cancel</Button><Button variant="primary" loading={saving} onClick={e => void save(e as unknown as FormEvent)}>Save</Button></>}>
      <form className="hd-form" onSubmit={save} noValidate>
        {err && <Alert tone="error">{err}</Alert>}
        <div className="hd-grid2">
          <Field label="Tag" required><Input disabled={!!asset} maxLength={40} value={f.tag} onChange={e => setF({ ...f, tag: e.target.value })} placeholder="LAP-001" /></Field>
          <Field label="Category"><Select value={f.category} onChange={e => setF({ ...f, category: e.target.value })}>{svc.ASSET_CATEGORIES.map(c => <option key={c} value={c}>{label(c)}</option>)}</Select></Field>
        </div>
        <Field label="Name" required><Input maxLength={120} value={f.name} onChange={e => setF({ ...f, name: e.target.value })} placeholder="ThinkPad T14" /></Field>
        <Field label="Serial number"><Input maxLength={80} value={f.serialNumber} onChange={e => setF({ ...f, serialNumber: e.target.value })} /></Field>
        <div className="hd-grid2">
          <Field label="Purchased"><Input type="date" value={f.purchaseDate} onChange={e => setF({ ...f, purchaseDate: e.target.value })} /></Field>
          <Field label="Warranty until"><Input type="date" value={f.warrantyUntil} onChange={e => setF({ ...f, warrantyUntil: e.target.value })} /></Field>
        </div>
        <Field label="Notes"><Textarea rows={3} maxLength={500} value={f.notes} onChange={e => setF({ ...f, notes: e.target.value })} /></Field>
      </form>
    </Modal>
  );
}

function AssetModal({ asset, onEdit, onClose }: { asset: Asset; onEdit: (a: Asset) => void; onClose: () => void }) {
  const toast = useToast();
  const [a, setA] = useState(asset); const [hist, setHist] = useState<AssetHistoryItem[]>([]); const [people, setPeople] = useState<OrgPerson[]>([]);
  const [who, setWho] = useState(""); const [note, setNote] = useState(""); const [busy, setBusy] = useState(false);
  const refresh = useCallback(async () => {
    const [l, h] = await Promise.all([svc.listAssets(), svc.assetHistory(asset.id)]);
    const fresh = l.find(x => x.id === asset.id); if (fresh) setA(fresh); setHist(h);
  }, [asset.id]);
  useEffect(() => { void refresh().catch(() => undefined); getChart().then(p => setPeople(p.filter(x => x.empId != null))).catch(() => undefined); }, [refresh]);
  const run = async (fn: () => Promise<unknown>, ok: string) => { setBusy(true); try { await fn(); toast.success(ok); setNote(""); setWho(""); await refresh(); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); } finally { setBusy(false); } };

  return (
    <Modal open title={`${a.tag} · ${a.name}`} description={`${label(a.category)}${a.serialNumber ? ` · ${a.serialNumber}` : ""}`} size="lg" onClose={onClose}
      footer={<Button variant="ghost" onClick={() => onEdit(a)}>Edit details</Button>}>
      <div className="hd-side" style={{ justifyContent: "flex-start", marginBottom: 10 }}>
        <Badge tone={ASSET_TONE[a.status]}>{label(a.status)}</Badge>{a.holder && <Badge tone={a.holderInactive ? "danger" : "accent"}>{a.holder}{a.holderInactive ? " (left)" : ""}</Badge>}
        {a.warrantyUntil && <Badge tone={a.warrantyExpired ? "danger" : a.warrantySoon ? "warning" : "neutral"}>Warranty {a.warrantyExpired ? "ended" : "to"} {hDate(a.warrantyUntil)}</Badge>}
      </div>
      {a.notes && <p className="hd-body">{a.notes}</p>}
      <div className="hd-form" style={{ marginTop: 14 }}>
        <Field label="Note (optional)"><Input maxLength={200} value={note} onChange={e => setNote(e.target.value)} placeholder="Condition, accessories, reason…" /></Field>
        {a.status === "AVAILABLE" && (
          <div className="hd-actions">
            <Select aria-label="Hand out to" style={{ maxWidth: 240 }} value={who} onChange={e => setWho(e.target.value)}><option value="">Hand out to…</option>{people.map(p => <option key={p.userId} value={p.empId!}>{p.name}</option>)}</Select>
            <Button variant="primary" disabled={!who || busy} onClick={() => void run(() => svc.assignAsset(a.id, Number(who), note), "Handed out.")}>Assign</Button>
            <Button variant="secondary" disabled={busy} onClick={() => void run(() => svc.setAssetStatus(a.id, "IN_REPAIR", note), "Marked in repair.")}>Send for repair</Button>
            <Button variant="ghost" disabled={busy} onClick={() => void run(() => svc.setAssetStatus(a.id, "RETIRED", note), "Retired.")}>Retire</Button>
          </div>)}
        {a.status === "ASSIGNED" && <div className="hd-actions"><Button variant="primary" disabled={busy} onClick={() => void run(() => svc.returnAsset(a.id, note), "Returned.")}>Mark as returned</Button></div>}
        {(a.status === "IN_REPAIR" || a.status === "RETIRED") && <div className="hd-actions"><Button variant="secondary" disabled={busy} onClick={() => void run(() => svc.setAssetStatus(a.id, "AVAILABLE", note), "Back in stock.")}>Back in stock</Button></div>}
      </div>
      <h4 style={{ margin: "18px 0 6px", fontSize: 13, color: "var(--text-2)" }}>History</h4>
      {hist.map(h => <div key={h.id} style={{ fontSize: 13, padding: "5px 0", borderTop: "1px solid var(--hairline)", color: "var(--text-2)" }}><b style={{ color: "var(--text-1)" }}>{label(h.action)}</b>{h.person ? ` · ${h.person}` : ""} · by {h.by} · {hTime(h.at)}{h.note ? ` — ${h.note}` : ""}</div>)}
    </Modal>
  );
}
