#!/bin/bash
# CI only: posts each screenshot in shots/ as a check run whose text is the base64 JPEG, so it can
# be read back through the check-runs API (≤65k chars per run; bigger images are split).
for f in shots/*.jpg; do
  [ -f "$f" ] || continue
  n=$(basename "$f" .jpg)
  base64 -i "$f" | tr -d '\n' | fold -w 65000 > "$f.b64"; echo >> "$f.b64"
  i=0
  while IFS= read -r chunk <&3 || [ -n "$chunk" ]; do
    sleep 2
    jq -n --arg name "shot $n $i" --arg sha "$GITHUB_SHA" --arg text "$chunk" \
      '{name:$name, head_sha:$sha, status:"completed", conclusion:"neutral", output:{title:$name, summary:"screenshot", text:$text}}' \
      | gh api "repos/$GITHUB_REPOSITORY/check-runs" --input - >/dev/null 2>>shots.log && echo "posted $n $i" | tee -a shots.log
    i=$((i+1))
  done 3< "$f.b64"
done
[ -f shots.log ] && jq -n --arg sha "$GITHUB_SHA" --rawfile text shots.log \
  '{name:"shot log", head_sha:$sha, status:"completed", conclusion:"neutral", output:{title:"shot log", summary:"log", text:($text|.[-60000:])}}' \
  | gh api "repos/$GITHUB_REPOSITORY/check-runs" --input - >/dev/null
