#!/usr/bin/env bash
# check-version.sh — tag 与 version.properties 必须一致，否则发版中止。
#   tools/check-version.sh v1.2.0          # 本地/CI 显式传入
#   tools/check-version.sh                 # 读 $GITHUB_REF_NAME 或 `git describe --tags`
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PROPS="$ROOT/version.properties"

[ -f "$PROPS" ] || { echo "缺少 $PROPS" >&2; exit 1; }

TAG="${1:-${GITHUB_REF_NAME:-}}"
if [ -z "$TAG" ]; then
  TAG="$(git -C "$ROOT" describe --tags --exact-match 2>/dev/null || true)"
fi
[ -n "$TAG" ] || { echo "无法确定 tag（请显式传入 v1.2.0）" >&2; exit 1; }

TAG_VER="${TAG#v}"
PROP_VER="$(grep -E '^versionName=' "$PROPS" | cut -d= -f2- | tr -d '[:space:]')"
PROP_CODE="$(grep -E '^versionCode=' "$PROPS" | cut -d= -f2- | tr -d '[:space:]')"

IFS=. read -r MAJ MIN PAT <<< "$PROP_VER"
EXPECT_CODE=$(( MAJ * 10000 + MIN * 100 + PAT ))

if [ "$TAG_VER" != "$PROP_VER" ]; then
  echo "✗ tag=$TAG_VER 与 version.properties=$PROP_VER 不一致" >&2
  exit 1
fi
if [ "$PROP_CODE" != "$EXPECT_CODE" ]; then
  echo "✗ versionCode=$PROP_CODE 与 versionName=$PROP_VER 推导值 $EXPECT_CODE 不一致" >&2
  exit 1
fi
echo "✓ 版本一致：v$PROP_VER / versionCode=$PROP_CODE"
