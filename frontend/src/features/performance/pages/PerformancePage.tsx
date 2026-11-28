import { useState } from "react";
import { PageHeader, Tabs } from "../../../shared/ui";
import GoalsTab from "./GoalsTab";
import ReviewsTab from "./ReviewsTab";
import OneOnOneTab from "./OneOnOneTab";
import PeerTab from "./PeerTab";
import "./performance.css";

type Tab = "goals" | "reviews" | "one" | "feedback";

/** Goals, reviews, one-to-ones and feedback from colleagues, in one place. */
export default function PerformancePage() {
  const [tab, setTab] = useState<Tab>("goals");
  return (
    <div className="pf-page">
      <PageHeader title="Performance" subtitle="Set goals, run reviews, keep one-to-ones and send feedback to colleagues." />
      <Tabs label="Performance" value={tab} onChange={setTab} tabs={[{ id: "goals", label: "Goals" }, { id: "reviews", label: "Reviews" }, { id: "one", label: "One-to-ones" }, { id: "feedback", label: "Feedback" }]} />
      {tab === "goals" ? <GoalsTab /> : tab === "reviews" ? <ReviewsTab /> : tab === "one" ? <OneOnOneTab /> : <PeerTab />}
    </div>
  );
}
