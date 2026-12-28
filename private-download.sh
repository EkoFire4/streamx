#!/usr/bin/env bash
# Run locally with a private selection plan. No token in argv or environment.
set +x
set -eu
umask 077
if [[ $# != 2 || ! -r "$1" ]]; then
  echo 'Usage: bash private-download.sh PLAN DESTINATION' >&2
  exit 2
fi
unset TORBOX_TOKEN streamx_secret
IFS= read -rs -p 'TorBox API key (hidden): ' streamx_secret </dev/tty
printf '\n' >&2
[[ -n "$streamx_secret" ]] || exit 2
printf '%s' "$streamx_secret" | node "$(dirname "$0")/streamx.js" download "$2" --token-fd3 3<&0 <"$1"
