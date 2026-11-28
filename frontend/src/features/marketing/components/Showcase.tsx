/**
 * Public marketing scroll story: text steps scroll past while one browser frame stays fixed and swaps to the matching product screenshot.
 * On narrow screens each step shows its own screenshot underneath instead.
 */
import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { LuArrowRight } from "react-icons/lu";
import Shot, { type ShotName } from "./Shot";
import Reveal from "./Reveal";

interface Item { id: ShotName; kicker: string; title: string; text: string; points: string[]; link: { to: string; label: string }; url: string }

const ITEMS: Item[] = [
  { id: "dashboard", kicker: "Start the day", title: "Everything that needs you, in one place", url: "northwind.tenemsa.app/dashboard",
    text: "The dashboard puts what is waiting for you first: requests to approve, overdue tasks, today's check-in. Every number opens the screen where you can act on it.",
    points: ["Needs-your-attention list with the button that deals with each item", "Company and personal numbers that count up and link through", "Charts that draw as you scroll to them"], link: { to: "/how-it-works", label: "How the day runs" } },
  { id: "people", kicker: "People", title: "One list for everyone, with the right access", url: "northwind.tenemsa.app/employees",
    text: "Add people or invite them by email. Search, filter by department or role, and jump from a name to their profile or straight into a chat.",
    points: ["Owner, Admin, HR, Manager, Employee and Intern roles", "Invite by email, they set their own password", "Remove access at any time"], link: { to: "/how-it-works", label: "See the roles" } },
  { id: "board", kicker: "Projects", title: "Boards, sprints and a backlog", url: "northwind.tenemsa.app/projects/APP",
    text: "Plan a sprint, drag work across the board and see who owns what. Overdue items stand out, and meeting notes can become tasks.",
    points: ["Filter by sprint, search by label, or show only your work", "Priorities, due dates and story points on every card", "AI report on how the project is going"], link: { to: "/how-it-works", label: "Run a sprint" } },
  { id: "leave", kicker: "Leave", title: "Decisions with the context to make them", url: "northwind.tenemsa.app/team-leaves",
    text: "Managers see requests from their team with a warning when other people are off on the same days. Approve in one click, or reject with a short reason.",
    points: ["Clash warnings before you approve", "Reasons are sent back to the person", "Balances and history stay with the employee"], link: { to: "/how-it-works", label: "How leave works" } },
  { id: "directory", kicker: "Together", title: "Find a colleague and say hello", url: "northwind.tenemsa.app/people",
    text: "A directory with roles, locations and work mode. The Message button on each card opens a chat with that person straight away.",
    points: ["Profiles people fill in themselves, with privacy controls", "Birthdays and work anniversaries, only if shared", "Direct messages and file sharing built in"], link: { to: "/how-it-works", label: "Profiles and chat" } },
  { id: "assistant", kicker: "Tenemsa AI", title: "Ask, draft and summarise with your own data", url: "northwind.tenemsa.app/assistant",
    text: "Ask about your leave and attendance, draft messages, or turn meeting notes into tasks. It only sees what you are allowed to see, and the company controls how much it is used.",
    points: ["Answers show which records they came from", "Switched on by the company, off whenever they choose", "Usage is counted so costs stay predictable"], link: { to: "/how-it-works", label: "AI, step by step" } },
];

/**
 * Scroll story: the text steps scroll past on the left while one browser frame stays put and swaps to the matching real screen.
 * On narrow screens each step shows its own screen underneath instead.
 */
export default function Showcase({ heading = "See it working" }: { heading?: string }) {
  const [active, setActive] = useState(0);
  const refs = useRef<(HTMLElement | null)[]>([]);
  useEffect(() => {
    if (typeof IntersectionObserver === "undefined") return;
    const io = new IntersectionObserver(es => {
      for (const e of es) if (e.isIntersecting) setActive(Number((e.target as HTMLElement).dataset.i));
    }, { rootMargin: "-45% 0px -45% 0px" });
    refs.current.forEach(r => r && io.observe(r));
    return () => io.disconnect();
  }, []);
  return (
    <section className="mk-section mk-show" aria-labelledby="show">
      <Reveal><h2 id="show">{heading}</h2><p className="mk-lead">Real screens from a Tenemsa workspace, with made-up people and data.</p></Reveal>
      <div className="mk-show-grid">
        <div className="mk-show-steps">
          {ITEMS.map((it, i) => (
            <article key={it.id} data-i={i} ref={el => { refs.current[i] = el; }} className={`mk-show-step${active === i ? " on" : ""}`}>
              <span className="mk-kicker">{it.kicker}</span>
              <h3>{it.title}</h3>
              <p>{it.text}</p>
              <ul>{it.points.map(p => <li key={p}>{p}</li>)}</ul>
              <Link className="mk-arrow" to={it.link.to}>{it.link.label} <LuArrowRight size={15} aria-hidden="true" /></Link>
              <div className="mk-show-inline"><Shot name={it.id} url={it.url} /></div>
            </article>
          ))}
        </div>
        <div className="mk-show-stage" aria-hidden="false">
          <div className="mk-show-sticky">
            <div className="mk-show-layers">
              {ITEMS.map((it, i) => <div key={it.id} className={`mk-layer${active === i ? " on" : ""}`} aria-hidden={active !== i}><Shot name={it.id} url={it.url} /></div>)}
            </div>
            <div className="mk-dots" aria-hidden="true">{ITEMS.map((it, i) => <i key={it.id} className={active === i ? "on" : ""} />)}</div>
          </div>
        </div>
      </div>
    </section>
  );
}
