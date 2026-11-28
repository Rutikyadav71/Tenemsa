import { useEffect, useRef, useState, type ReactNode } from "react";
import { LuCalendarCheck, LuCheck, LuIdCard, LuKanban, LuMessagesSquare, LuSparkles } from "react-icons/lu";
import Reveal from "./Reveal";

interface Story { id: string; icon: ReactNode; title: string; text: string; steps: string[] }

const STORIES: Story[] = [
  { id: "leave", icon: <LuCalendarCheck size={18} />, title: "Take time off without chasing anyone",
    text: "Leave is a small, clear workflow: you ask, your manager decides, and everybody can see the result.",
    steps: ["Open Apply for leave from the menu or the dashboard", "Choose the dates and add a short reason", "Your manager approves or declines, and you get a notification"] },
  { id: "projects", icon: <LuKanban size={18} />, title: "Move work across the board",
    text: "Projects have a board for the sprint and a backlog for what comes next.",
    steps: ["Create a project and add tasks to the backlog", "Start a sprint and pull tasks onto the board", "Drag a task to the next column as it progresses"] },
  { id: "chat", icon: <LuMessagesSquare size={18} />, title: "Talk to anyone in the company",
    text: "Message a colleague straight from their profile, or share a file in the same conversation.",
    steps: ["Open People and find a colleague", "Press Message on their card to jump into the chat", "Type, attach a file or reply to a message"] },
  { id: "ai", icon: <LuSparkles size={18} />, title: "Ask Tenemsa AI instead of searching",
    text: "Ask about your own leave and attendance, or about company documents. Answers show where they came from.",
    steps: ["Open Tenemsa AI or Ask documents", "Type a question the way you would ask a colleague", "Check the source shown under the answer"] },
  { id: "people", icon: <LuIdCard size={18} />, title: "Keep your profile current",
    text: "A complete profile helps people find you. Private details are only visible to you and HR.",
    steps: ["Open My profile and look at the strength ring", "Edit one card at a time: photo, about, skills, contact", "Use \"How others see me\" to check what colleagues see"] },
];

/** Small looping pictures, one per story. Plain CSS animation; they restart each time the story changes. */
function Visual({ id }: { id: string }) {
  switch (id) {
    case "leave": return (
      <div className="mk-vis mk-vis-leave">
        <div className="row"><small>From</small><b>Mon 14 Dec</b></div>
        <div className="row"><small>To</small><b>Wed 16 Dec</b></div>
        <div className="row"><small>Reason</small><b>Family event</b></div>
        <span className="btn">Send request</span>
        <div className="chip pending"><i /> Waiting for approval</div>
        <div className="chip ok"><LuCheck size={14} /> Approved by your manager</div>
      </div>);
    case "projects": return (
      <div className="mk-vis mk-vis-board">
        <div><small>To do</small><span className="t t1" /><span className="t t2" /><span className="t mover" /></div>
        <div><small>In progress</small><span className="t t3" /></div>
        <div><small>Done</small><span className="t t4" /></div>
      </div>);
    case "chat": return (
      <div className="mk-vis mk-vis-chat">
        <span className="m them">Can you share the sprint report?</span>
        <span className="m me">Sure, sending it now.</span>
        <span className="m file">sprint-report.pdf</span>
        <span className="m them typing"><i /><i /><i /></span>
      </div>);
    case "ai": return (
      <div className="mk-vis mk-vis-ai">
        <span className="m me">How many leave days do I have left?</span>
        <span className="m think"><i /><i /><i /></span>
        <span className="m ans">You have 12 days left this year.<em>Source: your leave balance</em></span>
      </div>);
    default: return (
      <div className="mk-vis mk-vis-people">
        <div className="ring"><svg viewBox="0 0 80 80" aria-hidden="true"><circle cx="40" cy="40" r="34" className="tr" /><circle cx="40" cy="40" r="34" className="bar" /></svg><span>AM</span><b>85%</b></div>
        <strong>Aarav Mehta</strong><small>Software engineer</small>
        <div className="skills"><span>Java</span><span>React</span><span>SQL</span></div>
        <span className="btn">Message</span>
      </div>);
  }
}

/**
 * "How to use it": a scroll-driven walkthrough. On wide screens the picture stays in view and changes as each
 * story scrolls past; on phones each story shows its own picture. Each story says what to press, in order.
 */
export default function UseStories({ heading = "Learn it by seeing it" }: { heading?: string }) {
  const [active, setActive] = useState(0);
  const refs = useRef<(HTMLElement | null)[]>([]);
  useEffect(() => {
    if (typeof IntersectionObserver === "undefined") return;
    const io = new IntersectionObserver(entries => {
      entries.forEach(e => { if (e.isIntersecting) setActive(Number((e.target as HTMLElement).dataset.i)); });
    }, { rootMargin: "-42% 0px -42% 0px" });
    refs.current.forEach(r => r && io.observe(r));
    return () => io.disconnect();
  }, []);
  return (
    <section className="mk-section mk-stories" aria-labelledby="use">
      <Reveal><h2 id="use">{heading}</h2><p className="mk-lead">Five things people do every day, and exactly how to do them.</p></Reveal>
      <div className="mk-story-grid">
        <div className="mk-story-list">
          {STORIES.map((s, i) => (
            <article key={s.id} data-i={i} ref={el => { refs.current[i] = el; }} className={`mk-story${active === i ? " on" : ""}`}>
              <span className="mk-story-ic" aria-hidden="true">{s.icon}</span>
              <h3>{s.title}</h3>
              <p>{s.text}</p>
              <ol>{s.steps.map(st => <li key={st}>{st}</li>)}</ol>
              <div className="mk-story-inline"><Visual id={s.id} /></div>
            </article>
          ))}
        </div>
        <div className="mk-story-stage" aria-hidden="true">
          <div className="mk-stage-card" key={STORIES[active].id}>
            <div className="mk-stage-bar"><i /><i /><i /><span>{STORIES[active].title.split(" ").slice(0, 3).join(" ")}</span></div>
            <Visual id={STORIES[active].id} />
          </div>
          <div className="mk-dots">{STORIES.map((s, i) => <i key={s.id} className={i === active ? "on" : ""} />)}</div>
        </div>
      </div>
    </section>
  );
}
