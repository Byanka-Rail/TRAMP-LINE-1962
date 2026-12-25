#!/usr/bin/env bash
# 표준입력의 태그 목록에서 지워도 되는 이전 ASDIC HUNTER APK 태그만 출력한다. 아무것도 지우지 않는다.
#   사용: asdic-old-releases.sh 31.47 < tags.txt
# asdic-apk-v<숫자.숫자> 꼴이면서 현재 판보다 낮은 것만 고른다.
# TRAMP LINE 태그(v3.9.0 등)와 현재 판, 더 높은 판은 나오지 않는다.
set -euo pipefail

CUR="${1:-}"
[[ "$CUR" =~ ^[0-9]+(\.[0-9]+)+$ ]] || { echo "현재 판 번호가 이상합니다: '$CUR'" >&2; exit 1; }

while IFS= read -r TAG; do
  [[ "$TAG" =~ ^asdic-apk-v([0-9]+(\.[0-9]+)+)$ ]] || continue
  V="${BASH_REMATCH[1]}"
  [[ "$V" != "$CUR" ]] || continue
  LOWEST=$(printf '%s\n%s\n' "$V" "$CUR" | sort -V | sed -n 1p)
  if [[ "$LOWEST" == "$V" ]]; then echo "$TAG"; fi
done
