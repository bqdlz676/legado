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

# 1) 内核：core/host/<pkg>/<X>Host.kt -> FQCN
core = git("ls-tree", "-r", "--name-only", REF, "--", "core/src/main/java/io/legado/app/core/host")
hosts = {}
for p in core.splitlines():
    if not p.endswith("Host.kt"):
        continue
    m = re.match(r"core/src/main/java/(.*)/([^/]+)Host\.kt$", p)
    if m:
        hosts[m.group(2).lower()] = m.group(1).replace("/", ".") + "." + m.group(2) + "Host"

# 2) 业务/界面引用面：app 侧出现过的 core.host.* 类名（排除装配层）
refs = git("grep", "-h", "-o", "-E",
           r"io\.legado\.app\.core\.host\.[a-z0-9_]+\.[A-Za-z0-9_]+", REF,
           "--", "app/src/main/java")
seen = set()
for line in refs.splitlines():
    pkg = line.split(".")[-2]
    seen.add(pkg.lower())

# 装配层登记不算"接进界面"：单列一遍装配登记，仅作区分
asm = git("grep", "-h", "-o", "-E",
          r"io\.legado\.app\.core\.host\.[a-z0-9_]+\.[A-Za-z0-9_]+", REF,
          "--", "app/src/main/java/io/legado/app/assembly")
asm_pkgs = {l.split(".")[-2].lower() for l in asm.splitlines()}

wired = sorted(p for p in hosts if p in seen and p not in asm_pkgs)
catalog_only = sorted(p for p in hosts if p in asm_pkgs and p not in (seen - asm_pkgs))
orphan = sorted(p for p in hosts if p not in seen and p not in asm_pkgs)

print("== 内核 Host 件 %d ==" % len(hosts))
print("接进业务/界面 %d | 仅装配登记 %d | 完全孤立 %d" % (len(wired), len(catalog_only), len(orphan)))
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
