# Security policy

Tenemsa handles company and people data, so security reports are taken seriously.

## Reporting a vulnerability

**Please do not open a public issue for a security problem.**

1. Open the repository on GitHub, go to the **Security** tab and choose **Report a vulnerability**
   (private vulnerability reporting). If you do not see that button, contact the maintainer through the GitHub
   profile [@Rutikyadav71](https://github.com/Rutikyadav71) and ask for a private way to send details.
2. Include what you found, the steps to reproduce it, and what could happen because of it.
3. Do not access, change or delete data that is not yours, and do not test against other people's workspaces.

This is a learning project maintained by one person, so there is no bug bounty and no guaranteed response time,
but reports are read and acted on as quickly as possible. Please give a reasonable time to fix a problem before
sharing it publicly.

## Supported versions

Only the latest release on `main` receives fixes.

## Good to know

- The live demo is a hobby deployment on free hosting. Do not put real company data in it.
- Never commit secrets. If you find a secret in the repository history, report it privately so it can be rotated.
- How the app protects data is described in [docs/security.md](docs/security.md).
