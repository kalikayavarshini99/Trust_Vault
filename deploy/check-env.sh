#!/bin/bash
# =====================================================================================
#  Checks the cloud .env before you start TrustVault. Run it on the EC2 instance,
#  from the project folder:      ./deploy/check-env.sh
#  It changes nothing; it only prints what is missing or wrong.
# =====================================================================================
set -u
cd "$(dirname "$0")/.." || exit 1

problems=0
fail() { echo "  ✗ $1"; problems=$((problems + 1)); }
ok()   { echo "  ✓ $1"; }

if [ ! -f .env ]; then
  echo "No .env file here. Create it:  cp .env.cloud.example .env  then fill it in."
  exit 1
fi

value() { grep -E "^$1=" .env | tail -n 1 | cut -d= -f2-; }

echo "Checking .env"
for key in DOMAIN ACME_EMAIL MYSQL_ROOT_PASSWORD DB_MIGRATOR_PASSWORD DB_APP_PASSWORD \
           AUDIT_HMAC_KEY ADMIN_EMAIL ADMIN_PASSWORD AWS_REGION S3_BUCKET ANCHOR_S3_BUCKET; do
  v="$(value "$key")"
  if [ -z "$v" ]; then fail "$key is missing"
  elif [ "$v" = "CHANGE_ME" ]; then fail "$key still says CHANGE_ME"
  elif [[ "$v" == *'$'* || "$v" == *'"'* || "$v" == *"'"* ]]; then fail "$key contains \$ or quotes: Docker would change it"
  else ok "$key is set"
  fi
done

for key in MYSQL_ROOT_PASSWORD DB_MIGRATOR_PASSWORD DB_APP_PASSWORD; do
  v="$(value "$key")"
  [ "$v" != "CHANGE_ME" ] && [ "${#v}" -lt 16 ] && fail "$key is shorter than 16 characters (use openssl rand -hex 24)"
done

admin_pw="$(value ADMIN_PASSWORD)"
[ "$admin_pw" != "CHANGE_ME" ] && [ "${#admin_pw}" -lt 12 ] && fail "ADMIN_PASSWORD is shorter than 12 characters"

hmac="$(value AUDIT_HMAC_KEY)"
if [ "$hmac" != "CHANGE_ME" ] && [ -n "$hmac" ]; then
  bytes=$(printf '%s' "$hmac" | base64 -d 2>/dev/null | wc -c)
  if [ "$bytes" -lt 32 ]; then fail "AUDIT_HMAC_KEY is not base64 of 32+ bytes (use openssl rand -base64 32)"
  else ok "AUDIT_HMAC_KEY decodes to $bytes bytes"; fi
fi

perms=$(stat -c %a .env)
[ "$perms" = "600" ] && ok ".env permissions are 600" || fail ".env permissions are $perms; run: chmod 600 .env"

echo "Checking the domain"
domain="$(value DOMAIN)"
if [ -n "$domain" ] && [ "$domain" != "CHANGE_ME" ]; then
  resolved=$(getent ahostsv4 "$domain" | awk 'NR==1 {print $1}')
  token=$(curl -s -m 2 -X PUT http://169.254.169.254/latest/api/token -H "X-aws-ec2-metadata-token-ttl-seconds: 60")
  mine=$(curl -s -m 2 -H "X-aws-ec2-metadata-token: $token" http://169.254.169.254/latest/meta-data/public-ipv4)
  if [ -z "$resolved" ]; then fail "$domain does not resolve yet (DNS can take a few minutes)"
  elif [ -n "$mine" ] && [ "$resolved" != "$mine" ]; then fail "$domain points to $resolved, but this instance is $mine"
  else ok "$domain points to $resolved"; fi
fi

echo
if [ "$problems" -eq 0 ]; then
  echo "All good. Start TrustVault with:  docker compose up -d --build"
else
  echo "$problems problem(s) to fix first."
  exit 1
fi
