#!/usr/bin/env bash
set -Eeuo pipefail

readonly SERVICE_NAME="tinode"
readonly INSTALL_PATH="/usr/local/bin/tinode"
readonly CONFIG_PATH="/etc/tinode/server.conf"
readonly STATE_DIR="/var/lib/6pin-deploy"
readonly BACKUP_DIR="/var/backups/6pin/tinode"
readonly ROLLBACK_INSTALL_PATH="/usr/local/sbin/6pin-rollback-tinode"

fail() {
  echo "6PIN deployment error: $*" >&2
  exit 1
}

usage() {
  echo "Usage: $0 <new-tinode-binary> <40-character-release-sha> <rollback-helper>" >&2
  exit 2
}

[[ "$EUID" -eq 0 ]] || fail "must run as root"
[[ "$#" -eq 3 ]] || usage

NEW_BINARY="$1"
RELEASE_SHA="$2"
ROLLBACK_HELPER="$3"

[[ "$RELEASE_SHA" =~ ^[0-9a-f]{40}$ ]] || fail "invalid release SHA"
[[ -f "$NEW_BINARY" && -x "$NEW_BINARY" ]] || fail "release Tinode binary is missing or not executable"
[[ -f "$ROLLBACK_HELPER" ]] || fail "rollback helper is missing"
bash -n "$ROLLBACK_HELPER" || fail "rollback helper has invalid shell syntax"
[[ -x "$INSTALL_PATH" ]] || fail "existing Tinode binary not found; refusing an unbacked replacement"
[[ -f "$CONFIG_PATH" ]] || fail "Tinode configuration not found; refusing to modify the service"
systemctl cat "$SERVICE_NAME" >/dev/null 2>&1 || fail "systemd service '$SERVICE_NAME' not found"

install -d -o root -g root -m 0750 "$STATE_DIR" "$BACKUP_DIR" /usr/local/sbin

CURRENT_REVISION="legacy-before-cicd"
if [[ -f "$STATE_DIR/current-revision" ]]; then
  CURRENT_REVISION="$(cat "$STATE_DIR/current-revision")"
  [[ "$CURRENT_REVISION" =~ ^(legacy-before-cicd|[0-9a-f]{40})$ ]] || fail "invalid current-revision marker"
fi

BACKUP_PATH="$BACKUP_DIR/$CURRENT_REVISION.bak"
if [[ ! -f "$BACKUP_PATH" ]]; then
  cp -a "$INSTALL_PATH" "$BACKUP_PATH"
  chmod 0700 "$BACKUP_PATH"
fi

STAGED_BINARY="$INSTALL_PATH.new.$$"
STAGED_ROLLBACK="$ROLLBACK_INSTALL_PATH.new.$$"
cleanup() {
  rm -f "$STAGED_BINARY" "$STAGED_ROLLBACK"
}
trap cleanup EXIT

install -o root -g root -m 0755 "$ROLLBACK_HELPER" "$STAGED_ROLLBACK"
mv -f "$STAGED_ROLLBACK" "$ROLLBACK_INSTALL_PATH"

install -o root -g root -m 0755 "$NEW_BINARY" "$STAGED_BINARY"
mv -f "$STAGED_BINARY" "$INSTALL_PATH"

restore_previous() {
  local restore_tmp="$INSTALL_PATH.restore.$$"
  if ! install -o root -g root -m 0755 "$BACKUP_PATH" "$restore_tmp"; then
    echo "CRITICAL: could not stage the previous Tinode binary from $BACKUP_PATH" >&2
    return 1
  fi
  mv -f "$restore_tmp" "$INSTALL_PATH"
  if ! systemctl restart "$SERVICE_NAME" || ! systemctl is-active --quiet "$SERVICE_NAME"; then
    echo "CRITICAL: previous binary was restored but Tinode did not become active" >&2
    return 1
  fi
  echo "Previous Tinode binary restored successfully."
}

if ! systemctl restart "$SERVICE_NAME" || ! systemctl is-active --quiet "$SERVICE_NAME"; then
  echo "Tinode did not become active after the update; rolling back." >&2
  restore_previous || true
  exit 1
fi

printf '%s\\n' "$RELEASE_SHA" > "$STATE_DIR/current-revision.tmp"
chmod 0640 "$STATE_DIR/current-revision.tmp"
mv -f "$STATE_DIR/current-revision.tmp" "$STATE_DIR/current-revision"

echo "Tinode service is active at release $RELEASE_SHA."
echo "The previous binary is backed up at $BACKUP_PATH."
echo "Rollback helper installed at $ROLLBACK_INSTALL_PATH."
