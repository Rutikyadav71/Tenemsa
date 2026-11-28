/**
 * Feedback page for any signed-in user: send the Tenemsa team a 1-5 star rating, a category and a message (at least 10 characters),
 * and track the status of what you sent before. It lands in the Tenemsa team's in-app inbox, never in anyone's email.
 */
import { useCallback, useEffect, useState, type FormEvent } from "react";
import { useLocation } from "react-router-dom";
import { LuBug, LuHeart, LuLightbulb, LuMessageCircleQuestion, LuStar } from "react-icons/lu";
import { Badge, Button, Card, CardHeader, EmptyState, ErrorState, Field, PageHeader, Select, SkeletonList, Textarea, useToast } from "../../../shared/ui";
import type { Tone } from "../../../shared/ui";
import { AREAS, myFeedback, submitFeedback, type FeedbackCategory, type FeedbackStatus, type MyFeedback } from "../services/feedbackService";
import "./feedback.css";

const KINDS: Array<{ id: FeedbackCategory; label: string; hint: string; icon: typeof LuStar }> = [
  { id: "IDEA", label: "Idea", hint: "Something that would make Tenemsa better", icon: LuLightbulb },
  { id: "PROBLEM", label: "Problem", hint: "Something is broken or confusing", icon: LuBug },
  { id: "PRAISE", label: "Praise", hint: "Something you like", icon: LuHeart },
  { id: "QUESTION", label: "Question", hint: "You're not sure how to do something", icon: LuMessageCircleQuestion },
];
const RATING_WORDS = ["", "Poor", "Needs work", "Okay", "Good", "Excellent"];
const STATUS: Record<FeedbackStatus, { label: string; tone: Tone }> = {
  NEW: { label: "Sent", tone: "neutral" }, READ: { label: "Seen by the team", tone: "info" },
  PLANNED: { label: "Planned", tone: "accent" }, DONE: { label: "Done", tone: "success" }, DECLINED: { label: "Not planned", tone: "warning" },
};
const areaLabel = (a: string) => AREAS.find(x => x[0] === a)?.[1] || a;

/** Tell the Tenemsa team what to improve and what to add. It lands in their inbox, never in anyone's email. */
export default function FeedbackPage() {
  const toast = useToast();
  const { pathname } = useLocation();
  const [rating, setRating] = useState(0);
  const [hover, setHover] = useState(0);
  const [category, setCategory] = useState<FeedbackCategory>("IDEA");
  const [area, setArea] = useState("GENERAL");
  const [message, setMessage] = useState("");
  const [wanted, setWanted] = useState("");
  const [sending, setSending] = useState(false);
  const [errors, setErrors] = useState<{ rating?: string; message?: string }>({});
  const [list, setList] = useState<MyFeedback[] | null>(null);
  const [failed, setFailed] = useState(false);

  const load = useCallback(() => { setFailed(false); myFeedback().then(setList).catch(() => setFailed(true)); }, []);
  useEffect(load, [load]);

  const submit = async (e: FormEvent) => {
    e.preventDefault();
    const next: typeof errors = {};
    if (!rating) next.rating = "Choose a rating from 1 to 5 stars.";
    if (message.trim().length < 10) next.message = "Tell us a little more: at least 10 characters.";
    setErrors(next);
    if (Object.keys(next).length) return;
    setSending(true);
    try {
      const r = await submitFeedback({ rating, category, area, message: message.trim(), wantedFeatures: wanted.trim() || undefined, pagePath: pathname });
      toast.success(r.message);
      setRating(0); setMessage(""); setWanted(""); setCategory("IDEA"); setArea("GENERAL");
      load();
    } catch (err) { toast.fail(err, "We couldn't send your feedback."); }
    finally { setSending(false); }
  };

  const shown = hover || rating;

  return (
    <div className="fb-page">
      <PageHeader title="Feedback" subtitle="Tell the Tenemsa team what works, what doesn't and what you wish existed. People read every message." />
      <div className="fb-grid">
        <Card>
          <CardHeader title="Share your feedback" subtitle="It goes straight to the Tenemsa team. Your name and company are included so they can follow up in the app." />
          <form onSubmit={submit} noValidate className="fb-form">
            <Field label="How is Tenemsa working for you?" required error={errors.rating}>
              <div className="fb-stars" role="radiogroup" aria-label="Rating" onMouseLeave={() => setHover(0)}>
                {[1, 2, 3, 4, 5].map(n => (
                  <button key={n} type="button" role="radio" aria-checked={rating === n} aria-label={`${n} star${n > 1 ? "s" : ""}: ${RATING_WORDS[n]}`}
                    className={`fb-star${n <= shown ? " on" : ""}`} onMouseEnter={() => setHover(n)} onFocus={() => setHover(n)} onBlur={() => setHover(0)} onClick={() => { setRating(n); setErrors(x => ({ ...x, rating: undefined })); }}>
                    <LuStar size={30} />
                  </button>
                ))}
                <span className="fb-word" aria-live="polite">{RATING_WORDS[shown]}</span>
              </div>
            </Field>

            <fieldset className="fb-kinds"><legend>What kind of feedback is it?</legend>
              {KINDS.map(k => (
                <label key={k.id} className={`fb-kind${category === k.id ? " on" : ""}`}>
                  <input type="radio" name="kind" checked={category === k.id} onChange={() => setCategory(k.id)} />
                  <k.icon size={18} aria-hidden="true" /><b>{k.label}</b><small>{k.hint}</small>
                </label>
              ))}
            </fieldset>

            <Field label="Which part is it about?"><Select value={area} onChange={e => setArea(e.target.value)}>{AREAS.map(([v, l]) => <option key={v} value={v}>{l}</option>)}</Select></Field>
            <Field label="What should we improve?" required error={errors.message} hint={`${message.length} / 4000`}>
              <Textarea rows={5} maxLength={4000} value={message} placeholder="Be as specific as you can: what you were trying to do and what happened." onChange={e => { setMessage(e.target.value); setErrors(x => ({ ...x, message: undefined })); }} />
            </Field>
            <Field label="What would you like us to add?" hint="Optional. Features, reports, integrations, anything you wish existed.">
              <Textarea rows={3} maxLength={2000} value={wanted} onChange={e => setWanted(e.target.value)} />
            </Field>
            <div className="tn-form-actions"><Button type="submit" loading={sending}>Send feedback</Button></div>
          </form>
        </Card>

        <Card>
          <CardHeader title="Your feedback" subtitle="Replies from the team and what happened to each idea show up here." />
          {failed ? <ErrorState message="We couldn't load your feedback." onRetry={load} /> : !list ? <SkeletonList rows={3} /> : list.length === 0
            ? <EmptyState title="Nothing sent yet" text="Your feedback and the team's replies will appear here." />
            : <ul className="fb-list">{list.map(f => (
              <li key={f.id} className="fb-item">
                <div className="fb-item-head">
                  <span className="fb-mini-stars" aria-label={`${f.rating} out of 5`}>{"★".repeat(f.rating)}<i>{"★".repeat(5 - f.rating)}</i></span>
                  <Badge tone={STATUS[f.status].tone}>{STATUS[f.status].label}</Badge>
                </div>
                <p className="fb-msg">{f.message}</p>
                {f.wantedFeatures && <p className="fb-wish"><b>Wish:</b> {f.wantedFeatures}</p>}
                {f.reply && <blockquote className="fb-reply"><b>Tenemsa team</b>{f.reply}</blockquote>}
                <small className="fb-meta">{KINDS.find(k => k.id === f.category)?.label} · {areaLabel(f.area)} · {new Date(f.createdAt).toLocaleDateString(undefined, { day: "numeric", month: "short", year: "numeric" })}</small>
              </li>))}</ul>}
        </Card>
      </div>
    </div>
  );
}
