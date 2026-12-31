#!/usr/bin/env bash
# Run locally with a private selection plan. No token in argv or environment.
set +x
set -eu
umask 077
if [[ $# == 2 && $1 == --serve ]]; then
  unset TORBOX_TOKEN mediaforge_secret
  IFS= read -rs -p "TorBox API key (hidden): " mediaforge_secret </dev/tty
  printf "\n" >&2
  [[ -n "$mediaforge_secret" ]] || exit 2
  printf "%s" "$mediaforge_secret" | node "$(dirname "$0")/mediaforge.js" serve "$2" --token-fd3 3<&0
  exit
fi
if [[ $# != 2 || ! -r "$1" ]]; then
  echo 'Usage: bash private-download.sh PLAN DESTINATION' >&2
  exit 2
fi
unset TORBOX_TOKEN mediaforge_secret
IFS= read -rs -p 'TorBox API key (hidden): ' mediaforge_secret </dev/tty
printf '\n' >&2
[[ -n "$mediaforge_secret" ]] || exit 2
printf '%s' "$mediaforge_secret" | node "$(dirname "$0")/mediaforge.js" download "$2" --token-fd3 3<&0 <"$1"
