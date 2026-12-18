#!/bin/bash
# Turns compiler diagnostics in a log into GitHub annotations, a slice at a time (GitHub shows at
# most 10 errors and 10 warnings per step, so the workflow calls this from several steps).
# usage: annotate.sh <log> <first-index>
log=$1; start=${2:-0}
grep -E "^/[^:]+:[0-9]+:[0-9]+: (error|warning): " "$log" 2>/dev/null | sort -u > "$log.diag" || true
grep -E ": error: " "$log.diag" | sed -n "$((start+1)),$((start+10))p" | while IFS= read -r l; do
  f=${l%%:*}; rest=${l#*:}; line=${rest%%:*}; msg=${l#*: error: }
  echo "::error file=${f#$GITHUB_WORKSPACE/},line=$line::$msg"
done
