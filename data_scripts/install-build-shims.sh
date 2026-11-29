#!/usr/bin/env bash
# 安装/修复「编译命令拦截 shim」（F-107 本地禁止编译，门禁 ㉝ 判据⑤）。
#
# 为什么需要这一层：仓库里的 ./gradlew 只能守住「走 wrapper」这条道，子代理改用裸
#   `gradle` / `javac` / `kotlinc` 就绕过去了。~/.local/bin 在 PATH 最前面，
#   任何非交互 shell（子代理的 Bash 也是这样起的）都会先命中同名 shim。
#
# 为什么要有安装脚本：沙箱重建会清空 /home/user/.local/bin，机器级拦截会静默消失；
#   所以把它做成幂等安装器，并让门禁 ㉝ 校验「装没装」，装丢了就判红而不是假装安全。
#
# 适用条件：GitHub Actions / 任何 CI 环境放行（CI=true 或 GITHUB_ACTIONS=true 自动注入）；
#   人工排查必须 `export ALLOW_LOCAL_GRADLE=1`，且到 docs/台账-本地编译违规.md 留痕。

set -u
BIN_DIR="${HOME}/.local/bin"
mkdir -p "$BIN_DIR"

gen() {
  local name="$1" dst="$BIN_DIR/$1"
  cat > "$dst" <<'SHIM'
#!/usr/bin/env bash
# F-107 本地禁止编译 · 编译命令拦截 shim（由 data_scripts/install-build-shims.sh 生成，勿手改）
# 放行条件：CI=true / GITHUB_ACTIONS=true / ALLOW_LOCAL_GRADLE=1
SELF="$(basename "$0")"
if [ "${CI:-}" != "true" ] && [ "${GITHUB_ACTIONS:-}" != "true" ] && [ "${ALLOW_LOCAL_GRADLE:-0}" != "1" ]; then
  printf '%s\n' \
    "⛔ F-107 本地禁止编译：已拦截 $SELF $*" \
    "   铁律：禁 ./gradlew / gradle / javac / kotlinc —— 编译与单测真值只认 GitHub Actions。" \
    "   查 CI 结论：bash data_scripts/watch-ci.sh" \
    "   人工例外：export ALLOW_LOCAL_GRADLE=1（须在 docs/台账-本地编译违规.md 留痕）" >&2
  exit 86
fi
# 放行时找 PATH 里的真身，跳过 shim 目录，避免自己 exec 自己无限递归
REAL=""
OLDIFS="$IFS"; IFS=':'
for d in $PATH; do
  case "$d" in */\.local/bin) continue;; esac
  if [ -x "$d/$SELF" ] && [ "$d/$SELF" != "$0" ]; then REAL="$d/$SELF"; break; fi
done
IFS="$OLDIFS"
if [ -z "$REAL" ]; then
  echo "F-107 shim：已放行但 PATH 上没有真正的 $SELF（若确需编译请改走 CI）" >&2
  exit 127
fi
exec "$REAL" "$@"
SHIM
  chmod +x "$dst"
  printf 'shim 就位：%s\n' "$dst"
}

for n in gradle javac kotlinc kotlin; do gen "$n"; done

# 自检：任一 shim 缺席或不可执行即退出非 0，安装器不许假装成功
rc=0
for n in gradle javac kotlinc kotlin; do
  f="$BIN_DIR/$n"
  if [ ! -x "$f" ]; then echo "MISSING: $f" >&2; rc=1; fi
done
[ "$rc" -eq 0 ] && echo "BUILD-SHIMS: PASS（gradle/javac/kotlinc/kotlin 四个 shim 已就位）"
exit "$rc"
