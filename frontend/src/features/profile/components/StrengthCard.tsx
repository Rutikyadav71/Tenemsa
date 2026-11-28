import { LuArrowRight, LuPartyPopper } from "react-icons/lu";
import { Card } from "../../../shared/ui";
import type { Completeness } from "../types";

/** "Profile strength": what is still missing, as buttons that jump straight to the right card. */
export default function StrengthCard({ c, onPick }: { c: Completeness; onPick: (section: string) => void }) {
  if (c.percent >= 100) {
    return <Card className="pr-strength pr-strength-done"><LuPartyPopper size={20} aria-hidden="true" /><div><b>Your profile is complete</b><span>Colleagues can find everything they need.</span></div></Card>;
  }
  return (
    <Card className="pr-strength">
      <div className="pr-strength-head"><b>Make your profile stronger</b><span>{c.percent}% done</span></div>
      <ul>
        {c.missing.slice(0, 4).map(m => (
          <li key={m.key}><button type="button" onClick={() => onPick(m.section)}>{m.label}<LuArrowRight size={14} aria-hidden="true" /></button></li>
        ))}
      </ul>
      {c.missing.length > 4 && <small>and {c.missing.length - 4} more</small>}
    </Card>
  );
}
