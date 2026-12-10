#!/usr/bin/env bash
# 出包链取包脚本：CI 绿了一键取 artifact 到本地 dist/，逐项校验后给结论行。
#
# 为什么独立成脚本：调度层记忆会漂，人也容易把「上一次那个包」当这一次的包；
# 脚本只认 run id，取包、校验、结论一次跑完，不依赖人工回忆，也不靠调度器记产物路径。
#
# 用法：
#   bash data_scripts/fetch-apk.sh --latest          取本分支最近一次 conclusion=success 的 run
#   bash data_scripts/fetch-apk.sh --run <run_id>   取指定 run
#
# 凭据：token 只在运行时从 ~/.git-credentials（credential.helper=store）读，
#       任何输出、日志、落盘文件里都不许出现 token 明文；脚本内不写死任何 token。
#
# 退出码：0 = RESULT: OK；1 = RESULT: FAIL（校验失败）；2 = RESULT: 未证（取不到包/缺凭据/环境不足）。
set -u

REPO="bqdlz676/legado"
API="https://api.github.com"
# 分支可被环境变量覆盖；默认取当前工作分支（API 已验证该分支可查）。
BRANCH="${FETCH_APK_BRANCH:-wip/mech-20261207}"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
DIST_DIR="$ROOT_DIR/dist"

usage() {
  echo "用法: $0 --latest | $0 --run <run_id>"
  echo "  --latest       取 $BRANCH 分支最近一次 success 的 run"
  echo "  --run <id>     取指定 run id 的 artifact"
}

# 读 token：优先 store 形状 https://bqdlz676:<secret>@github.com；兜底 x-access-token 行。
# 为什么不打印：token 一旦进日志/回执就等于泄漏，所以本函数只回显到变量，绝不 echo 到终端。
read_token() {
  local t
  t=$(grep -oE 'https://bqdlz676:[^@]+@github\.com' "$HOME/.git-credentials" 2>/dev/null | head -1 \
      | sed -E 's#https://bqdlz676:##; s#@github\.com##')
  if [ -z "$t" ]; then
    t=$(grep -oE 'https://x-access-token:[^@]+@github\.com' "$HOME/.git-credentials" 2>/dev/null | head -1 \
        | sed -E 's#https://x-access-token:##; s#@github\.com##')
  fi
  printf '%s' "$t"
}

TOK="$(read_token)"
if [ -z "$TOK" ]; then
  echo "RESULT: 未证 缺少 GitHub token（~/.git-credentials 无可用凭据）"
  exit 2
fi

# api_get: 单次 GET，回显响应体；Bearer 鉴权。URL 与响应里都不含 token 明文。
api_get() {
  curl -sS -L -H "Authorization: Bearer $TOK" -H "Accept: application/vnd.github+json" "$API$1"
}

# ── 参数解析 ────────────────────────────────────────────────────────────────
MODE=""
RUN_ID=""
case "${1:-}" in
  --latest) MODE="latest" ;;
  --run)
    if [ $# -lt 2 ] || [ -z "${2:-}" ]; then usage; exit 2; fi
    MODE="run"; RUN_ID="$2" ;;
  -h|--help) usage; exit 0 ;;
  *) usage; exit 2 ;;
esac

# ── 解析目标 run ────────────────────────────────────────────────────────────
if [ "$MODE" = "latest" ]; then
  BRANCH_ENC=$(printf '%s' "$BRANCH" | jq -Rr @uri)
  RUNS_JSON=$(api_get "/repos/$REPO/actions/runs?branch=$BRANCH_ENC&per_page=20") || {
    echo "RESULT: 未证 拉取 run 列表失败（网络/API 不可达）"
    exit 2
  }
  RUN_ID=$(printf '%s' "$RUNS_JSON" | jq -r '.workflow_runs[]? | select(.conclusion=="success") | .id' | head -1)
  if [ -z "$RUN_ID" ] || [ "$RUN_ID" = "null" ]; then
    echo "RESULT: 未证 $BRANCH 分支无 conclusion=success 的 run"
    exit 2
  fi
fi

# 打印 run 元信息（只公开元数据，不含凭据），便于回源核对。
RUN_META=$(api_get "/repos/$REPO/actions/runs/$RUN_ID") || {
  echo "RESULT: 未证 查询 run $RUN_ID 失败（网络/API 不可达）"
  exit 2
}
META_CONC=$(printf '%s' "$RUN_META" | jq -r '.conclusion // "unknown"')
META_SHA=$(printf '%s' "$RUN_META" | jq -r '.head_sha[0:7] // "unknown"')
META_BRANCH=$(printf '%s' "$RUN_META" | jq -r '.head_branch // "unknown"')
echo "RUN: id=$RUN_ID conclusion=$META_CONC branch=$META_BRANCH sha=$META_SHA"

# ── 列出 artifact，按实际返回名挑 APK 那个（不硬编码固定名字）────────────────
ART_JSON=$(api_get "/repos/$REPO/actions/runs/$RUN_ID/artifacts") || {
  echo "RESULT: 未证 拉取 run $RUN_ID 的 artifact 列表失败（网络/API 不可达）"
  exit 2
}
ART_COUNT=$(printf '%s' "$ART_JSON" | jq -r '.artifacts | length')
echo "artifact 条目数: $ART_COUNT"
printf '%s' "$ART_JSON" | jq -r '.artifacts[]? | "  artifact: \(.name) (\(.size_in_bytes) B, expired=\(.expired))"'

# 挑选规则（名字判断，不是写死某一个名）：
#   1) 名字含 apk（忽略大小写）；2) 排除日志/报告/预算/摘要/元数据类；
#   3) 同名多个时 release 优先于 debug。
ART=$(printf '%s' "$ART_JSON" | jq -r '
  .artifacts
  | map(select(.name | test("apk"; "i")))
  | map(select(.name | test("log|report|budget|summary|meta"; "i") | not))
  | sort_by(if (.name | test("release"; "i")) then 0 else 1 end)
  | .[0] // empty')

if [ -z "$ART" ]; then
  if [ "$ART_COUNT" -eq 0 ]; then
    echo "RESULT: 未证 该 run 无 artifact"
  else
    echo "RESULT: 未证 该 run 无 APK 相关 artifact（现有条目见上方清单）"
  fi
  exit 2
fi

ART_ID=$(printf '%s' "$ART" | jq -r '.id')
ART_NAME=$(printf '%s' "$ART" | jq -r '.name')
ART_URL=$(printf '%s' "$ART" | jq -r '.archive_download_url')
ART_EXPIRED=$(printf '%s' "$ART" | jq -r '.expired')
echo "选中 artifact: id=$ART_ID name=$ART_NAME expired=$ART_EXPIRED"

if [ "$ART_EXPIRED" = "true" ]; then
  echo "RESULT: 未证 artifact $ART_NAME 已过期（expired=true），无法下载"
  exit 2
fi

# ── 下载到仓库内 dist/ ─────────────────────────────────────────────────────
mkdir -p "$DIST_DIR"
ZIP="$DIST_DIR/${ART_NAME}-${RUN_ID}.zip"
HTTP_CODE=$(curl -sS -L -w '%{http_code}' -H "Authorization: Bearer $TOK" -o "$ZIP" "$ART_URL") || {
  echo "RESULT: FAIL artifact 下载失败（网络/HTTP 错误，http=$HTTP_CODE）"
  exit 1
}
if [ "$HTTP_CODE" != "200" ]; then
  echo "RESULT: FAIL artifact 下载返回 HTTP $HTTP_CODE（artifact 可能已过期或无权限）"
  exit 1
fi
if [ ! -s "$ZIP" ]; then
  echo "RESULT: FAIL artifact 下载为空（$ZIP 大小为 0）"
  exit 1
fi
ZIP_SIZE=$(stat -c%s "$ZIP")
echo "下载完成: $ZIP（${ZIP_SIZE} B）"

# ── 解包定位 APK ────────────────────────────────────────────────────────────
STAGE="$DIST_DIR/${RUN_ID}"
rm -rf "$STAGE"
mkdir -p "$STAGE"
unzip -oq "$ZIP" -d "$STAGE" || {
  echo "RESULT: FAIL zip 解压失败（$ZIP 可能损坏）"
  exit 1
}
APK=$(find "$STAGE" -type f -name '*.apk' | head -1)

# ── 逐项校验，三态：PASS / FAIL / 未证 ──────────────────────────────────────
FAIL_REASON=""
UNVERIFIED=""
mark_fail() { # $1 失败原因
  if [ -z "$FAIL_REASON" ]; then FAIL_REASON="$1"; fi
  echo "FAIL: $1"
}
mark_unverified() { # $1 未证说明
  if [ -z "$UNVERIFIED" ]; then UNVERIFIED="$1"; fi
  echo "未证: $1"
}

# 1) APK 存在且大小 > 1MB（1048576 B）
if [ -z "$APK" ]; then
  mark_fail "包内无 .apk 文件"
else
  APK_SIZE=$(stat -c%s "$APK")
  if [ "$APK_SIZE" -le 1048576 ]; then
    mark_fail "APK 大小 ${APK_SIZE} B ≤ 1MB（疑似空包/损坏包）"
  else
    echo "PASS: APK 存在且大小 > 1MB（${APK_SIZE} B，路径 $APK）"
  fi
fi

# 后续结构校验依赖 APK 本体；没拿到包时不再逐项跑，直接记未证。
if [ -n "$APK" ]; then
  # -Z1：只列文件名一行一条，绕开不同 unzip 版本列序（有的带 CRC 列、有的不带）的差异。
  APK_ENTRIES=$(unzip -Z1 "$APK")

  # 2) 签名校验：本机有 apksigner 才真验；缺 apksigner 或缺 java 一律未证，不许判 PASS。
  if command -v apksigner >/dev/null 2>&1 && command -v java >/dev/null 2>&1; then
    if apksigner verify --print-certs "$APK" >/dev/null 2>&1; then
      echo "PASS: 签名校验通过（apksigner verify）"
    else
      mark_fail "apksigner verify 签名校验失败"
    fi
  else
    mark_unverified "本机无 apksigner，签名未验"
  fi

  # 3) 必备条目：AndroidManifest.xml / classes.dex / resources.arsc（根路径精确匹配）
  NEED_FILES="AndroidManifest.xml classes.dex resources.arsc"
  for f in $NEED_FILES; do
    if printf '%s' "$APK_ENTRIES" | grep -qx "$f"; then
      echo "PASS: APK 含 $f"
    else
      mark_fail "APK 缺必备条目 $f"
    fi
  done

  # 4) assets/ 资源条目计数：条目数只证明 assets 有内容，不证明资源完整；
  #    非空记结构 PASS，空集记未证（应用本就无 assets 时属正常，不能误判失败）。
  ASSETS_COUNT=$(printf '%s' "$APK_ENTRIES" | grep -c '^assets/' || true)
  if [ "$ASSETS_COUNT" -gt 0 ]; then
    echo "PASS: assets/ 非空，共 $ASSETS_COUNT 条目（依据：条目数 > 0；未做资源 hash 比对，完整性未独立核验）"
  else
    mark_unverified "assets/ 无条目（0 个），资源完整性无法判断；若应用本就无 assets 属正常"
  fi
fi

# ── 结论行：只允许 OK / FAIL / 未证 三种 ────────────────────────────────────
if [ -n "$FAIL_REASON" ]; then
  echo "RESULT: FAIL $FAIL_REASON"
  exit 1
elif [ -n "$UNVERIFIED" ]; then
  echo "RESULT: 未证 $UNVERIFIED"
  exit 2
else
  echo "RESULT: OK $APK"
  exit 0
fi
