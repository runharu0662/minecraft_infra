#!/bin/bash
# Copy into a NEW release directory. Never touch a running server or activate it.
set -euo pipefail
archive=${1:?archive required}
revision=${2:?full commit SHA required}
run_id=${3:?run identifier required}
[[ $revision =~ ^[0-9a-f]{40}$ && $run_id =~ ^[0-9]+-[0-9]+$ ]] || exit 2
[[ ${DEPLOY_HOST:-} =~ ^[A-Za-z0-9][A-Za-z0-9.:-]*$ ]] || exit 2
[[ ${DEPLOY_USER:-} =~ ^[a-z_][a-z0-9_-]*$ ]] || exit 2
[[ ${DEPLOY_ROOT:-} =~ ^/home/[a-z_][a-z0-9_-]*/minecraft-releases$ ]] || { echo 'DEPLOY_ROOT must be /home/USER/minecraft-releases' >&2; exit 2; }
: "${DEPLOY_SSH_KEY:?SSH key missing}" "${DEPLOY_KNOWN_HOSTS:?Pinned known_hosts missing}"
tmp=$(mktemp -d)
trap 'rm -f "$tmp/key" "$tmp/known_hosts"; rmdir "$tmp"' EXIT
chmod 700 "$tmp"
printf '%s\n' "$DEPLOY_SSH_KEY" > "$tmp/key"
printf '%s\n' "$DEPLOY_KNOWN_HOSTS" > "$tmp/known_hosts"
chmod 600 "$tmp/key" "$tmp/known_hosts"
unset DEPLOY_SSH_KEY DEPLOY_KNOWN_HOSTS
options=(-i "$tmp/key" -o IdentitiesOnly=yes -o BatchMode=yes -o ConnectTimeout=20 -o StrictHostKeyChecking=yes -o "UserKnownHostsFile=$tmp/known_hosts")
destination="$DEPLOY_ROOT/$revision-$run_id"
ssh "${options[@]}" "$DEPLOY_USER@$DEPLOY_HOST" "umask 077; test -d '$DEPLOY_ROOT' && test ! -L '$DEPLOY_ROOT' && mkdir '$destination'"
scp "${options[@]}" "$archive" "$DEPLOY_USER@$DEPLOY_HOST:$destination/release.tar.gz"
checksum=$(sha256sum "$archive" | cut -d ' ' -f 1)
ssh "${options[@]}" "$DEPLOY_USER@$DEPLOY_HOST" "cd '$destination' && printf '%s  release.tar.gz\n' '$checksum' | sha256sum -c -"
echo 'Release uploaded and checksum verified. No extraction, activation, Docker call or restart performed.'
