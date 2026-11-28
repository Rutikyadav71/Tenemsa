import { useEffect, useRef, useState, type ClipboardEvent, type KeyboardEvent } from "react";
import { LuMailCheck } from "react-icons/lu";
import { Alert, Button } from "../../../shared/ui";
import { errorMessage } from "../../../shared/lib/errors";

export interface Started { twoFactorRequired?: boolean; challengeId: string; maskedEmail: string; expiresInSeconds: number; resendAfterSeconds: number }

const LEN = 6;

/**
 * The second step: six boxes for the code we emailed. Handles paste, backspace and arrow keys, a resend countdown
 * and a clear message when the code is wrong, so the person never has to guess what to do next.
 */
export default function CodeStep({ started, onVerify, onResend, onBack, busyLabel = "Verifying…", submitLabel = "Verify and continue" }: {
  started: Started;
  onVerify: (code: string) => Promise<void>;
  onResend: () => Promise<Started | void>;
  onBack: () => void;
  busyLabel?: string; submitLabel?: string;
}) {
  const [digits, setDigits] = useState<string[]>(Array(LEN).fill(""));
  const [error, setError] = useState("");
  const [info, setInfo] = useState("");
  const [loading, setLoading] = useState(false);
  const [wait, setWait] = useState(started.resendAfterSeconds || 30);
  const refs = useRef<Array<HTMLInputElement | null>>([]);

  useEffect(() => { refs.current[0]?.focus(); }, []);
  useEffect(() => { if (wait <= 0) return; const t = setTimeout(() => setWait(w => w - 1), 1000); return () => clearTimeout(t); }, [wait]);

  const code = digits.join("");
  const setAt = (i: number, d: string) => setDigits(prev => { const n = [...prev]; n[i] = d; return n; });

  const submit = async (value = code) => {
    if (value.length < LEN) { setError("Enter all six digits."); return; }
    setLoading(true); setError("");
    try { await onVerify(value); }
    catch (e) { setError(errorMessage(e, "That code didn't work. Please try again.")); setDigits(Array(LEN).fill("")); refs.current[0]?.focus(); }
    finally { setLoading(false); }
  };

  const onInput = (i: number, raw: string) => {
    const d = raw.replace(/\D/g, "").slice(-1);
    setAt(i, d); setError("");
    if (d && i < LEN - 1) refs.current[i + 1]?.focus();
    if (d && i === LEN - 1) { const next = [...digits]; next[i] = d; if (next.every(Boolean)) void submit(next.join("")); }
  };
  const onKey = (i: number, e: KeyboardEvent<HTMLInputElement>) => {
    if (e.key === "Backspace" && !digits[i] && i > 0) { refs.current[i - 1]?.focus(); setAt(i - 1, ""); }
    if (e.key === "ArrowLeft" && i > 0) refs.current[i - 1]?.focus();
    if (e.key === "ArrowRight" && i < LEN - 1) refs.current[i + 1]?.focus();
    if (e.key === "Enter") { e.preventDefault(); void submit(); }
  };
  const onPaste = (e: ClipboardEvent<HTMLInputElement>) => {
    const t = e.clipboardData.getData("text").replace(/\D/g, "").slice(0, LEN);
    if (!t) return;
    e.preventDefault();
    const next = Array(LEN).fill("").map((_, k) => t[k] || "");
    setDigits(next); refs.current[Math.min(t.length, LEN - 1)]?.focus();
    if (t.length === LEN) void submit(t);
  };

  const resend = async () => {
    setError(""); setInfo("");
    try { const r = await onResend(); setInfo("A new code is on its way."); setWait((r && r.resendAfterSeconds) || 30); setDigits(Array(LEN).fill("")); refs.current[0]?.focus(); }
    catch (e) { setError(errorMessage(e, "We couldn't send another code right now.")); }
  };

  return (
    <div className="au-code">
      <div className="au-status" style={{ paddingBottom: 4 }}>
        <div className="big ok"><LuMailCheck size={26} /></div>
        <p className="sub" style={{ margin: 0 }}>We sent a 6-digit code to <b>{started.maskedEmail}</b>. It expires in {Math.max(1, Math.round(started.expiresInSeconds / 60))} minutes.</p>
      </div>
      {error && <Alert tone="error">{error}</Alert>}
      {info && !error && <Alert tone="info">{info}</Alert>}
      <div className="au-code-boxes" role="group" aria-label="Six digit code">
        {digits.map((d, i) => (
          <input key={i} ref={el => { refs.current[i] = el; }} className="au-code-box" inputMode="numeric" pattern="[0-9]*" autoComplete={i === 0 ? "one-time-code" : "off"}
            maxLength={1} value={d} aria-label={`Digit ${i + 1}`} aria-invalid={!!error}
            onChange={e => onInput(i, e.target.value)} onKeyDown={e => onKey(i, e)} onPaste={onPaste} onFocus={e => e.target.select()} />
        ))}
      </div>
      <Button type="button" variant="primary" block loading={loading} onClick={() => void submit()}>{loading ? busyLabel : submitLabel}</Button>
      <div className="au-switch" style={{ marginTop: 12 }}>
        <button type="button" className="au-link" disabled={wait > 0} onClick={resend} style={{ background: "none", border: 0, padding: 0, cursor: wait > 0 ? "default" : "pointer", opacity: wait > 0 ? .6 : 1 }}>
          {wait > 0 ? `Send a new code in ${wait}s` : "Send a new code"}
        </button>
        <button type="button" className="au-link" onClick={onBack} style={{ background: "none", border: 0, padding: 0, cursor: "pointer" }}>Use a different account</button>
      </div>
      <p className="au-captcha-hint" style={{ textAlign: "center" }}>Can't find it? Check your spam folder.</p>
    </div>
  );
}
