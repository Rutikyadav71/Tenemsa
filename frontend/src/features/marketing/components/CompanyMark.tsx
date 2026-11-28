/** A company's logo, or its initials on its brand colour when it has none. */
export default function CompanyMark({ name, logoUrl, color, size = 44 }: { name: string; logoUrl?: string; color?: string | null; size?: number }) {
  const initials = name.split(/\s+/).filter(Boolean).slice(0, 2).map(w => w[0]!.toUpperCase()).join("");
  const bg = color && /^#[0-9a-fA-F]{6}$/.test(color) ? color : "var(--accent)";
  return logoUrl
    ? <img src={logoUrl} alt="" width={size} height={size} loading="lazy" style={{ width: size, height: size, borderRadius: 10, objectFit: "contain", background: "#fff", border: "1px solid var(--border)", flexShrink: 0 }} />
    : <span aria-hidden="true" style={{ width: size, height: size, borderRadius: 10, background: bg, color: "#fff", display: "grid", placeItems: "center", fontWeight: 700, fontSize: size * 0.38, flexShrink: 0 }}>{initials || "?"}</span>;
}
