import Reveal from "./Reveal";

const QA = [
  ["Do I need to install anything?", "No. Tenemsa runs in the browser on any device. Your people sign in at your workspace address."],
  ["Can people see each other's information?", "Only what their role allows. Owners and admins manage access, and personal details such as private contact information stay hidden from colleagues."],
  ["Is the AI optional?", "Yes. The company switches it on or off, sets usage limits, and can see how much it has been used."],
  ["What happens to our data if we leave?", "It belongs to your company. Every company has its own separate database, so it can be exported or removed without touching anyone else."],
  ["Does it work on a phone?", "Yes. Every screen adapts to small screens, with a bottom bar for the places people use most."],
];

export default function Faq() {
  return (
    <section className="mk-section" aria-labelledby="faq">
      <Reveal><h2 id="faq">Questions</h2></Reveal>
      <div className="mk-faqs">
        {QA.map(([q, a], i) => (
          <Reveal key={q} delay={i * 50}><details className="mk-faq"><summary>{q}</summary><p style={{ padding: "0 16px 14px", margin: 0, color: "var(--text-2)", lineHeight: 1.6 }}>{a}</p></details></Reveal>
        ))}
      </div>
    </section>
  );
}
