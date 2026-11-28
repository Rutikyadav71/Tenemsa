import { useCallback, useEffect, useState, type FormEvent, type ReactNode } from "react";
import { LuPencil } from "react-icons/lu";
import { Alert, Button, Card } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";

/** Edit state for one card: open, draft, saving, error. `save` throws to show its message in the card. */
export function useEditor<T>(initial: () => T, save: (draft: T) => Promise<void>, openRequest?: number) {
  const [editing, setEditing] = useState(false);
  const [draft, setDraft] = useState<T>(initial);
  const [error, setError] = useState("");
  const [saving, setSaving] = useState(false);
  const start = useCallback(() => { setDraft(initial()); setError(""); setEditing(true); }, [initial]);
  useEffect(() => { if (openRequest) start(); /* eslint-disable-next-line react-hooks/exhaustive-deps */ }, [openRequest]);
  const submit = async (e?: FormEvent) => {
    e?.preventDefault();
    setSaving(true); setError("");
    try { await save(draft); setEditing(false); }
    catch (err) { setError(errorMessage(err, "We couldn't save that. Please try again.")); }
    finally { setSaving(false); }
  };
  return { editing, draft, setDraft, error, saving, start, cancel: () => setEditing(false), submit };
}

interface Props {
  id: string; icon: ReactNode; title: string; tag?: ReactNode;
  canEdit: boolean; editor: Pick<ReturnType<typeof useEditor<unknown>>, "editing" | "error" | "saving" | "start" | "cancel" | "submit">;
  view: ReactNode; form: ReactNode; editLabel?: string;
}

/** A profile card with a "view" body and an inline "edit" form. Saving one card never touches the others. */
export default function EditableCard({ id, icon, title, tag, canEdit, editor, view, form, editLabel = "Edit" }: Props) {
  return (
    <Card className="pr-card" id={`pr-${id}`}>
      <header className="pr-card-head">
        <h3>{icon}{title}</h3>
        {tag}
        {canEdit && !editor.editing && <Button size="sm" variant="ghost" icon={<LuPencil size={14} aria-hidden="true" />} onClick={editor.start} aria-label={`${editLabel} ${title.toLowerCase()}`}>{editLabel}</Button>}
      </header>
      {editor.editing ? (
        <form onSubmit={editor.submit} className="pr-form" noValidate>
          {editor.error && <Alert tone="error">{editor.error}</Alert>}
          {form}
          <div className="pr-form-actions">
            <Button variant="ghost" onClick={editor.cancel} disabled={editor.saving}>Cancel</Button>
            <Button variant="primary" type="submit" loading={editor.saving}>Save</Button>
          </div>
        </form>
      ) : view}
    </Card>
  );
}
