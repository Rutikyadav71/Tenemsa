/**
 * Plan pricing and limits for system administrators: edit each plan's price, user and AI token limits and trial days, choose the payment gateway,
 * and create a plan at the gateway. Price changes affect new subscribers only, and a gateway switch applies to new checkouts.
 */
import { useCallback, useEffect, useState } from "react";
import { api, errText, fmtNum } from "../api/client";
import { Alert, Badge, Button, Field, Input, Modal, PageHead, Skeleton } from "../components/ui";

interface Plan {
  code: string; name: string; description: string | null; pricePaise: number; maxUsers: number | null; monthlyAiTokens: number | null;
  maxConnections: number | null; contactOnly: boolean; trialDays: number; active: boolean; razorpayPlanId: string | null; stripePriceId: string | null; activeSubscriptions: number;
}
interface GatewayInfo { code: string; label: string; configured: boolean; active: boolean }
interface Overview { paymentsEnabled: boolean; activeGateway: string; gateways: GatewayInfo[]; plans: Plan[] }

const rupees = (paise: number) => (paise === 0 ? "Free" : `₹${(paise / 100).toLocaleString("en-IN")}`);

export default function Plans() {
  const [o, setO] = useState<Overview | null>(null), [err, setErr] = useState<string | null>(null), [ok, setOk] = useState<string | null>(null);
  const [edit, setEdit] = useState<Plan | null>(null), [busy, setBusy] = useState<string | null>(null);
  const load = useCallback(() => { api<Overview>("/api/platform/billing").then(setO).catch(e => setErr(errText(e))); }, []);
  useEffect(load, [load]);

  const label = o?.gateways.find(g => g.active)?.label ?? "the payment gateway";
  const ref = (p: Plan) => (o?.activeGateway === "STRIPE" ? p.stripePriceId : p.razorpayPlanId);

  const choose = async (code: string) => {
    setBusy("gateway"); setErr(null); setOk(null);
    try { setO(await api<Overview>("/api/platform/billing/gateway", { method: "PUT", body: { gateway: code } })); setOk("Payment gateway switched. New checkouts use it; existing subscriptions stay with the gateway that created them."); }
    catch (e) { setErr(errText(e)); } finally { setBusy(null); }
  };

  const sync = async (p: Plan) => {
    setBusy(p.code); setErr(null); setOk(null);
    try { setO(await api<Overview>(`/api/platform/billing/plans/${p.code}/sync`, { method: "POST" })); setOk(`${label} plan created for ${p.name}.`); }
    catch (e) { setErr(errText(e)); } finally { setBusy(null); }
  };

  return (
    <>
      <PageHead title="Plans" sub="What each plan costs and allows. Companies see these on their Plan & billing page." />
      {err && <Alert>{err}</Alert>}
      {ok && <Alert tone="success">{ok}</Alert>}
      {o && !o.paymentsEnabled && <Alert tone="info">{label} keys are not set on the server, so companies cannot pay online. You can still assign plans from a company's page.</Alert>}
      {o && (
        <section className="tn-card tn-card-pad" style={{ marginBottom: 16 }}>
          <b>Payment gateway</b>
          <p className="tn-hint" style={{ margin: "4px 0 10px" }}>Which provider takes payments for new subscriptions and top-ups. Keys live in the server settings.</p>
          <div style={{ display: "flex", gap: 8, flexWrap: "wrap" }}>
            {o.gateways.map(g => (
              <Button key={g.code} size="sm" variant={g.active ? "primary" : "secondary"} disabled={g.active || !g.configured || busy === "gateway"} onClick={() => choose(g.code)}>
                {g.label}{g.active ? " (active)" : !g.configured ? " (keys missing)" : ""}
              </Button>
            ))}
          </div>
        </section>
      )}
      {!o && !err && <Skeleton h={220} />}
      {o && (
        <section className="tn-card tn-card-pad" style={{ overflowX: "auto" }}>
          <table className="pc-table">
            <thead><tr><th>Plan</th><th>Price / month</th><th>People</th><th>AI tokens / month</th><th>Apps</th><th>Trial</th><th>Paying now</th><th>{label}</th><th /></tr></thead>
            <tbody>
              {o.plans.map(p => (
                <tr key={p.code}>
                  <td><b>{p.name}</b> <span style={{ opacity: .6 }}>{p.code}</span> {!p.active && <Badge tone="warning">Hidden</Badge>}</td>
                  <td>{p.contactOnly ? "Custom" : rupees(p.pricePaise)}</td>
                  <td>{p.maxUsers == null ? "No limit" : fmtNum(p.maxUsers)}</td>
                  <td>{p.monthlyAiTokens == null ? "No limit" : fmtNum(p.monthlyAiTokens)}</td>
                  <td>{p.maxConnections == null ? "No limit" : p.maxConnections}</td>
                  <td>{p.trialDays > 0 ? `${p.trialDays} days` : "—"}</td>
                  <td>{p.activeSubscriptions}</td>
                  <td>{p.contactOnly || p.pricePaise === 0 ? "—" : ref(p) ? <Badge tone="success">Ready</Badge> : <Badge>Made at first checkout</Badge>}</td>
                  <td style={{ whiteSpace: "nowrap" }}>
                    <Button size="sm" onClick={() => setEdit(p)}>Edit</Button>{" "}
                    {o.paymentsEnabled && !p.contactOnly && p.pricePaise > 0 && !ref(p) && <Button size="sm" loading={busy === p.code} onClick={() => sync(p)}>Create in {label}</Button>}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <p className="tn-hint">Changing a price affects new subscribers only. Existing subscribers keep the price they signed up at.</p>
        </section>
      )}
      {edit && <EditPlan plan={edit} onClose={() => setEdit(null)} onSaved={x => { setO(x); setEdit(null); setOk("Plan saved."); }} />}
    </>
  );
}

function EditPlan({ plan, onClose, onSaved }: { plan: Plan; onClose: () => void; onSaved: (o: Overview) => void }) {
  const [name, setName] = useState(plan.name), [desc, setDesc] = useState(plan.description ?? "");
  const [price, setPrice] = useState(String(plan.pricePaise / 100)), [users, setUsers] = useState(plan.maxUsers?.toString() ?? "");
  const [tok, setTok] = useState(plan.monthlyAiTokens?.toString() ?? ""), [conn, setConn] = useState(plan.maxConnections?.toString() ?? "");
  const [trial, setTrial] = useState(String(plan.trialDays ?? 0)), [active, setActive] = useState(plan.active), [busy, setBusy] = useState(false), [err, setErr] = useState<string | null>(null);
  const save = async () => {
    setBusy(true); setErr(null);
    try {
      onSaved(await api<Overview>(`/api/platform/billing/plans/${plan.code}`, { method: "PUT", body: {
        name, description: desc, pricePaise: Math.round(Number(price || 0) * 100),
        maxUsers: users === "" ? null : Number(users), monthlyAiTokens: tok === "" ? 0 : Number(tok), maxConnections: conn === "" ? null : Number(conn), trialDays: Number(trial || 0), active } }));
    } catch (e) { setErr(errText(e)); setBusy(false); }
  };
  return (
    <Modal title={`Edit ${plan.name}`} onClose={onClose} footer={<><Button onClick={onClose}>Cancel</Button><Button variant="primary" loading={busy} onClick={save}>Save</Button></>}>
      {err && <Alert>{err}</Alert>}
      <div style={{ display: "grid", gap: 12 }}>
        <Field label="Name"><Input value={name} onChange={e => setName(e.target.value)} maxLength={60} /></Field>
        <Field label="Short description"><Input value={desc} onChange={e => setDesc(e.target.value)} maxLength={250} /></Field>
        <Field label="Price per month (₹)" hint="0 for free or custom plans."><Input type="number" min={0} value={price} onChange={e => setPrice(e.target.value)} /></Field>
        <Field label="Most people" hint="Empty means no limit."><Input type="number" min={1} value={users} onChange={e => setUsers(e.target.value)} placeholder="No limit" /></Field>
        <Field label="AI tokens per month" hint="Empty means no limit."><Input type="number" min={0} value={tok} onChange={e => setTok(e.target.value)} placeholder="No limit" /></Field>
        <Field label="Connected apps"><Input type="number" min={0} value={conn} onChange={e => setConn(e.target.value)} placeholder="No limit" /></Field>
        <Field label="Free trial (days)" hint="0 for no trial. Each company gets one trial, on its first subscription."><Input type="number" min={0} max={90} value={trial} onChange={e => setTrial(e.target.value)} /></Field>
        <label style={{ display: "flex", gap: 8, alignItems: "center" }}><input type="checkbox" checked={active} onChange={e => setActive(e.target.checked)} /> Show on companies' billing page</label>
      </div>
    </Modal>
  );
}
