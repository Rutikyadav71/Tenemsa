import { useSyncExternalStore } from "react";
import axiosInstance from "../api/axiosInstance";

/**
 * The signed-in person's photo and their company's brand (logo + name), kept in localStorage so every screen
 * (top bar, settings, sidebar, sign-in pages) reads the same value, and a tiny event so they all update the
 * moment it changes. Login clears this, so `syncIdentity` refills it from the server when the app opens.
 */
const EVENT = "tenemsa-identity";
const emit = () => window.dispatchEvent(new Event(EVENT));
const read = (k: string) => { try { return localStorage.getItem(k) || ""; } catch { return ""; } };
const write = (k: string, v: string) => { try { if (v) localStorage.setItem(k, v); else localStorage.removeItem(k); } catch { /* not remembered */ } };

function subscribe(cb: () => void) {
  window.addEventListener(EVENT, cb);
  window.addEventListener("storage", cb);
  return () => { window.removeEventListener(EVENT, cb); window.removeEventListener("storage", cb); };
}

export function setMyPhoto(url: string | null | undefined) { write("profileImageUrl", url || ""); write("adminProfileImageUrl", ""); emit(); }
export function useMyPhoto(): string {
  return useSyncExternalStore(subscribe, () => read("profileImageUrl") || read("adminProfileImageUrl"), () => "");
}

export interface Brand { name: string; logoUrl: string; color: string }
export function setBrand(b: Partial<Brand>) {
  if (b.name != null) write("companyName", b.name);
  if (b.logoUrl != null) write("companyLogoUrl", b.logoUrl);
  if (b.color != null) write("companyColor", b.color);
  emit();
}
/** Name, logo and brand colour of the signed-in company. A snapshot string is used so React only re-renders on real changes. */
export function useBrand(): Brand {
  const raw = useSyncExternalStore(subscribe, () => [read("companyName"), read("companyLogoUrl"), read("companyColor")].join("\u0001"), () => "");
  const [name = "", logoUrl = "", color = ""] = raw.split("\u0001");
  return { name, logoUrl, color };
}

let syncing: Promise<void> | null = null;
/** Refreshes photo and company brand from the server. Safe to call often; concurrent calls share one request. */
export function syncIdentity(): Promise<void> {
  if (syncing) return syncing;
  syncing = (async () => {
    try {
      const [me, co] = await Promise.allSettled([axiosInstance.get("/api/profile/me"), axiosInstance.get("/api/companies/brand")]);
      if (me.status === "fulfilled") setMyPhoto((me.value.data as { profileImageUrl?: string | null }).profileImageUrl);
      if (co.status === "fulfilled") {
        const d = co.value.data as { name?: string; logoUrl?: string | null; brandColor?: string | null };
        setBrand({ name: d.name ?? undefined, logoUrl: d.logoUrl ?? "", color: d.brandColor ?? "" });
      }
    } finally { syncing = null; }
  })();
  return syncing;
}
