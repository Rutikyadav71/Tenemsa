/**
 * Marketing component that shows a product screenshot inside a browser frame, using the light or dark capture to match the current theme.
 */
import { useTheme } from "../../../shared/theme/ThemeProvider";

export type ShotName = "dashboard" | "people" | "board" | "leave" | "directory" | "assistant";

const ALT: Record<ShotName, string> = {
  dashboard: "The Tenemsa dashboard showing what needs attention, today's attendance and company numbers",
  people: "The employee list with search, filters, roles and departments",
  board: "A project board with To do, In progress, In review and Done columns",
  leave: "The leave decisions screen with Approve and Reject buttons and a note about who else is off",
  directory: "The people directory with a Message button on each person's card",
  assistant: "The AI assistant answering a question about leave balance",
};

/** A real capture of the product inside a browser frame. Picks the light or dark capture to match the theme. */
export default function Shot({ name, url = "northwind.tenemsa.app", priority = false, className = "", pan = false }:
  { name: ShotName; url?: string; priority?: boolean; className?: string; pan?: boolean }) {
  const { theme } = useTheme();
  return (
    <figure className={`mk-frame${pan ? " pan" : ""} ${className}`}>
      <div className="mk-frame-bar" aria-hidden="true"><i /><i /><i /><span>{url}</span></div>
      <img key={theme} src={`/site/${name}-${theme === "dark" ? "dark" : "light"}.webp`} width={1440} height={900} alt={ALT[name]}
        loading={priority ? "eager" : "lazy"} decoding="async" draggable={false} />
    </figure>
  );
}
