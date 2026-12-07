#!/bin/bash
# =====================================================================================
#  Creates TrustVault's two MySQL accounts in the Docker container.
#
#  The official MySQL image runs this ONCE: on the very first start, when the data volume
#  is still empty. It does what database/setup-local.sql does on your laptop, except:
#    - the passwords come from .env (passed in by docker-compose.yml);
#    - the accounts use host '%' because the app connects from another container.
#      MySQL is only on Docker's private "database" network, never on the internet.
#
#  tv_migrator  owns the tables (Flyway uses it at app startup).
#  tv_app       gets NO rights here; Flyway's V4__grant_app_user.sql grants it table rights.
#
#  Changing the passwords in .env later does NOT change these accounts. See docs/DEPLOY-AWS.md.
# =====================================================================================

# The subshell keeps "set -eu" from leaking into the MySQL entrypoint, which sources this file.
(
  set -eu

  for name in DB_MIGRATOR_PASSWORD DB_APP_PASSWORD; do
    value="${!name:-}"
    if [ "$value" = "CHANGE_ME" ] || [ "${#value}" -lt 16 ]; then
      echo "TrustVault: $name in .env must be a real password of at least 16 characters (openssl rand -hex 24)." >&2
      exit 1
    fi
    case "$value" in
      *"'"* | *'\'* | *'"'*)
        echo "TrustVault: $name must not contain quotes or backslashes (use openssl rand -hex 24)." >&2
        exit 1
        ;;
    esac
  done

  MYSQL_PWD="$MYSQL_ROOT_PASSWORD" mysql --protocol=socket -uroot <<SQL
CREATE USER 'tv_migrator'@'%' IDENTIFIED BY '${DB_MIGRATOR_PASSWORD}';
CREATE USER 'tv_app'@'%'      IDENTIFIED BY '${DB_APP_PASSWORD}';
GRANT ALL PRIVILEGES ON trustvault.* TO 'tv_migrator'@'%' WITH GRANT OPTION;
FLUSH PRIVILEGES;
SQL

  echo "TrustVault: created MySQL accounts tv_migrator and tv_app."
) || exit 1
