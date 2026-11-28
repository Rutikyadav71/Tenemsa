import { useEffect, useRef, useState, type ElementType, type ReactNode } from "react";

const calm = () => typeof IntersectionObserver === "undefined" || (typeof matchMedia !== "undefined" && matchMedia("(prefers-reduced-motion: reduce)").matches);

/** True once the element has scrolled into view (immediately for people who ask for less motion). */
export function useInView<T extends HTMLElement>(threshold = 0.15) {
  const ref = useRef<T | null>(null);
  const [shown, setShown] = useState(calm);
  useEffect(() => {
    if (shown || !ref.current) return;
    const io = new IntersectionObserver(entries => {
      if (entries.some(e => e.isIntersecting)) { setShown(true); io.disconnect(); }
    }, { threshold });
    io.observe(ref.current);
    return () => io.disconnect();
  }, [shown, threshold]);
  return [ref, shown] as const;
}

/**
 * Animates its content in when it scrolls into view. `variant` picks the movement: rise (default), left, right or zoom.
 * People who ask their system for less motion, and browsers without IntersectionObserver, simply see the content straight away.
 */
export default function Reveal({ children, delay = 0, as: Tag = "div", className = "", variant = "up" }:
  { children: ReactNode; delay?: number; as?: ElementType; className?: string; variant?: "up" | "left" | "right" | "zoom" }) {
  const [ref, shown] = useInView<HTMLElement>();
  return <Tag ref={ref} className={`mk-reveal mk-v-${variant}${shown ? " mk-in" : ""} ${className}`} style={{ transitionDelay: `${delay}ms` }}>{children}</Tag>;
}
