import { useEffect, useRef, useState } from "react";

const calm = () => typeof IntersectionObserver === "undefined";

/** True once the element has scrolled into view; used so charts draw when people can actually see them. */
export function useInView<T extends HTMLElement>(threshold = 0.2) {
  const ref = useRef<T | null>(null);
  const [shown, setShown] = useState(calm);
  useEffect(() => {
    if (shown || !ref.current) return;
    const io = new IntersectionObserver(es => { if (es.some(e => e.isIntersecting)) { setShown(true); io.disconnect(); } }, { threshold });
    io.observe(ref.current);
    return () => io.disconnect();
  }, [shown, threshold]);
  return [ref, shown] as const;
}

export const prefersLessMotion = () => typeof matchMedia !== "undefined" && matchMedia("(prefers-reduced-motion: reduce)").matches;
