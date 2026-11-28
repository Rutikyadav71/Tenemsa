const PALETTE = ["#6366f1", "#0d9488", "#16a34a", "#d97706", "#dc2626", "#7c3aed", "#db2777", "#0284c7"];
const pick = (s: string) => { let h = 0; for (const ch of s) h = (h * 31 + ch.charCodeAt(0)) >>> 0; return PALETTE[h % PALETTE.length]; };
const letters = (name?: string | null) => {
  const words = (name || "").trim().split(/\s+/).filter(Boolean);
  if (!words.length) return "T";
  return (words.length === 1 ? words[0].slice(0, 2) : words[0][0] + words[1][0]).toUpperCase();
};

/**
 * A company's logo, or a tidy monogram on its brand colour when it has none (the way Slack or Notion show a
 * workspace that never uploaded a picture). Use it anywhere a company name appears.
 */
export function CompanyLogo({ name, logoUrl, color, size = 36, radius }: { name?: string | null; logoUrl?: string | null; color?: string | null; size?: number; radius?: number }) {
  const r = radius ?? Math.round(size * 0.26);
  if (logoUrl) {
    return <img className="tn-cologo" src={logoUrl} alt="" loading="lazy" style={{ width: size, height: size, borderRadius: r }} />;
  }
  const c = color && /^#[0-9a-f]{6}$/i.test(color) ? color : pick(name || "T");
  return (
    <span className="tn-cologo tn-cologo-mono" aria-hidden="true"
      style={{ width: size, height: size, borderRadius: r, background: `linear-gradient(135deg, ${c}, color-mix(in srgb, ${c} 70%, #000))`, fontSize: Math.round(size * 0.4) }}>
      {letters(name)}
    </span>
  );
}
