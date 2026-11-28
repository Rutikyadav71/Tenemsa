/**
 * One-to-one conversation view: message history, sending (live over the websocket) with attachments up to 10 MB, replies, emoji reactions, starring,
 * deleting and read ticks. Attachments are fetched with the login token, and deleted messages are soft-deleted on the server.
 */
import React, { useCallback, useEffect, useRef, useState, type MouseEvent as ReactMouseEvent } from "react";
import axiosInstance from "../../../shared/api/axiosInstance";
import { sendMessage, uploadAttachment, saveAttachment, fetchAttachmentBlob, errorText, MAX_ATTACHMENT_BYTES } from "../services/chatService";
import type { ChatMessage, ChatRoleTag, ChatUser } from "../../../shared/types/models";
import "../chat.css";

/* ── Helpers ─────────────────────────────────────────────────────────── */
const AV = ["#6366f1", "#2dd4bf", "#22c55e", "#f59e0b", "#ef4444", "#a78bfa", "#38bdf8", "#fb923c"];
const getColor = (n?: string | null) => AV[(n?.charCodeAt(0) || 0) % AV.length];
/* Initials colour: the avatar hue mixed with the text colour, so it stays readable in light and dark. */
const softInk = (c: string) => `color-mix(in srgb, ${c} 60%, var(--text-1))`;
/* One-line, safe text for the reply header (the header uses : and ] as separators). */
const cleanQuote = (t: string, n = 60) => t.replace(/[[\]\r\n]+/g, " ").replace(/\s+/g, " ").trim().slice(0, n);
const getInitials = (n?: string | null) => n?.split(" ").map(x => x[0]).join("").toUpperCase().slice(0, 2) || "?";
const fmtSz = (b?: number) => { const n = Number(b) || 0; return n < 1024 ? n + "B" : n < 1048576 ? (n / 1024).toFixed(1) + "KB" : (n / 1048576).toFixed(1) + "MB"; };
const EMOJIS = ["😀", "😂", "😊", "😍", "🤔", "😎", "😭", "😡", "👍", "👎", "🙏", "🔥", "💯", "❤️", "✨", "🎉", "🎯", "⚡", "💡", "🚀", "😅", "🥳", "🤝", "👏", "💪", "😴", "😬", "🫡", "🙌", "🤑"];
const REACTIONS = ["👍", "❤️", "😂", "😮", "😢", "🙏"];

/* Icons */
const I = {
  send: <svg width="17" height="17" fill="none" viewBox="0 0 24 24"><line x1="22" y1="2" x2="11" y2="13" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" /><polygon points="22 2 15 22 11 13 2 9 22 2" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" strokeLinejoin="round" /></svg>,
  emoji: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="1.8" /><path d="M8 14s1.5 2 4 2 4-2 4-2M9 9h.01M15 9h.01" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /></svg>,
  imgIc: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><rect x="3" y="3" width="18" height="18" rx="2" stroke="currentColor" strokeWidth="1.8" /><circle cx="8.5" cy="8.5" r="1.5" stroke="currentColor" strokeWidth="1.6" /><polyline points="21 15 16 10 5 21" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" /></svg>,
  fileIc: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /><polyline points="14 2 14 8 20 8" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /></svg>,
  reply: <svg width="14" height="14" fill="none" viewBox="0 0 24 24"><polyline points="9 17 4 12 9 7" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" /><path d="M20 18v-2a4 4 0 0 0-4-4H4" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /></svg>,
  copy: <svg width="14" height="14" fill="none" viewBox="0 0 24 24"><rect x="9" y="9" width="13" height="13" rx="2" stroke="currentColor" strokeWidth="1.8" /><path d="M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /></svg>,
  trash: <svg width="14" height="14" fill="none" viewBox="0 0 24 24"><polyline points="3 6 5 6 21 6" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /><path d="M19 6l-1 14H6L5 6M10 11v6M14 11v6M9 6V4h6v2" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" /></svg>,
  download: <svg width="14" height="14" fill="none" viewBox="0 0 24 24"><path d="M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4M7 10l5 5 5-5M12 15V3" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" /></svg>,
  star: <svg width="14" height="14" fill="none" viewBox="0 0 24 24"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" /></svg>,
  starF: <svg width="14" height="14" fill="#f59e0b" viewBox="0 0 24 24"><polygon points="12 2 15.09 8.26 22 9.27 17 14.14 18.18 21.02 12 17.77 5.82 21.02 7 14.14 2 9.27 8.91 8.26 12 2" stroke="#f59e0b" strokeWidth="1.8" /></svg>,
  info: <svg width="14" height="14" fill="none" viewBox="0 0 24 24"><circle cx="12" cy="12" r="10" stroke="currentColor" strokeWidth="1.8" /><path d="M12 8h.01M12 12v4" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /></svg>,
  close: <svg width="13" height="13" fill="none" viewBox="0 0 24 24"><path d="M18 6L6 18M6 6l12 12" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /></svg>,
  pdf: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" stroke="currentColor" strokeWidth="1.8" /><path d="M14 2v6h6M9 15h6M9 11h6M9 19h6" stroke="currentColor" strokeWidth="1.8" /></svg>,
  word: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" stroke="currentColor" strokeWidth="1.8" /><path d="M14 2v6h6M9 15h6M9 11h6" stroke="currentColor" strokeWidth="1.8" /></svg>,
  xls: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" stroke="currentColor" strokeWidth="1.8" /><path d="M14 2v6h6M8 12h8v8H8z" stroke="currentColor" strokeWidth="1.8" /></svg>,
  ppt: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" stroke="currentColor" strokeWidth="1.8" /><path d="M14 2v6h6" stroke="currentColor" strokeWidth="1.8" /><circle cx="12" cy="14" r="3" stroke="currentColor" strokeWidth="1.8" /></svg>,
  vid: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><rect x="2" y="3" width="20" height="14" rx="2" stroke="currentColor" strokeWidth="1.8" /><path d="M2 12h20M7 3v14M17 3v14M22 7l-5 5 5 5V7z" stroke="currentColor" strokeWidth="1.8" /></svg>,
  aud: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M9 18V5l12-2v13" stroke="currentColor" strokeWidth="1.8" /><circle cx="6" cy="18" r="3" stroke="currentColor" strokeWidth="1.8" /><circle cx="18" cy="16" r="3" stroke="currentColor" strokeWidth="1.8" /></svg>,
  zip: <svg width="20" height="20" fill="none" viewBox="0 0 24 24"><path d="M14 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V8z" stroke="currentColor" strokeWidth="1.8" /><path d="M14 2v6h6M10 12h4v4h-4zM12 8v4" stroke="currentColor" strokeWidth="1.8" /></svg>,
};

/* File type → color + label */
function getFileType(mime = "", name = "") {
  const ext = (name.split(".").pop() || "").toLowerCase();
  if (mime.includes("pdf") || ext === "pdf") return { color: "#dc2626", lbl: "PDF", icon: I.pdf };
  if (mime.includes("word") || ["doc", "docx"].includes(ext)) return { color: "#2563eb", lbl: "DOC", icon: I.word };
  if (mime.includes("sheet") || ["xls", "xlsx"].includes(ext)) return { color: "#16a34a", lbl: "XLS", icon: I.xls };
  if (mime.includes("presentation") || ["ppt", "pptx"].includes(ext)) return { color: "#ea580c", lbl: "PPT", icon: I.ppt };
  if (mime.startsWith("video/") || ["mp4", "mov", "avi"].includes(ext)) return { color: "#7c3aed", lbl: "VID", icon: I.vid };
  if (mime.startsWith("audio/") || ["mp3", "wav"].includes(ext)) return { color: "#0891b2", lbl: "AUD", icon: I.aud };
  if (["zip", "rar", "7z", "gz"].includes(ext)) return { color: "#854d0e", lbl: "ZIP", icon: I.zip };
  return { color: "#64748b", lbl: "FILE", icon: I.fileIc };
}

/* Parse file message — handles both old [FILE:name:url] and new [FILE:name:mime:size:url] */
interface ParsedFile { name: string; mime: string; size: number; url: string; }

function parseFile(text?: string): ParsedFile | null {
  if (!text?.startsWith("[FILE:")) return null;
  const inner = text.slice(6, text.length - 1);    // strip [FILE: and ]
  const httpsIdx = inner.indexOf("https://");
  if (httpsIdx < 0) return null;
  const url = inner.slice(httpsIdx);
  const meta = inner.slice(0, httpsIdx).replace(/:$/, ""); // trim trailing colon
  const parts = meta.split(":");
  const name = parts[0] || "file";
  const mime = parts.length >= 3 ? parts[1] : "application/octet-stream";
  const size = parts.length >= 3 ? Number(parts[2]) : 0;
  return { name, mime, size, url };
}

/* Download a file properly */
/* Download a file properly with blob approach to preserve filename/extension */
async function downloadFile(url: string, filename: string) {
  try {
    const res = await fetch(url);
    if (!res.ok) throw new Error("Fetch failed");
    const blob = await res.blob();
    const bUrl = window.URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = bUrl;
    a.download = filename;
    document.body.appendChild(a);
    a.click();
    document.body.removeChild(a);
    window.URL.revokeObjectURL(bUrl);
  } catch {
    // Fallback if CORS or fetch fails
    const a = document.createElement("a");
    a.href = url;
    a.download = filename;
    a.target = "_blank";
    a.rel = "noopener noreferrer";
    document.body.appendChild(a);
    a.click();
    setTimeout(() => document.body.removeChild(a), 100);
  }
}

/* One attachment, from either the new server-side fields or an old [FILE:...] message */
interface AttInfo { id?: number; name: string; mime: string; size: number; url?: string; }

function attOf(m: ChatMessage): AttInfo | null {
  if (m.attachmentId) return { id: m.attachmentId, name: m.attachmentName || "file", mime: m.attachmentType || "", size: Number(m.attachmentSize) || 0 };
  const f = parseFile(m.message);
  return f ? { name: f.name, mime: f.mime, size: f.size, url: f.url } : null;
}
const isImageAtt = (a: AttInfo | null) => !!a && a.mime.startsWith("image/");
/* The text of a message without its reply header */
const plainText = (t?: string | null) => (t || "").replace(/^\[REPLY:[^\]]*\]/, "");

function saveAtt(a: AttInfo) {
  if (a.id) return saveAttachment(a.id, a.name);
  if (a.url) return downloadFile(a.url, a.name);
  return Promise.resolve();
}

/* Blob URLs of attachment images already loaded in this session (the file needs the login token to fetch) */
const imageCache = new Map<number, string>();
async function imageUrl(id: number): Promise<string> {
  const hit = imageCache.get(id);
  if (hit) return hit;
  const url = URL.createObjectURL(await fetchAttachmentBlob(id));
  imageCache.set(id, url);
  return url;
}

function AuthImage({ id, name, onOpen }: { id: number; name: string; onOpen: (url: string) => void }) {
  const [url, setUrl] = useState<string | null>(imageCache.get(id) ?? null);
  const [failed, setFailed] = useState(false);
  useEffect(() => {
    let live = true;
    if (!url) imageUrl(id).then(u => { if (live) setUrl(u); }).catch(() => { if (live) setFailed(true); });
    return () => { live = false; };
  }, [id]);
  if (failed) return <div className="img-missing">Image unavailable</div>;
  if (!url) return <div className="img-skeleton" />;
  return <img src={url} alt={name} className="chat-img" onClick={() => onOpen(url)} />;
}

/* File card — WhatsApp styled: type tile, original file name, type + size, download */
function FileCard({ info, isMine }: { info: AttInfo; isMine: boolean }) {
  const ft = getFileType(info.mime, info.name);
  const [busy, setBusy] = useState(false);
  const [err, setErr] = useState(false);
  const download = async () => {
    setBusy(true); setErr(false);
    try { await saveAtt(info); } catch { setErr(true); } finally { setBusy(false); }
  };
  return (
    <div className="file-card" onClick={download} role="button" title={`Download ${info.name}`}>
      <div className="file-tile" style={{ background: `${ft.color}22`, border: `1px solid ${ft.color}44`, color: ft.color }}>
        {ft.icon}
        <span className="file-tile-lbl">{ft.lbl}</span>
      </div>
      <div className="file-meta">
        <div className="file-name" title={info.name}>{info.name}</div>
        <div className="file-sub">
          {err ? <span style={{ color: "#fca5a5" }}>Download failed, tap to retry</span>
            : <><span>{ft.lbl}</span><span style={{ opacity: .5 }}>•</span><span>{info.size ? fmtSz(info.size) : "File"}</span></>}
        </div>
      </div>
      <button className="file-dl" onClick={e => { e.stopPropagation(); download(); }} title="Download" disabled={busy}>
        {busy ? <span className="mini-spin" /> : I.download}
      </button>
    </div>
  );
}

/* Message content — renders text / image / file correctly */
function MsgContent({ msg, isMine, msgRefs, onOpenImage }: { msg: ChatMessage; isMine: boolean; msgRefs: React.MutableRefObject<Map<number, HTMLElement>>; onOpenImage: (url: string, name: string) => void }) {
  const raw = msg.message || "";
  if (msg.status === "DELETED" || raw === "[deleted]" || (!raw && !msg.attachmentId)) return <span style={{ fontStyle: "italic", opacity: 0.4, fontSize: 12 }}>Message deleted</span>;

  // Strip reply prefix to get the actual text
  let text = raw, replyFrom = "", replyPreview = "", replyToId: number | null = null;
  const rm = raw.match(/^\[REPLY:(.+?):(.+?):(\d+)?\](.*)/s);
  const rm2 = rm ? rm : raw.match(/^\[REPLY:(.+?):(.+?)\](.*)/s);
  if (rm) { replyFrom = rm[1]; replyPreview = rm[2]; replyToId = rm[3] ? Number(rm[3]) : null; text = rm[4]; }
  else if (rm2) { replyFrom = rm2[1]; replyPreview = rm2[2]; text = rm2[3]; }

  const isImg = text.match(/^https?:\/\/.+\.(jpg|jpeg|png|gif|webp)(\?.*)?$/i) ||
    (text.includes("res.cloudinary.com") && text.includes("/image/"));
  const att = isImg ? null : attOf({ ...msg, message: text });
  const attImage = isImageAtt(att);

  return (
    <>
      {replyFrom && (
        <div className="msg-rq" role="button" tabIndex={0}
          onClick={() => {
            if (replyToId && msgRefs?.current) {
              const el = msgRefs.current.get(replyToId);
              el?.scrollIntoView({ behavior: "smooth", block: "center" });
              el?.classList.add("msg-highlight");
              setTimeout(() => el?.classList.remove("msg-highlight"), 2000);
            }
          }}>
          <div className="msg-rq-name">{replyFrom}</div>
          <div className="msg-rq-text">{replyPreview}</div>
        </div>
      )}
      {isImg ? (
        <img src={text} alt="image" className="chat-img" onClick={() => onOpenImage(text, "image")} />
      ) : att ? (
        <>
          {attImage && att.id
            ? <AuthImage id={att.id} name={att.name} onOpen={url => onOpenImage(url, att.name)} />
            : <FileCard info={att} isMine={isMine} />}
          {text.trim() && !(!att.id && parseFile(text)) && <div className="att-caption">{text}</div>}
        </>
      ) : (
        <span style={{ whiteSpace: "pre-wrap", wordBreak: "break-word" }}>{text}</span>
      )}
    </>
  );
}

/* Avatar */
function UAvatar({ user, size = 32, onClick }: { user?: ChatUser | null; size?: number; onClick?: () => void }) {
  const c = getColor(user?.name || "");
  return (
    <div style={{
      width: size, height: size, borderRadius: "50%", flexShrink: 0, overflow: "hidden",
      background: `${c}22`, color: softInk(c), display: "flex", alignItems: "center", justifyContent: "center",
      fontSize: size * 0.34, fontWeight: 700, fontFamily: "'Outfit',sans-serif",
      cursor: onClick ? "pointer" : "default"
    }}
      onClick={onClick}>
      {user?.profileImageUrl
        ? <img src={user.profileImageUrl} alt={user.name}
          style={{ width: "100%", height: "100%", objectFit: "cover", display: "block", borderRadius: "50%" }} />
        : getInitials(user?.name)
      }
    </div>
  );
}

/* Profile popup */
function ProfilePopup({ user, onClose }: { user?: ChatUser | null; onClose: () => void }) {
  const c = getColor(user?.name || "");
  return (
    <div className="ppbg" onClick={onClose}>
      <div className="pp" onClick={e => e.stopPropagation()}>
        <div className="pp-banner" style={{ background: `linear-gradient(135deg,${c}44,${c}18)` }} />
        <div className="pp-body">
          <div className="pp-av" style={{ background: user?.profileImageUrl ? "transparent" : `${c}22`, color: softInk(c) }}>
            {user?.profileImageUrl
              ? <img src={user.profileImageUrl} alt={user.name}
                style={{ width: "100%", height: "100%", objectFit: "cover", borderRadius: "50%" }} />
              : getInitials(user?.name)}
          </div>
          <div className="pp-name">{user?.name}</div>
          <div style={{ fontSize: 12, color: user?.role === "ADMIN" ? "var(--accent-light)" : "var(--text-3)", marginTop: 3 }}>
            {user?.role === "ADMIN" ? "Administrator" : `${user?.department || "Employee"} · #${user?.id}`}
          </div>
          <div style={{ marginTop: 16 }}>
            {([
              { l: "Role", v: user?.role === "ADMIN" ? "Admin" : "Employee" },
              user?.role !== "ADMIN" && { l: "Department", v: user?.department || "—" },
              user?.role !== "ADMIN" && { l: "Employee ID", v: `#${user?.id}` },
              { l: "Email", v: user?.email || "—" },
            ] as (false | { l: string; v: string })[]).filter((r): r is { l: string; v: string } => r !== false).map(r => (
              <div className="pp-row" key={r.l}>
                <span className="pp-lbl">{r.l}</span>
                <span className="pp-val">{r.v}</span>
              </div>
            ))}
          </div>
          <button onClick={onClose}
            style={{
              width: "100%", marginTop: 14, padding: "9px", background: "var(--bg-hover)",
              border: "1px solid var(--border-bright)", borderRadius: 8,
              color: "var(--text-2)", cursor: "pointer", fontSize: 13, fontWeight: 500
            }}>
            Close
          </button>
        </div>
      </div>
    </div>
  );
}

/* Message Info popup — real data */
interface MsgInfoPopupProps {
  msg: ChatMessage; selectedUser?: ChatUser | null; currentUserId: number;
  currentUserRole: ChatRoleTag | null; onClose: () => void;
}

function MsgInfoPopup({ msg, selectedUser, currentUserId, currentUserRole, onClose }: MsgInfoPopupProps) {
  const isMine = Number(msg.senderId) === Number(currentUserId) && msg.senderRole === currentUserRole;
  const ts = msg.timestamp ? new Date(msg.timestamp) : null;
  const fmtTs = (t: Date | null) => t ? t.toLocaleString("en-IN", { weekday: "short", month: "short", day: "numeric", year: "numeric", hour: "2-digit", minute: "2-digit", second: "2-digit" }) : "—";
  const rawText = msg.message || "";
  let preview = rawText;
  if (rawText === "[deleted]") preview = "[deleted]";
  else if (msg.attachmentId) preview = `📎 ${msg.attachmentName || "File"}${msg.attachmentSize ? " (" + fmtSz(msg.attachmentSize) + ")" : ""}`;
  else if (rawText.startsWith("[FILE:")) { const f = parseFile(rawText); preview = f ? `📎 ${f.name}` : "[File]"; }
  else if (rawText.match(/^\[REPLY:/)) preview = rawText.replace(/^\[REPLY:.+?\]\n*/s, "").slice(0, 60);

  return (
    <div className="ppbg" onClick={onClose}>
      <div style={{
        background: "var(--bg-elevated)", border: "1px solid var(--border-bright)",
        borderRadius: 18, padding: 24, width: 310, maxWidth: "95vw", boxShadow: "0 20px 60px rgba(0,0,0,0.6)",
        animation: "popQ .18s ease"
      }} onClick={e => e.stopPropagation()}>
        <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 18 }}>
          <div style={{
            fontSize: 16, fontWeight: 700, color: "var(--text-1)", fontFamily: "'Outfit',sans-serif",
            display: "flex", alignItems: "center", gap: 8
          }}>
            {I.info} Message Info
          </div>
          <button onClick={onClose} style={{ background: "none", border: "none", color: "var(--text-3)", cursor: "pointer", display: "flex" }}>{I.close}</button>
        </div>
        {[
          { l: "From", v: isMine ? "You (me)" : selectedUser?.name },
          { l: "To", v: isMine ? selectedUser?.name : "You (me)" },
          { l: "Sent at", v: fmtTs(ts) },
          { l: "Status", v: msg.status === "READ" ? "✓✓ Read" : msg.status === "DELETED" ? "🗑 Deleted" : msg.status === "SENT" ? "✓ Sent" : "✓✓ Delivered" },
          { l: "Reaction", v: msg.reaction || "None" },
          { l: "Starred", v: msg.starred ? "⭐ Yes" : "No" },
          { l: "Content", v: preview },
        ].map(r => (
          <div key={r.l} style={{
            display: "flex", justifyContent: "space-between", alignItems: "flex-start",
            padding: "9px 0", borderBottom: "1px solid var(--border)", fontSize: 13
          }}>
            <span style={{ color: "var(--text-3)", flexShrink: 0, marginRight: 8 }}>{r.l}</span>
            <span style={{
              color: "var(--text-1)", fontWeight: 500, textAlign: "right",
              maxWidth: 180, overflow: "hidden", textOverflow: "ellipsis"
            }}>{r.v}</span>
          </div>
        ))}
        <button onClick={onClose}
          style={{
            width: "100%", marginTop: 14, padding: "9px", background: "var(--bg-hover)",
            border: "1px solid var(--border-bright)", borderRadius: 8,
            color: "var(--text-2)", cursor: "pointer", fontSize: 13, fontWeight: 500
          }}>
          Close
        </button>
      </div>
    </div>
  );
}

/* Starred messages side panel — fetches from backend */
interface StarredPanelProps {
  selectedUser?: ChatUser | null; currentUserId: number; currentUserRole: ChatRoleTag | null;
  onClose: () => void; onScrollTo: (id: number) => void; onUnstar: (id: number) => void;
}

function StarredPanel({ selectedUser, currentUserId, currentUserRole, onClose, onScrollTo, onUnstar }: StarredPanelProps) {
  const [starred, setStarred] = useState<ChatMessage[]>([]);
  const [loading, setLoading] = useState(true);
  useEffect(() => {
    if (!selectedUser) return;
    axiosInstance.get<ChatMessage[]>("/api/chat/starred", {
      params: { id1: currentUserId, role1: currentUserRole, id2: Number(selectedUser.id), role2: selectedUser.role }
    }).then(r => { setStarred(r.data || []); }).catch(() => { }).finally(() => setLoading(false));
  }, [selectedUser]);

  return (
    <div style={{ position: "fixed", inset: 0, zIndex: 5000, background: "rgba(0,0,0,0.55)", backdropFilter: "blur(4px)" }} onClick={onClose}>
      <div style={{
        position: "absolute", right: 0, top: 0, bottom: 0, width: 340, maxWidth: "100vw",
        background: "var(--bg-elevated)", borderLeft: "1px solid var(--border)",
        display: "flex", flexDirection: "column", animation: "slideInR .22s ease"
      }}
        onClick={e => e.stopPropagation()}>
        <div style={{ padding: "14px 16px", borderBottom: "1px solid var(--border)", display: "flex", alignItems: "center", gap: 8 }}>
          <span style={{ fontSize: 17 }}>{I.starF}</span>
          <span style={{ flex: 1, fontFamily: "'Outfit',sans-serif", fontSize: 15, fontWeight: 700, color: "var(--text-1)" }}>Starred Messages</span>
          <button onClick={onClose} style={{ background: "none", border: "none", color: "var(--text-3)", cursor: "pointer", display: "flex" }}>{I.close}</button>
        </div>
        <div style={{ flex: 1, overflowY: "auto", padding: 12 }}>
          {loading ? <div style={{ textAlign: "center", padding: "30px 0", color: "var(--text-3)" }}>Loading...</div>
            : starred.length === 0 ? <div style={{ textAlign: "center", color: "var(--text-3)", fontSize: 13, padding: "40px 0" }}>No starred messages</div>
              : starred.map(m => {
                const isMine = Number(m.senderId) === Number(currentUserId) && m.senderRole === currentUserRole;
                const fi = parseFile(m.message);
                const preview = m.message === "[deleted]" ? "[deleted]" : fi ? `📎 ${fi.name}` : plainText(m.message).slice(0, 80);
                const ts = m.timestamp ? new Date(m.timestamp).toLocaleString("en-IN", { month: "short", day: "numeric", hour: "2-digit", minute: "2-digit" }) : "";
                return (
                  <div key={m.id} onClick={() => { onScrollTo(m.id!); onClose(); }}
                    style={{
                      padding: "10px 12px", background: "var(--bg-surface)", borderRadius: 10, marginBottom: 8,
                      border: "1px solid var(--border)", cursor: "pointer", transition: "background .15s"
                    }}
                    onMouseEnter={e => e.currentTarget.style.background = "var(--bg-elevated)"}
                    onMouseLeave={e => e.currentTarget.style.background = "var(--bg-surface)"}>
                    <div style={{ fontSize: 11, color: isMine ? "var(--accent-light)" : "var(--text-3)", marginBottom: 4, fontWeight: 600, display: "flex", justifyContent: "space-between" }}>
                      <span>{isMine ? "You" : selectedUser?.name}</span>
                      <span style={{ color: "var(--text-3)", fontWeight: 400, display: "inline-flex", alignItems: "center", gap: 8 }}>
                        {ts}
                        <button className="star-off" title="Unstar" aria-label="Unstar message"
                          onClick={e => { e.stopPropagation(); setStarred(p => p.filter(x => x.id !== m.id)); onUnstar(m.id!); }}>{I.starF}</button>
                      </span>
                    </div>
                    <div style={{ fontSize: 13, color: "var(--text-1)" }}>{preview}</div>
                  </div>
                );
              })
          }
        </div>
      </div>
    </div>
  );
}

/* Context menu — all actions call backend */
interface ContextMenuProps {
  msg: ChatMessage; isMine: boolean; pos: { x: number; y: number }; onClose: () => void;
  onReply: () => void; onCopy: () => void; onDelete: () => void; onDownload: () => void;
  onReact: (emoji: string) => void; onStar: () => void; onInfo: () => void;
}

function ContextMenu({ msg, isMine, pos, onClose, onReply, onCopy, onDelete, onDownload, onReact, onStar, onInfo }: ContextMenuProps) {
  const ref = useRef<HTMLDivElement>(null);
  const [style, setStyle] = useState({ left: pos.x, top: pos.y, opacity: 0 });
  const text = msg.message || "";
  const fInfo = attOf(msg);
  const isImg = !fInfo && (text.includes("res.cloudinary.com") || text.match(/^https?:\/\/.+\.(jpg|jpeg|png|gif|webp)/i));
  const deleted = msg.status === "DELETED" || text === "[deleted]";

  useEffect(() => {
    const h = (e: MouseEvent) => { if (!ref.current?.contains(e.target as Node)) onClose(); };
    setTimeout(() => document.addEventListener("mousedown", h), 0);
    return () => document.removeEventListener("mousedown", h);
  }, []);

  useEffect(() => {
    if (!ref.current) return;
    const { width: mw, height: mh } = ref.current.getBoundingClientRect();
    const vw = window.innerWidth, vh = window.innerHeight;
    let x = pos.x, y = pos.y;
    if (x + mw > vw - 8) x = vw - mw - 8;
    if (y + mh > vh - 8) y = vh - mh - 8;
    if (x < 8) x = 8; if (y < 8) y = 8;
    setStyle({ left: x, top: y, opacity: 1 });
  }, [pos]);

  return (
    <>
      <div className="ctx-bd" onClick={onClose} />
      <div ref={ref} className="ctx-menu" style={{ position: "fixed", ...style }}>
        {/* Emoji reactions */}
        {!deleted && (
          <div className="ctx-reacts">
            {REACTIONS.map(r => (
              <button key={r} className={`ctx-r${msg.reaction === r ? " active" : ""}`}
                onClick={() => { onReact(r); onClose(); }} title={`React with ${r}`}>{r}</button>
            ))}
          </div>
        )}

        {!deleted && <div className="ctx-i" onClick={() => { onReply(); onClose(); }}>{I.reply} Reply</div>}
        {!deleted && plainText(text).trim() && !parseFile(text) && <div className="ctx-i" onClick={() => { onCopy(); onClose(); }}>{I.copy} Copy text</div>}
        {(fInfo || isImg) && !deleted && <div className="ctx-i" onClick={() => { onDownload(); onClose(); }}>{I.download} Download</div>}
        {!deleted && (
          <div className="ctx-i" onClick={() => { onStar(); onClose(); }}>
            {msg.starred ? I.starF : I.star} {msg.starred ? "Unstar message" : "Star message"}
          </div>
        )}
        {<div className="ctx-i" onClick={() => { onInfo(); onClose(); }}>{I.info} Info</div>}
        {isMine && !deleted && <><div className="ctx-sep" /><div className="ctx-i danger" onClick={() => { onDelete(); onClose(); }}>{I.trash} Delete</div></>}
      </div>
    </>
  );
}

/* ── Main ChatRoom ───────────────────────────────────────────────────── */
interface ChatRoomProps {
  currentUserId: number;
  currentUserRole: ChatRoleTag | null;
  selectedUser: ChatUser | null;
  incomingMessage: ChatMessage | null;
  onMessageSent?: () => void;
}

export default function ChatRoom({ currentUserId, currentUserRole, selectedUser, incomingMessage, onMessageSent }: ChatRoomProps) {
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [input, setInput] = useState("");
  const [showEmoji, setShowEmoji] = useState(false);
  const [sending, setSending] = useState(false);
  const [uploading, setUploading] = useState(false);
  const [replyTo, setReplyTo] = useState<ChatMessage | null>(null);
  const [ctx, setCtx] = useState<{ msg: ChatMessage; pos: { x: number; y: number } } | null>(null);
  const [infoMsg, setInfoMsg] = useState<ChatMessage | null>(null);
  const [showProfile, setShowProfile] = useState(false);
  const [showStarred, setShowStarred] = useState(false);
  const [pending, setPending] = useState<{ file: File; preview: string | null } | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [dragOver, setDragOver] = useState(false);
  const [lightbox, setLightbox] = useState<{ url: string; name: string } | null>(null);
  const lastIdRef = useRef<number | null>(null);

  const bottomRef = useRef<HTMLDivElement>(null);
  const inputRef = useRef<HTMLTextAreaElement>(null);
  const emojiRef = useRef<HTMLDivElement>(null);
  const imgRef = useRef<HTMLInputElement>(null);
  const fileRef = useRef<HTMLInputElement>(null);
  const msgRefs = useRef(new Map<number, HTMLElement>()); // id → DOM element
  const busyRef = useRef(0); // message actions in flight

  const fetchHistory = useCallback(async () => {
    if (!selectedUser) return;
    try {
      const res = await axiosInstance.get<ChatMessage[]>("/api/chat/history", {
        params: { id1: currentUserId, role1: currentUserRole, id2: Number(selectedUser.id), role2: selectedUser.role }
      });
      // A star/reaction/delete is still on its way to the server: showing this older copy would undo it for a moment.
      if (busyRef.current > 0) return;
      setMessages(res.data || []);
      await axiosInstance.put("/api/chat/read", null, {
        params: { senderId: Number(selectedUser.id), senderRole: selectedUser.role, receiverId: currentUserId, receiverRole: currentUserRole }
      }).catch(() => { });
    } catch (e) { console.error(e); }
  }, [selectedUser, currentUserId, currentUserRole]);

  useEffect(() => { if (!selectedUser) return; setMessages([]); setReplyTo(null); fetchHistory(); }, [selectedUser]);
  useEffect(() => { if (incomingMessage) fetchHistory(); }, [incomingMessage]);
  useEffect(() => {
    // Only jump to the bottom for a NEW message, not on every background refresh while reading older ones.
    const last = messages.length ? (messages[messages.length - 1].id ?? messages.length) : null;
    if (last !== lastIdRef.current) { lastIdRef.current = last; bottomRef.current?.scrollIntoView({ behavior: "smooth" }); }
  }, [messages]);
  // Read ticks: the other person reading does not push anything to us, so look again every few seconds.
  useEffect(() => {
    if (!selectedUser) return;
    const t = setInterval(() => { if (!document.hidden) fetchHistory(); }, 6000);
    return () => clearInterval(t);
  }, [fetchHistory, selectedUser]);
  useEffect(() => { if (!error) return; const t = setTimeout(() => setError(null), 7000); return () => clearTimeout(t); }, [error]);
  useEffect(() => () => { if (pending?.preview) URL.revokeObjectURL(pending.preview); }, [pending]);
  useEffect(() => {
    const h = (e: KeyboardEvent) => { if (e.key === "Escape") setLightbox(null); };
    window.addEventListener("keydown", h);
    return () => window.removeEventListener("keydown", h);
  }, []);

  useEffect(() => {
    const h = (e: MouseEvent) => { if (emojiRef.current && !emojiRef.current.contains(e.target as Node)) setShowEmoji(false); };
    document.addEventListener("mousedown", h);
    return () => document.removeEventListener("mousedown", h);
  }, []);

  /* Choose a file: it waits in a tray (like WhatsApp) until Send, so nothing is uploaded and then forgotten */
  const pickFile = (file?: File | null) => {
    if (!file) return;
    if (file.size === 0) { setError("That file is empty."); return; }
    if (file.size > MAX_ATTACHMENT_BYTES) { setError(`"${file.name}" is larger than 10 MB.`); return; }
    setError(null);
    setPending({ file, preview: file.type.startsWith("image/") ? URL.createObjectURL(file) : null });
    inputRef.current?.focus();
  };

  /* Send: the file (if any) is uploaded first, then the message that carries it */
  const doSend = async (text: string) => {
    if (!selectedUser || sending || uploading) return;
    if (!pending && !text?.trim()) return;
    setSending(true); setError(null);
    try {
      let attachmentId: number | undefined;
      if (pending) {
        setUploading(true);
        try { attachmentId = (await uploadAttachment(pending.file)).id; }
        finally { setUploading(false); }
      }
      let t = text.trim() ? text : "";
      if (replyTo) {
        const rt = cleanQuote(replyTo.attachmentId ? `📎 ${replyTo.attachmentName || "File"}` : (replyTo.message?.startsWith("[FILE:") ? "📎 File" : plainText(replyTo.message))) || "Message";
        const rName = cleanQuote(Number(replyTo.senderId) === Number(currentUserId) ? "You" : selectedUser.name, 40).replace(/:/g, " ") || "User";
        // Include original message ID for scroll-to on click
        t = `[REPLY:${rName}:${rt}:${replyTo.id || ""}]${t}`;
        setReplyTo(null);
      }
      sendMessage({ senderId: currentUserId, senderRole: currentUserRole!, receiverId: Number(selectedUser.id), receiverRole: selectedUser.role, message: t, attachmentId });
      setInput(""); setShowEmoji(false); setPending(null);
      if (inputRef.current) inputRef.current.style.height = "auto";
      setTimeout(() => { fetchHistory(); onMessageSent?.(); }, 400);
    } catch (e) {
      setError(errorText(e, "Couldn't send. Please try again."));
    } finally { setSending(false); inputRef.current?.focus(); }
  };

  /* Delete — calls backend soft-delete */
  const handleDelete = async (id?: number) => {
    try {
      await axiosInstance.delete(`/api/chat/message/${id}`);
      setMessages(p => p.map(m => m.id === id ? { ...m, message: "[deleted]", status: "DELETED" as const } : m));
    } catch (e) { console.error(e); }
  };

  /* Reaction — calls backend, updates state from response */
  const handleReact = async (msgId: number | undefined, emoji: string) => {
    busyRef.current++;
    try {
      const res = await axiosInstance.put(`/api/chat/message/${msgId}/react`, { reaction: emoji });
      setMessages(p => p.map(m => m.id === msgId ? { ...m, reaction: res.data.reaction || null } : m));
    } catch (e) { console.error(e); } finally { busyRef.current--; }
  };

  /* Star / unstar: say exactly what we want (not "toggle"), show it at once, undo if the server says no */
  const setStar = async (msgId: number | undefined, want: boolean) => {
    if (!msgId) return;
    busyRef.current++;
    setMessages(p => p.map(m => m.id === msgId ? { ...m, starred: want } : m));
    try {
      const res = await axiosInstance.put(`/api/chat/message/${msgId}/star`, { starred: want });
      setMessages(p => p.map(m => m.id === msgId ? { ...m, starred: !!res.data.starred } : m));
    } catch (e) {
      setMessages(p => p.map(m => m.id === msgId ? { ...m, starred: !want } : m));
      setError(errorText(e, "Couldn't update the star. Please try again."));
    } finally { busyRef.current--; }
  };
  const handleStar = (msgId?: number) => {
    const cur = messages.find(m => m.id === msgId);
    return setStar(msgId, !cur?.starred);
  };

  const handleCopy = (text?: string) => {
    const t = plainText(text);
    if (t && !t.startsWith("[FILE:")) navigator.clipboard?.writeText(t).catch(() => { });
  };

  const handleDownload = (msg: ChatMessage) => {
    const text = msg.message || "";
    const att = attOf(msg);
    if (att) saveAtt(att).catch(() => setError("Download failed. Please try again."));
    else if (text.startsWith("http")) window.open(text, "_blank");
  };

  const openCtx = (e: ReactMouseEvent, msg: ChatMessage) => {
    e.preventDefault(); e.stopPropagation();
    setCtx({ msg, pos: { x: e.clientX, y: e.clientY } });
  };

  const scrollToMsg = (id: number) => {
    const el = msgRefs.current.get(Number(id));
    if (el) {
      el.scrollIntoView({ behavior: "smooth", block: "center" });
      el.classList.add("msg-highlight");
      setTimeout(() => el.classList.remove("msg-highlight"), 2000);
    }
  };

  const groupByDate = (msgs: ChatMessage[]) => {
    const g: Record<string, ChatMessage[]> = {};
    msgs.forEach(m => {
      const d = m.timestamp ? new Date(m.timestamp).toLocaleDateString("en-IN", { weekday: "short", month: "short", day: "numeric" }) : "Today";
      if (!g[d]) g[d] = [];
      g[d].push(m);
    });
    return g;
  };

  if (!selectedUser) return (
    <div className="chat-empty">
      <svg width="60" height="60" fill="none" viewBox="0 0 24 24" style={{ opacity: 0.1 }}>
        <path d="M21 15a2 2 0 0 1-2 2H7l-4 4V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z" stroke="currentColor" strokeWidth="1.2" strokeLinecap="round" strokeLinejoin="round" />
      </svg>
      <div style={{ fontSize: 15, fontWeight: 500, color: "var(--text-2)" }}>Select a conversation</div>
      <div style={{ fontSize: 12, color: "var(--text-3)" }}>Choose someone to start chatting</div>
    </div>
  );

  const grouped = groupByDate(messages);
  const isAdminU = selectedUser.role === "ADMIN";

  return (
    <>
      {/* Header */}
      <div className="chat-room-header" onClick={() => setShowProfile(true)}>
        <UAvatar user={selectedUser} size={40} />
        <div style={{ flex: 1 }}>
          <div style={{ fontSize: 14, fontWeight: 600, color: "var(--text-1)" }}>{selectedUser.name}</div>
          <div style={{ fontSize: 11, color: isAdminU ? "var(--accent-light)" : "var(--text-3)" }}>
            {isAdminU ? "Administrator" : `${selectedUser.department || ""}${selectedUser.department ? " · " : ""}Employee #${selectedUser.id}`}
          </div>
        </div>
        <div style={{ display: "flex", gap: 6, flexShrink: 0 }} onClick={e => e.stopPropagation()}>
          <button onClick={() => setShowStarred(true)} title="Starred messages"
            style={{
              background: "none", border: "none", color: "var(--text-3)", cursor: "pointer", padding: 6, display: "flex",
              borderRadius: 6, transition: "all .15s"
            }}
            onMouseEnter={e => { e.currentTarget.style.color = "#f59e0b"; e.currentTarget.style.background = "var(--bg-elevated)"; }}
            onMouseLeave={e => { e.currentTarget.style.color = "var(--text-3)"; e.currentTarget.style.background = "none"; }}>
            {I.star}
          </button>
        </div>
        <div style={{ fontSize: 10, color: "var(--text-3)" }}>tap for info</div>
      </div>

      {/* Messages */}
      <div className={`chat-messages${dragOver ? " drag-over" : ""}`}
        onDragOver={e => { if (e.dataTransfer.types.includes("Files")) { e.preventDefault(); setDragOver(true); } }}
        onDragLeave={() => setDragOver(false)}
        onDrop={e => { e.preventDefault(); setDragOver(false); pickFile(e.dataTransfer.files?.[0]); }}>
        {dragOver && <div className="drop-hint">Drop the file to send it</div>}
        {messages.length === 0 && (
          <div style={{ textAlign: "center", color: "var(--text-3)", fontSize: 13, padding: "40px 0" }}>Start the conversation!</div>
        )}
        {Object.entries(grouped).map(([date, msgs]) => (
          <React.Fragment key={date}>
            <div className="chat-day-div"><span>{date}</span></div>
            {msgs.map((m, idx) => {
              const isMine = Number(m.senderId) === Number(currentUserId) && m.senderRole === currentUserRole;
              const deleted = m.status === "DELETED" || m.message === "[deleted]";
              const showAv = !isMine && (idx === 0 || msgs[idx - 1]?.senderId !== m.senderId || msgs[idx - 1]?.senderRole !== m.senderRole);
              const showTm = idx === msgs.length - 1 || msgs[idx + 1]?.senderId !== m.senderId || msgs[idx + 1]?.senderRole !== m.senderRole;
              const text = m.message || "";
              const att = deleted ? null : attOf(m);
              const bare = !plainText(text).trim();
              const isImg = !deleted && ((isImageAtt(att) && bare && !text.startsWith("[REPLY:")) || text.includes("res.cloudinary.com") || !!text.match(/^https?:\/\/.+\.(jpg|jpeg|png|gif|webp)(\?.*)?$/i));
              const isFile = !deleted && !!att && !isImageAtt(att);

              return (
                <div key={m.id || idx}
                  id={`msg-${m.id}`}
                  ref={el => { if (m.id && el) msgRefs.current.set(Number(m.id), el); }}
                  className={`msg-row ${isMine ? "mine" : "them"}`}
                  style={{ marginBottom: showTm ? 7 : 1 }}>

                  {/* Other user avatar */}
                  {!isMine && (showAv
                    ? <UAvatar user={selectedUser} size={28} onClick={() => setShowProfile(true)} />
                    : <div style={{ width: 28, flexShrink: 0 }} />
                  )}

                  {/* ⋮ button — flex sibling, not absolute */}
                  <button className="msg-opts-btn"
                    style={{ order: isMine ? 0 : 2, alignSelf: "flex-end", marginBottom: showTm ? 22 : 6 }}
                    onClick={e => openCtx(e, m)} title="Options">
                    ⋮
                  </button>

                  {/* Bubble */}
                  <div className="msg-wrap" style={{ order: 1 }}>
                    <div
                      className={`msg-bubble ${isMine ? "mine" : "them"}${deleted ? " msg-deleted" : ""}${isImg ? " img-bubble" : ""}${isFile ? " file-bubble" : ""}${m.starred ? " starred" : ""}`}
                      onContextMenu={e => openCtx(e, m)}>
                      {m.starred && !deleted && (
                        <span className="msg-star" aria-label="Starred">{I.starF}</span>
                      )}
                      <MsgContent msg={m} isMine={isMine} msgRefs={msgRefs} onOpenImage={(url, name) => setLightbox({ url, name })} />
                      {showTm && (
                        <div className="msg-meta">
                          <span className="msg-time">
                            {m.timestamp ? new Date(m.timestamp).toLocaleTimeString("en-IN", { hour: "2-digit", minute: "2-digit" }) : ""}
                          </span>
                          {isMine && !deleted && (
                            <span className="msg-ticks"
                              title={m.status === "READ" ? "Read" : "Sent"}
                              data-read={m.status === "READ" ? "1" : "0"}>
                              {m.status === "READ" ? "✓✓" : "✓"}
                            </span>
                          )}
                        </div>
                      )}
                    </div>
                    {/* Reaction badge — shows who reacted */}
                    {m.reaction && (
                      <div className="msg-react"
                        onClick={() => handleReact(m.id, m.reaction!)}
                        title="Click to remove reaction">
                        <span>{m.reaction}</span>
                        <span className="cnt">1</span>
                      </div>
                    )}
                  </div>
                </div>
              );
            })}
          </React.Fragment>
        ))}
        <div ref={bottomRef} />
      </div>

      {/* Upload bar */}
      {uploading && (
        <div className="upload-bar">
          <div style={{ width: 13, height: 13, border: "2px solid rgba(99,102,241,0.3)", borderTopColor: "var(--accent)", borderRadius: "50%", animation: "spin .7s linear infinite" }} />
          Sending file…
        </div>
      )}

      {error && (
        <div className="chat-error" role="alert">
          <span>{error}</span>
          <button onClick={() => setError(null)} aria-label="Dismiss">{I.close}</button>
        </div>
      )}

      {/* File waiting to be sent */}
      {pending && (
        <div className="pending-tray">
          {pending.preview
            ? <img src={pending.preview} alt="" className="pending-thumb" />
            : (() => { const ft = getFileType(pending.file.type, pending.file.name); return (
                <div className="file-tile" style={{ background: `${ft.color}22`, border: `1px solid ${ft.color}44`, color: ft.color }}>{ft.icon}<span className="file-tile-lbl">{ft.lbl}</span></div>
              ); })()}
          <div style={{ flex: 1, minWidth: 0 }}>
            <div className="file-name">{pending.file.name}</div>
            <div className="file-sub">{fmtSz(pending.file.size)} · add a message below, or just press send</div>
          </div>
          <button className="cia-btn" onClick={() => setPending(null)} title="Remove file" disabled={uploading}>{I.close}</button>
        </div>
      )}

      {/* Reply preview bar */}
      {replyTo && (
        <div className="reply-bar">
          <div className="reply-bar-line" />
          <div style={{ flex: 1 }}>
            <div className="reply-bar-name">
              {Number(replyTo.senderId) === Number(currentUserId) ? "You" : selectedUser.name}
            </div>
            <div className="reply-bar-text">
              {replyTo.attachmentId ? `📎 ${replyTo.attachmentName || "File"}` : replyTo.message?.startsWith("[FILE:") ? "📎 File attachment" : plainText(replyTo.message).slice(0, 80)}
            </div>
          </div>
          <button onClick={() => setReplyTo(null)}
            style={{ background: "none", border: "none", color: "var(--text-3)", cursor: "pointer", padding: 4, display: "flex" }}>
            {I.close}
          </button>
        </div>
      )}

      {/* Input area */}
      <div className="chat-input-area">
        <input ref={imgRef} type="file" accept="image/*" style={{ display: "none" }} onChange={e => { pickFile(e.target.files?.[0]); e.target.value = ""; }} />
        <input ref={fileRef} type="file" style={{ display: "none" }} onChange={e => { pickFile(e.target.files?.[0]); e.target.value = ""; }} />

        {showEmoji && (
          <div ref={emojiRef} className="emoji-wrap">
            <div className="emoji-grid">
              {EMOJIS.map(em => <button key={em} className="emoji-btn" onClick={() => setInput(v => v + em)}>{em}</button>)}
            </div>
          </div>
        )}

        <button className="cia-btn" style={{ color: showEmoji ? "var(--accent-light)" : undefined }}
          onClick={() => setShowEmoji(v => !v)} title="Emoji">{I.emoji}</button>
        <button className="cia-btn" onClick={() => imgRef.current?.click()} title="Send photo" disabled={uploading}>{I.imgIc}</button>
        <button className="cia-btn" onClick={() => fileRef.current?.click()} title="Send file" disabled={uploading}>{I.fileIc}</button>

        <textarea ref={inputRef} className="chat-input" rows={1}
          value={input}
          onChange={e => { setInput(e.target.value); e.target.style.height = "auto"; e.target.style.height = Math.min(e.target.scrollHeight, 120) + "px"; }}
          onPaste={e => { const f = e.clipboardData?.files?.[0]; if (f) { e.preventDefault(); pickFile(f); } }}
          onKeyDown={e => { if (e.key === "Enter" && !e.shiftKey) { e.preventDefault(); doSend(input); } }}
          placeholder={pending ? "Add a message (optional)" : `Message ${selectedUser.name}`} disabled={uploading} />

        <button className="chat-send-btn" onClick={() => doSend(input)}
          disabled={(!input.trim() && !pending) || sending || uploading} title="Send">{I.send}</button>
      </div>

      {lightbox && (
        <div className="lightbox" onClick={() => setLightbox(null)}>
          <div className="lightbox-bar" onClick={e => e.stopPropagation()}>
            <span className="file-name" style={{ color: "#fff" }}>{lightbox.name}</span>
            <a href={lightbox.url} download={lightbox.name} className="lightbox-btn" title="Download">{I.download}</a>
            <button className="lightbox-btn" onClick={() => setLightbox(null)} title="Close">{I.close}</button>
          </div>
          <img src={lightbox.url} alt={lightbox.name} onClick={e => e.stopPropagation()} />
        </div>
      )}

      {/* Context menu */}
      {ctx && (
        <ContextMenu
          msg={ctx.msg}
          isMine={Number(ctx.msg.senderId) === Number(currentUserId) && ctx.msg.senderRole === currentUserRole}
          pos={ctx.pos}
          onClose={() => setCtx(null)}
          onReply={() => setReplyTo(ctx.msg)}
          onCopy={() => handleCopy(ctx.msg.message)}
          onDelete={() => handleDelete(ctx.msg.id)}
          onDownload={() => handleDownload(ctx.msg)}
          onReact={emoji => handleReact(ctx.msg.id, emoji)}
          onStar={() => handleStar(ctx.msg.id)}
          onInfo={() => setInfoMsg(ctx.msg)}
        />
      )}

      {/* Info popup */}
      {infoMsg && (
        <MsgInfoPopup msg={infoMsg} selectedUser={selectedUser}
          currentUserId={currentUserId} currentUserRole={currentUserRole}
          onClose={() => setInfoMsg(null)} />
      )}

      {/* Profile popup */}
      {showProfile && <ProfilePopup user={selectedUser} onClose={() => setShowProfile(false)} />}

      {/* Starred messages panel */}
      {showStarred && (
        <StarredPanel
          selectedUser={selectedUser}
          currentUserId={currentUserId}
          currentUserRole={currentUserRole}
          onClose={() => setShowStarred(false)}
          onScrollTo={scrollToMsg}
          onUnstar={id => setStar(id, false)} />
      )}

      <style>{`
        @keyframes spin{to{transform:rotate(360deg)}}
        @keyframes slideInR{from{transform:translateX(100%)}to{transform:translateX(0)}}
        @keyframes popQ{from{opacity:0;transform:scale(.93)}to{opacity:1;transform:scale(1)}}
      `}</style>
    </>
  );
}
