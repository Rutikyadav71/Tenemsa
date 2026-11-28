import { Component, type ErrorInfo, type ReactNode } from "react";

/**
 * Last line of defence: if any screen crashes while rendering, people see a calm message and a way
 * out instead of a blank page. Details go to the browser console for support, never onto the screen.
 */
export default class ErrorBoundary extends Component<{ children: ReactNode }, { failed: boolean }> {
  state = { failed: false };
  static getDerivedStateFromError() { return { failed: true }; }
  componentDidCatch(error: Error, info: ErrorInfo) { console.error("Screen crashed", error, info.componentStack); }
  render() {
    if (!this.state.failed) return this.props.children;
    return (
      <div role="alert" style={{ minHeight: "100vh", display: "grid", placeItems: "center", padding: 24, textAlign: "center", background: "var(--bg-app, #f4f5fa)", color: "var(--text-1, #111)" }}>
        <div style={{ maxWidth: 420 }}>
          <h1 style={{ fontSize: 24, margin: "0 0 8px" }}>Something went wrong</h1>
          <p style={{ margin: "0 0 18px", color: "var(--text-2, #555)" }}>We couldn't show this page. Your work is safe. Reloading usually fixes it.</p>
          <button type="button" className="tn-btn tn-btn-primary" onClick={() => window.location.reload()}>Reload the page</button>
          <p style={{ marginTop: 14 }}><a href="/">Go to the home page</a></p>
        </div>
      </div>
    );
  }
}
