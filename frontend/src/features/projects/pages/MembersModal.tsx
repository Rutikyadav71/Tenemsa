import { useEffect, useState } from "react";
import { Alert, Badge, Button, Field, Modal, Select, SkeletonList, useToast } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";
import * as svc from "../services/projectService";
import type { Person } from "../../../shared/types/models";
import type { ProjectMembers, ProjectRole } from "../services/projectService";

/** Who is in a project and what they may do. Everyone in the project can see the list; a lead or manager can change it. */
export default function MembersModal({ projectId, people, onClose, onChanged }: { projectId: number; people: Person[]; onClose: () => void; onChanged: () => void }) {
  const toast = useToast();
  const [data, setData] = useState<ProjectMembers | null>(null); const [busy, setBusy] = useState(false);
  const [emp, setEmp] = useState(""); const [role, setRole] = useState<ProjectRole>("MEMBER");
  useEffect(() => { svc.getMembers(projectId).then(setData).catch(x => { toast.error(errorMessage(x, "We couldn't load the members.")); onClose(); }); }, [projectId]); // eslint-disable-line react-hooks/exhaustive-deps

  const run = async (fn: () => Promise<ProjectMembers>, ok?: string) => {
    setBusy(true);
    try { setData(await fn()); if (ok) toast.success(ok); onChanged(); } catch (x) { toast.error(errorMessage(x, "That didn't work.")); } finally { setBusy(false); }
  };
  const inProject = new Set(data?.members.map(m => m.empId));
  const candidates = people.filter(p => !inProject.has(p.empId));

  return (
    <Modal open title="Project members" description="Choose who can see this project and what they can do." size="md" onClose={onClose}>
      {!data ? <SkeletonList rows={3} /> : (
        <div style={{ display: "grid", gap: 12 }}>
          <label style={{ display: "flex", gap: 8, alignItems: "center" }}>
            <input type="checkbox" checked={data.membersOnly} disabled={busy || !data.canManage} onChange={e => void run(() => svc.setAccess(projectId, e.target.checked), e.target.checked ? "Only members can see this project now." : "Everyone in the company can see this project now.")} />
            <span><b>Members only</b><small style={{ display: "block", color: "var(--text-3)" }}>{data.membersOnly ? "Only the people below, owners and admins can see this project." : "Everyone in the company can see this project. Turn this on to limit it to the people below."}</small></span>
          </label>
          {!data.canManage && <Alert tone="info">Only a project lead or a manager can change who is in the project.</Alert>}
          <div style={{ display: "grid", gap: 6 }}>
            {data.members.length === 0 && <small style={{ color: "var(--text-3)" }}>No one has been added yet.</small>}
            {data.members.map(m => (
              <div key={m.empId} style={{ display: "flex", gap: 8, alignItems: "center", flexWrap: "wrap" }}>
                <b style={{ flex: 1, minWidth: 120 }}>{m.name}</b>
                {data.canManage && !m.implicit ? (
                  <>
                    <Select aria-label={`Role of ${m.name}`} style={{ width: 120 }} value={m.role} disabled={busy} onChange={e => void run(() => svc.setMember(projectId, m.empId, e.target.value as ProjectRole))}>
                      {svc.PROJECT_ROLES.map(r => <option key={r.value} value={r.value}>{r.label}</option>)}
                    </Select>
                    <Button size="sm" variant="ghost" disabled={busy} onClick={() => void run(() => svc.removeMember(projectId, m.empId), "Removed.")}>Remove</Button>
                  </>
                ) : <Badge tone={m.role === "LEAD" ? "accent" : m.role === "VIEWER" ? "neutral" : "info"}>{svc.PROJECT_ROLES.find(r => r.value === m.role)?.label}{m.implicit ? " (project lead)" : ""}</Badge>}
              </div>))}
          </div>
          {data.canManage && (
            <div style={{ display: "flex", gap: 8, alignItems: "flex-end", flexWrap: "wrap" }}>
              <Field label="Add a person"><Select value={emp} onChange={e => setEmp(e.target.value)}><option value="">Choose…</option>{candidates.map(p => <option key={p.empId} value={p.empId}>{p.name}</option>)}</Select></Field>
              <Field label="Role" hint={svc.PROJECT_ROLES.find(r => r.value === role)?.hint}><Select value={role} onChange={e => setRole(e.target.value as ProjectRole)}>{svc.PROJECT_ROLES.map(r => <option key={r.value} value={r.value}>{r.label}</option>)}</Select></Field>
              <Button variant="primary" loading={busy} disabled={!emp} onClick={() => void run(() => svc.setMember(projectId, Number(emp), role), "Added.").then(() => setEmp(""))}>Add</Button>
            </div>)}
        </div>)}
    </Modal>
  );
}
