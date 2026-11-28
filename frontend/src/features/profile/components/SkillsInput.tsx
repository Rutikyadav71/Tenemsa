import { useState, type KeyboardEvent } from "react";
import { LuX } from "react-icons/lu";
import { Input } from "../../../shared/ui";

/** Type a skill and press Enter (or comma). Up to 15; repeats are ignored. */
export default function SkillsInput({ value, onChange, max = 15 }: { value: string[]; onChange: (v: string[]) => void; max?: number }) {
  const [text, setText] = useState("");
  const add = () => {
    const s = text.trim().replace(/,+$/, "").slice(0, 30);
    setText("");
    if (!s || value.length >= max || value.some(v => v.toLowerCase() === s.toLowerCase())) return;
    onChange([...value, s]);
  };
  const onKey = (e: KeyboardEvent) => {
    if (e.key === "Enter" || e.key === ",") { e.preventDefault(); add(); }
    else if (e.key === "Backspace" && !text && value.length) onChange(value.slice(0, -1));
  };
  return (
    <div>
      <div className="pr-chips-edit">
        {value.map(s => (
          <span className="pr-chip" key={s}>{s}
            <button type="button" aria-label={`Remove ${s}`} onClick={() => onChange(value.filter(v => v !== s))}><LuX size={12} aria-hidden="true" /></button>
          </span>
        ))}
      </div>
      <Input value={text} onChange={e => setText(e.target.value)} onKeyDown={onKey} onBlur={add} maxLength={31}
        placeholder={value.length >= max ? `That's the maximum (${max})` : "Type a skill, press Enter"} disabled={value.length >= max} />
    </div>
  );
}
