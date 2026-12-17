#!/usr/bin/env bash
set -Eeuo pipefail

readonly SERVICE_NAME="tinode"
readonly INSTALL_PATH="/usr/local/bin/tinode"
readonly CONFIG_PATH="/etc/tinode/server.conf"
readonly STATE_DIR="/var/lib/6pin-deploy"
readonly BACKUP_DIR="/var/backups/6pin/tinode"

fail() {
  echo "6PIN rollback error: $*" >&2
  exit 1
}

[[ "$EUID" -eq 0 ]] || fail "must run as root"
[[ "$#" -eq 1 ]] || {
  echo "Usage: $0 <legacy-before-cicd|40-character-release-sha>" >&2
  exit 2
}

TARGET_REVISION="$1"
[[ "$TARGET_REVISION" =~ ^(legacy-before-cicd|[0-9a-f]{40})$ ]] || fail "invalid target revision"

TARGET_BACKUP="$BACKUP_DIR/$TARGET_REVISION.bak"
[[ -f "$TARGET_BACKUP" && -s "$TARGET_BACKUP" ]] || fail "backup for $TARGET_REVISION not found"
[[ -x "$INSTALL_PATH" ]] || fail "current Tinode binary not found"
[[ -f "$CONFIG_PATH" ]] || fail "Tinode configuration not found"
systemctl cat "$SERVICE_NAME" >/dev/null 2>&1 || fail "Tinode systemd service not found"

install -d -o root -g root -m 0750 "$STATE_DIR" "$BACKUP_DIR"

CURRENT_REVISION="legacy-before-cicd"
if [[ -f "$STATE_DIR/current-revision" ]]; then
  CURRENT_REVISION="$(cat "$STATE_DIR/current-revision")"
fi
[[ "$CURRENT_REVISION" =~ ^(legacy-before-cicd|[0-9a-f]{40})$ ]] || fail "invalid current-revision marker"

CURRENT_SNAPSHOT="$BACKUP_DIR/$CURRENT_REVISION-before-rollback-$(date -u +%Y%m%dT%H%M%SZ).bak"
cp -a "$INSTALL_PATH" "$CURRENT_SNAPSHOT"
chmod 0700 "$CURRENT_SNAPSHOT"

STAGED_BINARY="$INSTALL_PATH.rollback.$$"
cleanup() {
  rm -f "$STAGED_BINARY"
}
trap cleanup EXIT

install -o root -g root -m 0755 "$TARGET_BACKUP" "$STAGED_BINARY"
mv -f "$STAGED_BINARY" "$INSTALL_PATH"

if ! systemctl restart "$SERVICE_NAME" || ! systemctl is-active --quiet "$SERVICE_NAME"; then
  echo "Requested rollback did not start; restoring the binary that was running before rollback." >&2
  RESTORE_TMP="$INSTALL_PATH.restore.$$"
  install -o root -g root -m 0755 "$CURRENT_SNAPSHOT" "$RESTORE_TMP"
  mv -f "$RESTORE_TMP" "$INSTALL_PATH"
  systemctl restart "$SERVICE_NAME" || true
  exit 1
fi

printf '%s\n' "$TARGET_REVISION" > "$STATE_DIR/current-revision.tmp"
chmod 0640 "$STATE_DIR/current-revision.tmp"
mv -f "$STATE_DIR/current-revision.tmp" "$STATE_DIR/current-revision"

echo "Tinode rolled back to $TARGET_REVISION."
echo "The pre-rollback binary is preserved at $CURRENT_SNAPSHOT."
