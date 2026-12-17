#!/usr/bin/env bash
# Fails when the merged manifest declares a network permission (the app has none by design).
# Usage: scripts/check-manifest.sh <path-to-merged-AndroidManifest.xml>
set -u

manifest="${1:-}"
if [ -z "$manifest" ] || [ ! -s "$manifest" ]; then
  echo "usage: $0 <path-to-AndroidManifest.xml> (file must exist and not be empty)" >&2
  exit 2
fi

if grep -nE 'android\.permission\.(INTERNET|ACCESS_NETWORK_STATE)' "$manifest"; then
  echo "forbidden network permission found in $manifest" >&2
  exit 1
fi

echo ok
