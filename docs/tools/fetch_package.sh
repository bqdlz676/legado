#!/usr/bin/env bash
# fetch_package.sh — 出包链脚本化：按 sha 从 GitHub Actions 取绿 run 的 Debug APK，
# 不再靠人记 run id。纯 bash/curl/unzip/sha256sum，不跑 gradle、不在本地编译、不装设备。
# 退出码：0 成功且产物校验通过；2 该 sha 上无 conclusion==success 的 "Package Debug APK" run；
# 3 绿 run 缺 APK artifact / 下载解压失败 / 产物缺 classes.dex、AndroidManifest.xml 或 res/。
# 用法：fetch_package.sh [sha]（缺省取 origin/main 的 HEAD）；--help 仅打印帮助，不落盘不删文件。
set -eu -o pipefail

WORKFLOW_NAME="Package Debug APK"
DEBUG_ARTIFACT="legado-debug-apk"

usage() {
	cat <<'EOF'
用法: fetch_package.sh [sha]
  sha        可选，待取出包的提交；缺省为 origin/main 的 HEAD
  --help/-h  打印本帮助（只读，不创建/删除任何文件）

从 GitHub Actions 查询该 sha 上 conclusion==success 的 "Package Debug APK" run，
下载其 Debug APK artifact，解压到 build/pkg/<sha前9位>/，校验 classes.dex /
AndroidManifest.xml / res/ 条目后输出一行：
  APK <绝对路径> <字节数> <sha256>
EOF
}

if [ "${1:-}" = "-h" ] || [ "${1:-}" = "--help" ]; then
	usage
	exit 0
fi

# 脚本位于 docs/tools/，仓库根为上两级；取不到 toplevel 时回退到相对路径。
SCRIPT_DIR=$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)
if TR=$(git -C "$SCRIPT_DIR" rev-parse --show-toplevel 2>/dev/null); then
	REPO_ROOT=$TR
else
	REPO_ROOT=$(cd "$SCRIPT_DIR/../.." && pwd)
fi

if [ $# -ge 1 ]; then
	SHA="$1"
	# 短 sha 先在本地解析成完整 40 位（API 的 head_sha 只认完整提交）。
	if FULL=$(git -C "$REPO_ROOT" rev-parse --verify --quiet "$SHA^{commit}"); then
		SHA=$FULL
	fi
else
	SHA=$(git -C "$REPO_ROOT" rev-parse origin/main)
fi

case "$SHA" in
	[0-9a-fA-F]*) ;;
	*)
		echo "::error::sha 非法: '$SHA'"
		exit 1
		;;
esac
if [ ${#SHA} -lt 7 ] || [ ${#SHA} -gt 40 ]; then
	echo "::error::sha 长度非法（7~40  hex）: '$SHA'"
	exit 1
fi

# 令牌只从 ~/.git-credentials 按 ghp_ 前缀正则取，不硬编码、不回显到日志。
CRED_FILE="${GIT_CREDENTIALS_FILE:-$HOME/.git-credentials}"
TOKEN=$(sed -n -E 's#^https://[^:]+:(ghp_[A-Za-z0-9_]+)@[^/]+.*$#\1#p' "$CRED_FILE" 2>/dev/null)
TOKEN=${TOKEN%%$'\n'*}
if [ -z "${TOKEN:-}" ]; then
	TOKEN=$(grep -oE 'ghp_[A-Za-z0-9_]+' "$CRED_FILE" 2>/dev/null)
	TOKEN=${TOKEN%%$'\n'*}
fi
if [ -z "${TOKEN:-}" ]; then
	echo "::error::未从 $CRED_FILE 取到 ghp_ 前缀令牌（脚本不硬编码令牌）"
	exit 1
fi

# 仓库标识优先取 origin remote，回落到本仓默认地址。
REMOTE=$(git -C "$REPO_ROOT" remote get-url origin 2>/dev/null || echo "https://github.com/bqdlz676/legado.git")
REPO=$(printf '%s' "$REMOTE" | sed -E 's#^https://github.com/##; s#^git@github.com:##; s#\.git$##; s#^github.com/##')

api_get() {
	# $1 = API 路径；body 与 HTTP 状态写入全局 API_BODY / API_HTTP（不用命令替换，避免子shell 丢赋值）。
	local body
	body=$(curl -sS -w $'\n%{http_code}' \
		-H "Authorization: Bearer $TOKEN" \
		-H "Accept: application/vnd.github+json" \
		"https://api.github.com/repos/$REPO$1")
	API_HTTP=$(printf '%s' "$body" | tail -n1)
	API_BODY=$(printf '%s' "$body" | sed '$d')
}

# 1. 找该 sha 上成功的 Package Debug APK run（GitHub 返回按新到旧，取第一条命中）。
api_get "/actions/runs?head_sha=$SHA&per_page=100"
RUNS_JSON=$API_BODY
if [ "$API_HTTP" != "200" ]; then
	echo "::error::查询 workflow runs 失败，HTTP $API_HTTP（sha=$SHA）"
	exit 1
fi

RUN_ID=$(awk -v want="$WORKFLOW_NAME" '
	/^    \{$/ { rid=""; rname=""; concl=""; next }
	/^      "id":/ { if (match($0, /"id": *([0-9]+)/, m)) rid=m[1] }
	/^      "name":/ { if (match($0, /"name": *"([^"]+)"/, m)) rname=m[1] }
	/^      "conclusion":/ { if (match($0, /"conclusion": *"([^"]+)"/, m)) concl=m[1] }
	/^    \},?$/ {
		if (rname == want && concl == "success" && rid != "") { print rid; exit }
	}
' <<< "$RUNS_JSON")

if [ -z "$RUN_ID" ]; then
	echo "::error::sha $SHA 上未找到 conclusion==success 的 \"$WORKFLOW_NAME\" run（无绿 run，退出码 2）"
	exit 2
fi
echo "绿 run: $RUN_ID ($WORKFLOW_NAME, sha=$SHA)"

# 2. 取该 run 的 artifacts 列表，选 Debug APK artifact（报告/日志类不计入）。
api_get "/actions/runs/$RUN_ID/artifacts"
ARTS_JSON=$API_BODY
if [ "$API_HTTP" != "200" ]; then
	echo "::error::查询 run $RUN_ID 的 artifacts 失败，HTTP $API_HTTP"
	exit 3
fi

ART_ROWS=$(awk '
	/^    \{$/ { aid=""; aname=""; asize=""; aurl=""; next }
	/^      "id":/ { if (match($0, /"id": *([0-9]+)/, m)) aid=m[1] }
	/^      "name":/ { if (match($0, /"name": *"([^"]+)"/, m)) aname=m[1] }
	/^      "size_in_bytes":/ { if (match($0, /"size_in_bytes": *([0-9]+)/, m)) asize=m[1] }
	/^      "archive_download_url":/ { if (match($0, /"archive_download_url": *"([^"]+)"/, m)) aurl=m[1] }
	/^    \},?$/ { if (aid != "") print aid "|" aname "|" asize "|" aurl }
' <<< "$ARTS_JSON")

ART_ROW=$(awk -F'|' -v d="$DEBUG_ARTIFACT" '
	BEGIN { exact=""; fallback="" }
	$2 == d { exact=$0 }
	$2 ~ /apk/ && $2 !~ /report|logs/ && fallback == "" { fallback=$0 }
	END { if (exact != "") print exact; else if (fallback != "") print fallback }
' <<< "$ART_ROWS")

if [ -z "$ART_ROW" ]; then
	echo "::error::绿 run $RUN_ID 无可用 APK artifact（report/logs 类不计入；退出码 3）"
	exit 3
fi

ART_ID=$(printf '%s' "$ART_ROW" | cut -d'|' -f1)
ART_NAME=$(printf '%s' "$ART_ROW" | cut -d'|' -f2)
ART_URL=$(printf '%s' "$ART_ROW" | cut -d'|' -f4)
echo "artifact: $ART_NAME (id=$ART_ID)"

# 3. 下载 zip 并解压到 build/pkg/<sha9>/；不删旧目录，unzip -o 仅覆盖同名条目。
SHA9=${SHA:0:9}
OUT_DIR="$REPO_ROOT/build/pkg/$SHA9"
mkdir -p "$OUT_DIR"
ZIP="$OUT_DIR/artifact.zip"

if ! curl -sSL -f -H "Authorization: Bearer $TOKEN" -o "$ZIP" "$ART_URL"; then
	echo "::error::artifact $ART_NAME 下载失败（退出码 3）"
	exit 3
fi

if ! unzip -o -q "$ZIP" -d "$OUT_DIR"; then
	echo "::error::artifact zip 解压失败: $ZIP（退出码 3）"
	exit 3
fi

# 4. 定位 APK 并断言必备条目；任一缺失即退出 3。
APK_LIST=$(find "$OUT_DIR" -name '*.apk' -type f)
APK=${APK_LIST%%$'\n'*}
if [ -z "${APK:-}" ] || [ ! -f "$APK" ]; then
	echo "::error::解压后未找到 .apk 文件（退出码 3）"
	exit 3
fi

LIST=$(unzip -l "$APK" | awk '{print $4}')
fail=0
grep -qx 'classes.dex' <<< "$LIST" || { echo "::error::APK 缺 classes.dex"; fail=1; }
grep -qx 'AndroidManifest.xml' <<< "$LIST" || { echo "::error::APK 缺 AndroidManifest.xml"; fail=1; }
grep -q '^res/' <<< "$LIST" || { echo "::error::APK 缺 res/ 条目"; fail=1; }
if [ "$fail" -ne 0 ]; then
	echo "::error::产物校验未通过（退出码 3）: $APK"
	exit 3
fi

# 16 KiB 页对齐：Android 15+ 设备要求 64 位 .so 的 PT_LOAD p_align ≥ 16384 且 STORED 条目按 16384 对齐；
# 落文用 Cronet 自带 .so，装机会崩的问题在这里静态拦下，比等真机快。脚本自研，思路见各文件头注释。
HERE_DIR=$(cd "$(dirname "$0")" && pwd)
python3 "$HERE_DIR/apk_16k_check.py" "$APK" || { echo "::error::16KB 页对齐未通过（退出码 4）: $APK"; exit 4; }

APK_ABS=$(cd "$(dirname "$APK")" && pwd)/$(basename "$APK")
BYTES=$(wc -c < "$APK_ABS" | tr -d '[:space:]')
DIGEST=$(sha256sum "$APK_ABS" | cut -d' ' -f1)
echo "APK $APK_ABS $BYTES $DIGEST"
exit 0
