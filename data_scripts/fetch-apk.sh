#!/usr/bin/env bash
# 出包链脚本（用户口径：CI绿 → 取 artifact → 校验签名资源 → 交付，不依赖调度器记忆）
#
# 为什么脚本化：调度层记忆会漂，人也会把「上一次那个包」当这一次的包；脚本只认 run id。
# 适用条件：只接受 conclusion=success 的 Package run，且 run 必须由显式 dispatch 到工作分支产生
#          （workflow_run 唤起的 run 归默认分支、构 main 树，**不得**作为分支真值，脚本会拒收）。
#
# 用法：
#   bash data_scripts/fetch-apk.sh <package_run_id> [输出目录]
# 退出码：0 = 取包+校验通过；2 = run 不合格（非 success / 非 dispatch / 分支不符）；3 = 取包或校验失败
set -euo pipefail

RUN_ID="${1:?用法: bash data_scripts/fetch-apk.sh <package_run_id> [输出目录]}"
OUT_DIR="${2:-$PWD/artifacts}"
REPO="bqdlz676/legado"
TOKEN=$(grep -o 'ghp_[A-Za-z0-9]*' "$HOME/.git-credentials" | head -1 || true)
[ -n "$TOKEN" ] || { echo "FATAL: 未找到 GitHub token"; exit 3; }

api() { curl -s -H "Authorization: token $TOKEN" "https://api.github.com$1"; }

# 1) run 合格性：success + event=workflow_dispatch + head_branch 为工作分支
RUN_JSON=$(api "/repos/$REPO/actions/runs/$RUN_ID")
CONC=$(printf '%s' "$RUN_JSON" | python3 -c 'import json,sys;print(json.load(sys.stdin).get("conclusion"))')
EVENT=$(printf '%s' "$RUN_JSON" | python3 -c 'import json,sys;print(json.load(sys.stdin).get("event"))')
BRANCH=$(printf '%s' "$RUN_JSON" | python3 -c 'import json,sys;print(json.load(sys.stdin).get("head_branch"))')
SHA=$(printf '%s' "$RUN_JSON" | python3 -c 'import json,sys;print(json.load(sys.stdin).get("head_sha","")[:7])')

if [ "$CONC" != "success" ]; then echo "REJECT: run $RUN_ID conclusion=$CONC（非 success）"; exit 2; fi
if [ "$EVENT" != "workflow_dispatch" ]; then echo "REJECT: run $RUN_ID event=$EVENT（workflow_run 的 run 是废 run，不作分支真值）"; exit 2; fi
if [ "$BRANCH" != "wip/q549-q553-20261129" ]; then echo "REJECT: run $RUN_ID head_branch=$BRANCH（不是工作分支）"; exit 2; fi

# 2) 取 artifact（release 优先，其次 debug）
ART_JSON=$(api "/repos/$REPO/actions/runs/$RUN_ID/artifacts")
ART_ID=$(printf '%s' "$ART_JSON" | python3 -c '
import json,sys
d=json.load(sys.stdin)["artifacts"]
for a in d:
    if "release" in a["name"]: print(a["id"], a["name"]); break
else:
    for a in d: print(a["id"], a["name"]); break
')
AID=${ART_ID%% *}; NAME=${ART_ID#* }
[ -n "$AID" ] || { echo "FATAL: run $RUN_ID 无 artifact"; exit 3; }

mkdir -p "$OUT_DIR"
ZIP="$OUT_DIR/${NAME}-${RUN_ID}.zip"
curl -sL -H "Authorization: token $TOKEN" \
  "https://api.github.com/repos/$REPO/actions/artifacts/$AID/zip" -o "$ZIP"
[ -s "$ZIP" ] || { echo "FATAL: artifact 下载为空"; exit 3; }

# 3) 解包 + 签名资源校验（签名是否真签由 apksigner 在 CI 断言；这里只查结构齐全）
unzip -oq "$ZIP" -d "$OUT_DIR/$RUN_ID"
APK=$(find "$OUT_DIR/$RUN_ID" -name '*.apk' | head -1)
[ -n "$APK" ] || { echo "FATAL: 包里无 .apk"; exit 3; }

unzip -l "$APK" > "$OUT_DIR/.apk-list.txt" 2>/dev/null || true
if ! grep -q 'META-INF/' "$OUT_DIR/.apk-list.txt"; then echo "FATAL: APK 无 META-INF 签名块"; exit 3; fi
# v1 清单非必需（minSdk 26 下 v2/v3 方案签名即可）；这里只判「有没有签名方案痕迹」并提示
if grep -qE "$OUT_DIR/.apk-list.txt" && grep -qE 'META-INF/.*\.(RSA|EC|DSA|SF)|META-INF/MANIFEST.MF'; then
  echo "SIGN=v1+ (META-INF 签名文件齐全)"
else
  echo "SIGN=v2/v3-only（无 v1 清单，minSdk 26 合规；真签是否有效由 CI apksigner 判定）"
fi

SHA256=$(sha256sum "$APK" | awk '{print $1}')
echo "OK run=$RUN_ID sha=$SHA branch=$BRANCH"
echo "APK=$APK"
echo "SHA256=$SHA256"
echo "SIZE_BYTES=$(stat -c%s "$APK")"
