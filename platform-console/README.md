# Tenemsa platform console

A small separate web app for the two platform administrators: companies and their status, plans and limits, the payment gateway switch, announcements, feedback inbox and system overview. It is not linked from the public site and uses its own sign-in, separate from company accounts. Full guide: [`../docs/platform-admin.md`](../docs/platform-admin.md).

```bash
npm install
npm run dev      # development
npm run build    # production build
```
The backend part is off unless `PLATFORM_ENABLED=true`. Serve the console from its own address that is not public in search engines.
