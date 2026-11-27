#!/usr/bin/env bash
set -euo pipefail

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
env_file="$root/.env.production"
credential_file="$root/INITIAL_ADMIN_CREDENTIALS.txt"
public_base_url="${FASTPAY_PUBLIC_BASE_URL:?Set FASTPAY_PUBLIC_BASE_URL to your HTTPS site origin}"
public_base_url="${public_base_url%/}"
if [[ ! "$public_base_url" =~ ^https://[A-Za-z0-9.-]+(:[0-9]+)?$ ]]; then
  echo "FASTPAY_PUBLIC_BASE_URL must be an HTTPS origin without a path." >&2
  exit 1
fi

if [[ -e "$env_file" || -e "$credential_file" ]]; then
  echo "Refusing to overwrite existing FastPay secrets." >&2
  exit 1
fi

mysql_root_password="$(openssl rand -hex 32)"
mysql_password="$(openssl rand -hex 32)"
jwt_secret="$(openssl rand -hex 48)"
admin_password="$(openssl rand -hex 24)"

umask 077
cat > "$env_file" <<EOF
MYSQL_DATABASE=bigbear_fastpay
MYSQL_USER=fastpay_app
MYSQL_PASSWORD=$mysql_password
MYSQL_ROOT_PASSWORD=$mysql_root_password
FASTPAY_JWT_SECRET=$jwt_secret
FASTPAY_ADMIN_USERNAME=fastpay-owner
FASTPAY_ADMIN_PASSWORD=$admin_password
FASTPAY_PAY_PAGE_DOMAIN=$public_base_url/fastpay-merchant
FASTPAY_NOTIFY_CALLBACK_URL=$public_base_url/fastpay-server/api/notify/callback
FASTPAY_ALLOWED_ORIGINS=$public_base_url
EOF

cat > "$credential_file" <<EOF
FastPay isolated admin login
URL: $public_base_url/fastpay-admin/
Username: fastpay-owner
Password: $admin_password
EOF

chmod 600 "$env_file" "$credential_file"
echo "FastPay secrets created with mode 600."
