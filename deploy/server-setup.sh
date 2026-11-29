#!/usr/bin/env bash
# One-time preparation of a fresh Oracle Cloud Ubuntu server. Run once as the ubuntu user:
#   curl -fsSL https://raw.githubusercontent.com/<you>/Tenemsa/main/deploy/server-setup.sh | sudo bash
# (or copy the file over and run:  sudo bash server-setup.sh)
# Safe to run twice. It does NOT create .env.prod; you do that by hand (docs/deploy-oracle.md step 7).
set -euo pipefail
[ "$(id -u)" -eq 0 ] || { echo "Run with sudo"; exit 1; }
APP_USER="${SUDO_USER:-ubuntu}"

echo "==> Updating the system and turning on automatic security updates"
apt-get update -y && apt-get upgrade -y
apt-get install -y ca-certificates curl gnupg unattended-upgrades fail2ban iptables-persistent rclone cron
dpkg-reconfigure -f noninteractive unattended-upgrades

echo "==> Installing Docker"
command -v docker >/dev/null || curl -fsSL https://get.docker.com | sh
usermod -aG docker "$APP_USER"

echo "==> Opening web ports 80 and 443 in the server firewall"
# Oracle's Ubuntu image blocks everything except SSH by default. (The cloud-side rule is a separate step in the Oracle console.)
for P in 80 443; do
  iptables -C INPUT -m state --state NEW -p tcp --dport "$P" -j ACCEPT 2>/dev/null || iptables -I INPUT 5 -m state --state NEW -p tcp --dport "$P" -j ACCEPT
done
netfilter-persistent save

echo "==> Adding 2 GB of swap (a safety net against out-of-memory kills)"
if ! swapon --show | grep -q /swapfile; then
  fallocate -l 2G /swapfile && chmod 600 /swapfile && mkswap /swapfile && swapon /swapfile
  echo '/swapfile none swap sw 0 0' >> /etc/fstab
fi

echo "==> Preparing /opt/tenemsa"
install -d -o "$APP_USER" -g "$APP_USER" /opt/tenemsa /opt/tenemsa/backups

echo "==> Scheduling the nightly backup (02:00 server time)"
CRON="0 2 * * * cd /opt/tenemsa && ./backup.sh nightly >> /opt/tenemsa/backups/backup.log 2>&1"
( crontab -u "$APP_USER" -l 2>/dev/null | grep -v 'backup.sh nightly' ; echo "$CRON" ) | crontab -u "$APP_USER" -

echo
echo "Done. Log out and back in once (so the docker group applies), then continue with step 7 of docs/deploy-oracle.md."
