#!/usr/bin/env python3
# 缺口对账（防漏机制）：不靠记忆，靠枚举。
# 为什么这样做：汇报"做了哪些功能"时，凭上下文摘要答必然漏（漏过月相、漏过马克思党史面）。
# 适用条件：任何"功能/皮肤/接线到哪了"的汇报之前先跑本脚本，三张表直接贴结论。
# 取数三次 git 单遍，不做逐包 grep（避免高负载）：
#   1) core/host 全部 Host.kt 的 FQCN 清单（内核真值）
#   2) app 侧（排除装配层 HostCatalog*）里出现过的 core.host.* FQCN（业务/界面引用面）
#   3) app 侧仍 import EasternTokens 的 .kt（旧皮清单）+ manifest 入口清单
import re, subprocess, sys

REF = sys.argv[1] if len(sys.argv) > 1 else "39ba1f9fb"

def git(*a):
    return subprocess.run(["git", *a], capture_output=True, text=True, check=True).stdout

PATTERN = r"io\.legado\.app\.core\.host\.[a-z0-9_]+\.[A-Za-z0-9_]+"

# 1) 内核：core/host/<pkg>/<X>Host.kt -> 包名（键与引用面统一为目录包名，不能用类名前缀）
core = git("ls-tree", "-r", "--name-only", REF, "--", "core/src/main/java/io/legado/app/core/host")
hosts = {}
for p in core.splitlines():
    if not p.endswith("Host.kt"):
        continue
    m = re.match(r"core/src/main/java/(.*)/([^/]+)Host\.kt$", p)
    if m:
        pkg = m.group(1).split("/")[-1].lower()
        # core/host 根目录直接放的 Host.kt（如 ReadingHost）不属于任何子包，别造出 "host" 伪键
        if pkg == "host":
            continue
        hosts[pkg] = m.group(1).replace("/", ".") + "." + m.group(2) + "Host"

# 2) 业务/界面引用面：app 侧出现过的 core.host.* 包名，必须排除装配层自身，
#    否则名册里的 2236 条登记会把真实引用面淹没（旧口径因此恒判 0）。
refs = git("grep", "-h", "-o", "-E", PATTERN, REF,
           "--", "app/src/main/java", ":(exclude)app/src/main/java/io/legado/app/assembly")
seen = {line.split(".")[-2].lower() for line in refs.splitlines()}

# 装配层登记单列，仅作区分，不参与"是否接进界面"的判定。
# 取 HostEntry 的 pkg = 行而非三段式 FQCN：三个 FQCN 允许为 null，按 FQCN 统计会漏条目。
pkg_lines = git("grep", "-h", "-o", "-E",
                r'pkg = "io\.legado\.app\.core\.host\.[a-z0-9_]+"', REF,
                "--", "app/src/main/java/io/legado/app/assembly")
asm_pkgs = {l.split('"')[1].rsplit(".", 1)[-1].lower() for l in pkg_lines.splitlines()}

wired = sorted(p for p in hosts if p in seen)
catalog_only = sorted(p for p in hosts if p in asm_pkgs and p not in seen)
orphan = sorted(p for p in hosts if p not in seen and p not in asm_pkgs)
# 名册登记了、但 core/host 下没有 *Host.kt 的条目：反射装配必然走 descriptor/missing-fqcn 失败分支
no_host = sorted(p for p in asm_pkgs if p not in hosts)

print("== 内核 Host 件 %d | 名册登记包 %d ==" % (len(hosts), len(asm_pkgs)))
print("接进业务/界面 %d | 仅装配登记 %d | 完全孤立 %d" % (len(wired), len(catalog_only), len(orphan)))
print("业务侧引用但未登记 %d | 名册登记但无 Host.kt %d" %
      (len(sorted(p for p in seen if p in hosts and p not in asm_pkgs)), len(no_host)))
print("\n-- 接进业务/界面（内核真被消费）前 40 --")
print("  " + "  ".join(wired[:40]))
print("\n-- 名册登记但无 Host.kt（反射装配必失败）前 40 --")
print("  " + "  ".join(no_host[:40]))
print("\n-- 仅装配登记（内核已建、界面未消费，最容易漏报的一类）前 40 --")
print("  " + "  ".join(catalog_only[:40]))
print("\n-- 完全孤立（连装配都没登记）前 40 --")
print("  " + "  ".join(orphan[:40]))

# 3) 旧皮清单与入口
old = [p for p in git("grep", "-l", "EasternTokens", REF, "--", "app/src/main/java").splitlines()]
print("\n== 仍引 EasternTokens 的 app 源码 %d 件 ==" % len(old))
for p in old[:60]:
    print("   " + p.split(":", 1)[1])

man = git("show", REF + ":app/src/main/AndroidManifest.xml")
acts = re.findall(r'android:name="([^"]+)"', man)
print("\n== manifest 组件条目 %d ==" % len(acts))
