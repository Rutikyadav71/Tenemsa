#!/usr/bin/env bash
# Runs ON THE SERVER, called by the GitHub deploy workflow:  IMAGE=ghcr.io/you/tenemsa-backend ./deploy.sh sha-1a2b3c4
# What it does, in order:
#   1. back up the database (so a bad release can never cost you data)
#   2. pull the new image and restart the backend
#   3. wait until /api/health says UP
#   4. if it never gets healthy, put the previous version back and exit with an error (the workflow turns red)
set -euo pipefail
cd "$(dirname "$0")"

NEW_TAG="${1:?usage: deploy.sh <image-tag>}"
: "${IMAGE:?IMAGE must be set, for example ghcr.io/you/tenemsa-backend}"
[ -f .env.prod ] || { echo "Missing .env.prod (copy .env.prod.example and fill it in)"; exit 1; }
set -a; . ./.env.prod; set +a

COMPOSE="docker compose -f compose.prod.yml --env-file .env.prod"
PREVIOUS_TAG="$(cat .current_tag 2>/dev/null || true)"

# The workflow sends the registry token on stdin (never on the command line).
if [ -n "${REGISTRY_USER:-}" ] && [ ! -t 0 ]; then
  read -r REGISTRY_TOKEN || true
  [ -n "${REGISTRY_TOKEN:-}" ] && echo "$REGISTRY_TOKEN" | docker login ghcr.io -u "$REGISTRY_USER" --password-stdin >/dev/null
fi

healthy() {   # asks the app itself, from inside the Docker network
  for _ in $(seq 1 40); do
    if $COMPOSE exec -T backend wget -qO- http://localhost:8080/api/health 2>/dev/null | grep -q '"status":"UP"'; then return 0; fi
    sleep 5
  done
  return 1
}

start() {     # start() <tag>
  export IMAGE TAG="$1"
  $COMPOSE pull backend
  $COMPOSE up -d --remove-orphans
}

echo "==> Backup before deploy"
if $COMPOSE ps --status running db 2>/dev/null | grep -q db; then ./backup.sh pre-deploy || echo "WARNING: backup failed, continuing"; fi

echo "==> Deploying $NEW_TAG (was: ${PREVIOUS_TAG:-nothing})"
start "$NEW_TAG"

if healthy; then
  echo "$NEW_TAG" > .current_tag
  echo "==> Healthy. Deployed $NEW_TAG"
  docker image prune -f >/dev/null || true
  exit 0
fi

echo "!! $NEW_TAG did not become healthy. Last backend logs:"
$COMPOSE logs --tail 60 backend || true
if [ -n "$PREVIOUS_TAG" ] && [ "$PREVIOUS_TAG" != "$NEW_TAG" ]; then
  echo "==> Rolling back to $PREVIOUS_TAG"
  start "$PREVIOUS_TAG"
  if healthy; then echo "==> Rolled back to $PREVIOUS_TAG and it is healthy."; else echo "!! Rollback is not healthy either. Check the server."; fi
else
  echo "!! No previous version to go back to."
fi
exit 1
