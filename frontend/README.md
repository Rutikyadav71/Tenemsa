# Tenemsa: website and workspace app

React 19 + TypeScript + Vite single-page app. It contains the public website (home, jobs, companies, careers pages, sign-in) and the signed-in workspace for every role. Project overview: [`../README.md`](../README.md). Design rules: [`../docs/frontend.md`](../docs/frontend.md).

## Setup
```bash
cp .env.example .env     # VITE_API_URL, defaults to http://localhost:8080
npm install
npm run dev              # development server
npm run lint             # ESLint
npm run build            # type-check + production build into dist/
```
Docker/nginx: `Dockerfile` and `nginx.conf` (the config also forwards `/sitemap.xml` and `/robots.txt` to the backend).

## Structure
```
src/
├── main.tsx            entry: error boundary, theme, toasts
├── app/App.tsx         every route and layout, pages loaded lazily
├── layouts/            workspace shell: sidebar, top bar, command palette
├── shared/
│   ├── ui/             design-system parts: Button, Field, Modal, Badge, Alert, toasts ...
│   ├── api/            axios instance (adds the token, refreshes it once per tab)
│   ├── lib/            auth storage, error text helper, small utilities
│   └── types/          types shared by several features
├── features/<name>/    one folder per feature: pages/, components/, services/ (API calls)
│   └── marketing/      the public website and Jobs board
└── styles/             global CSS and theme variables
```
Rules: API calls only in `services/` through `axiosInstance`; user-facing errors through `errorMessage(error, "fallback")`; use the shared UI kit instead of raw HTML controls; no internal or placeholder wording in any screen.
