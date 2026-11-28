import { useCallback, useEffect, useState } from "react";
import { Badge, Card, CardHeader, EmptyState, PageHeader, SkeletonList, Tabs } from "../../../shared/ui";
import { can } from "../../../shared/lib/roles";
import TicketsTab from "./TicketsTab";
import AssetsTab from "./AssetsTab";
import * as svc from "../services/helpdeskService";
import { ASSET_TONE, hDate, label, type Asset } from "../services/helpdeskService";
import "./helpdesk.css";

type Tab = "tickets" | "mine" | "register";

/** Tickets for everyone; admins and HR also work the queue and keep the asset register. */
export default function HelpdeskPage() {
  const agent = can("company:manage", "user:update");
  const [tab, setTab] = useState<Tab>("tickets");
  const tabs = [{ id: "tickets" as Tab, label: agent ? "Tickets" : "My tickets" }, { id: "mine" as Tab, label: "My assets" }, ...(agent ? [{ id: "register" as Tab, label: "Asset register" }] : [])];
  return (
    <div className="hd-page">
      <PageHeader title="Helpdesk" subtitle="Ask for help, and see the equipment you've been given." />
      <Tabs label="Helpdesk" value={tab} onChange={setTab} tabs={tabs} />
      {tab === "tickets" ? <TicketsTab agent={agent} /> : tab === "mine" ? <MyAssets /> : <AssetsTab />}
    </div>
  );
}

function MyAssets() {
  const [list, setList] = useState<Asset[] | null>(null); const [failed, setFailed] = useState(false);
  const load = useCallback(() => { setFailed(false); svc.myAssets().then(setList).catch(() => setFailed(true)); }, []);
  useEffect(() => { load(); }, [load]);
  return (
    <Card pad={false}>
      <CardHeader title="My assets" subtitle="Equipment assigned to you. Tell your admin if something is wrong." />
      {failed ? <EmptyState title="Couldn't load your assets" text="Please try again in a moment." /> : !list ? <div style={{ padding: 20 }}><SkeletonList rows={2} /></div>
        : list.length === 0 ? <EmptyState title="Nothing assigned" text="Equipment you are given will show up here." />
        : <div className="hd-mine">{list.map(a => (
          <div className="hd-stat" key={a.id}><b style={{ fontSize: 15 }}>{a.name}</b><span>{a.tag} · {label(a.category)}{a.serialNumber ? ` · ${a.serialNumber}` : ""}</span>
            <div className="hd-side" style={{ justifyContent: "flex-start", marginTop: 8 }}><Badge tone={ASSET_TONE[a.status]}>{label(a.status)}</Badge>{a.assignedAt && <small style={{ color: "var(--text-3)" }}>since {hDate(a.assignedAt)}</small>}</div></div>))}</div>}
    </Card>
  );
}
