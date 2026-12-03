/**
 * Home page demo video, built to load without jank:
 *  - the box has a fixed 16:9 shape from the first paint, so nothing jumps when the video arrives;
 *  - a tiny blurred preview (inlined) and a shimmer show instantly, then the sharp poster fades in over them;
 *  - no video bytes are fetched until the box is near the screen, and then only when the connection is good (and never with Data Saver);
 *  - the video is only shown once it is really playing, so people never see a black flash;
 *  - it pauses when scrolled out of view, shows a calm message if it cannot load, and offers the next step when it ends.
 */
import { useCallback, useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { LuPlay, LuRotateCcw } from "react-icons/lu";
import Reveal from "./Reveal";

const BASE = "/media/tenemsa-demo-v3";
const POSTER = "/media/tenemsa-demo-v3-poster.webp";
const LQIP = "data:image/jpeg;base64,/9j//gAQTGF2YzYwLjMxLjEwMgD/2wBDAAgMDA4MDhAQEBAQEBMSExQUFBMTExMUFBQVFRUZGRkVFRUUFBUVGBgZGRscGxoaGRocHB4eHiQkIiIqKiszMz7/xAB3AAACAwEBAQAAAAAAAAAAAAAAAgUEAwcGAQEAAgMBAAAAAAAAAAAAAAAAAAQCBQEDEAACAgEDAwMFAQAAAAAAAAABAgAREgMxIZFhoQSBonLCQUITIxEAAgICAgIDAQEAAAAAAAAAAAECETEhEgNRkWFBcSIT/8AAEQgAEgAgAwESAAISAAMSAP/aAAwDAQACEQMRAD8A6tzLWr6NWbIFxe+LONvpYS3Fl3SSrT/UmcCbjfk0RGZaDsndcb+QYRjpIdPD/Srv9763cybS8EP9Hy5a9KvRlX9tElFJUP8AzI3Zm7nH7QBFFaSYjP3DHrZJm8vhGXyds7p0JT/iOiwvEh9OwWNnk3zl4snxIvY09pY0Mymihc3Z6GERAvQCEAADHU2hqbScchHJw7MB2YIv8z6d40BTvIPJ/9k=";
const TITLE = "See Tenemsa in action";
const DESCRIPTION = "A two-minute tour of Tenemsa: create a workspace, set up the company, invite and onboard an employee, plan work on a project board and let AI draft tasks, plus a look at the RAG knowledge base, LLM integration, AI agent, OAuth app connections and ML service.";

type Phase = "idle" | "loading" | "playing" | "ended" | "error";

/** True when it is polite to start downloading a large file before the person asks for it. */
function goodConnection(): boolean {
  const c = (navigator as Navigator & { connection?: { saveData?: boolean; effectiveType?: string } }).connection;
  if (!c) return true;
  if (c.saveData) return false;
  return !c.effectiveType || c.effectiveType === "4g";
}

export default function DemoVideo() {
  const box = useRef<HTMLDivElement | null>(null);
  const video = useRef<HTMLVideoElement | null>(null);
  const [near, setNear] = useState(false);      // close to the screen: mount the video element (preload only on a good connection)
  const [posterOn, setPosterOn] = useState(false);
  const [phase, setPhase] = useState<Phase>("idle");
  const [warm, setWarm] = useState(false);

  // Mount the video element shortly before it scrolls into view; pause it when it leaves.
  useEffect(() => {
    const el = box.current;
    if (!el || typeof IntersectionObserver === "undefined") { setNear(true); return; }
    const io = new IntersectionObserver(entries => {
      for (const e of entries) {
        if (e.isIntersecting) { setNear(true); setWarm(goodConnection()); }
        else if (e.intersectionRatio === 0) video.current?.pause();
      }
    }, { rootMargin: "400px 0px" });
    io.observe(el);
    return () => io.disconnect();
  }, []);

  const play = useCallback(() => {
    const v = video.current;
    if (!v) return;
    setPhase(p => (p === "playing" ? p : "loading"));
    v.muted = false;
    v.play().catch(() => setPhase("error"));
  }, []);

  const replay = () => { const v = video.current; if (v) { v.currentTime = 0; play(); } };
  const retry = () => { const v = video.current; if (v) { setPhase("loading"); v.load(); play(); } };

  return (
    <section className="mk-section mk-demo" id="demo" aria-labelledby="demo-h">
      <Reveal>
        <h2 id="demo-h">{TITLE}</h2>
        <p className="mk-lead">From an empty company to a working team: sign up, set up, onboard, plan and let AI help, then a peek at what else is built in. Sample data, real screens.</p>
      </Reveal>
      <Reveal variant="zoom">
        <div className={`mk-vid mk-vid-${phase}`} ref={box} style={{ backgroundImage: `url(${LQIP})` }}>
          <div className="mk-vid-shimmer" aria-hidden="true" />
          <img className={`mk-vid-poster${posterOn ? " on" : ""}`} src={POSTER} width={1280} height={720} alt="" loading="lazy" decoding="async" onLoad={() => setPosterOn(true)} draggable={false} />
          {near && (
            <video ref={video} className="mk-vid-el" playsInline controls={phase === "playing" || phase === "ended"} controlsList="nodownload noremoteplayback" disablePictureInPicture
              preload={warm ? "auto" : "none"} aria-label={DESCRIPTION}
              onPlaying={() => setPhase("playing")} onWaiting={() => setPhase(p => (p === "playing" ? "loading" : p))}
              onEnded={() => setPhase("ended")} onError={() => setPhase(p => (p === "idle" ? p : "error"))}>
              <source src={`${BASE}.webm`} type="video/webm; codecs=vp9,opus" />
              <source src={`${BASE}.mp4`} type="video/mp4" />
            </video>
          )}
          {phase === "idle" && (
            <button type="button" className="mk-vid-play" onClick={play} onPointerEnter={() => near && setWarm(goodConnection() || warm)} aria-label={`Play: ${TITLE}`}>
              <span className="pill"><span className="pb"><LuPlay size={22} aria-hidden="true" /></span><span className="pl">Watch the demo</span></span>
            </button>
          )}
          {phase === "loading" && <div className="mk-vid-spin" role="status" aria-label="Loading video" />}
          {phase === "ended" && (
            <div className="mk-vid-end">
              <b>Ready to try it?</b>
              <div className="mk-cta">
                <Link className="tn-btn tn-btn-primary" to="/register">Create your workspace</Link>
                <button type="button" className="tn-btn tn-btn-secondary" onClick={replay}><LuRotateCcw size={16} aria-hidden="true" /> Watch again</button>
              </div>
            </div>
          )}
          {phase === "error" && (
            <div className="mk-vid-end" role="alert">
              <b>The video could not be loaded.</b>
              <span>Check your connection and try again.</span>
              <button type="button" className="tn-btn tn-btn-secondary" onClick={retry}>Try again</button>
            </div>
          )}
        </div>
      </Reveal>
      <ol className="mk-vid-steps" aria-label="What the video shows">
        <li>Create a workspace</li><li>Set up departments</li><li>Invite and onboard</li><li>Plan on a board</li><li>AI drafts tasks</li><li>And much more</li>
      </ol>
      <script type="application/ld+json" dangerouslySetInnerHTML={{ __html: JSON.stringify({
        "@context": "https://schema.org", "@type": "VideoObject", name: TITLE, description: DESCRIPTION,
        thumbnailUrl: `${location.origin}${POSTER}`, uploadDate: "2026-12-01", duration: "PT2M8S", contentUrl: `${location.origin}${BASE}.mp4`,
      }) }} />
    </section>
  );
}
