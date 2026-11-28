/**
 * Controls the start-up screen that index.html shows (the Tenemsa logo animation).
 *
 * It stays up until three things are true: the app has rendered, nothing has asked it to wait (a page that is
 * still downloading), and the entrance animation has had time to play. A hard limit keeps it from ever being stuck.
 * It is shown once per browser tab: index.html hides it straight away on later loads in the same tab.
 */
const MIN_MS = 1800;   // long enough for the logo animation to finish once
const MAX_MS = 9000;   // never keep anyone waiting longer than this

const started = performance.now();
let holds = 0;
let ready = false;
let finished = false;

function finish() {
  if (finished) return;
  finished = true;
  try { sessionStorage.setItem("tenemsa-boot", "1"); } catch { /* it simply shows again next time */ }
  const el = document.getElementById("boot");
  if (!el) return;
  el.classList.add("bt-done");                         // the bar fills to the end
  window.setTimeout(() => {
    el.classList.add("bt-out");                         // then the whole screen fades away
    window.setTimeout(() => el.remove(), 700);
  }, 280);
}

function maybeFinish() {
  if (finished || !ready || holds > 0) return;
  const skipped = document.documentElement.classList.contains("bt-skip");
  const wait = skipped ? 0 : Math.max(0, MIN_MS - (performance.now() - started));
  window.setTimeout(() => { if (holds === 0) finish(); }, wait);
}

/** Ask the start-up screen to wait (for example while a page's code downloads). Always pair with bootRelease. */
export function bootHold() { holds += 1; }
export function bootRelease() { holds = Math.max(0, holds - 1); maybeFinish(); }

/** Call once the first render has been handed to the browser. Waits for the fonts so text does not jump. */
export function bootReady() {
  const go = () => requestAnimationFrame(() => requestAnimationFrame(() => { ready = true; maybeFinish(); }));
  const fonts = (document as Document & { fonts?: { ready: Promise<unknown> } }).fonts;
  if (fonts?.ready) fonts.ready.then(go, go); else go();
}

window.setTimeout(finish, MAX_MS);
