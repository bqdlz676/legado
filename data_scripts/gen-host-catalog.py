#!/usr/bin/env python3
"""扫描 core/host 源码，生成 app/assembly 的 HostCatalog 分片与汇总表。

名册文件头注明「由 data_scripts/gen-host-catalog.py 生成，禁止手改」，但此前脚本未入库，
名册里混进了大量 core/host 下并不存在的包（反射装配必然失败的幽灵条目）。
本脚本让名册可从源码机械复算：

    python3 data_scripts/gen-host-catalog.py            # 重算并覆盖
    python3 data_scripts/gen-host-catalog.py --check   # 只比对，不一致退出码 1

口径（与 HostEntry.kt 的字段说明一致）：
  pkg             core/host 下的子目录名，按字典序
  domain          slug 以域词表中某个词结尾时取最长匹配，否则 misc
  displayName     Host 类名去 Host 后缀后按驼峰拆词；无 Host 时回落 slug
  modelFqcn       *Model.kt 里以 Model 结尾的声明优先，否则该文件第一个声明
  hostFqcn        *Host.kt 里以 Host 结尾的声明
  statsFqcn       *Stats.kt 里以 Stats 结尾的声明优先，否则该文件第一个声明
  dependsOnAndroid 包内 .kt 是否 import android. / androidx.

三个 FQCN 允许为 null：源码里确实存在没有对应声明的包，运行时必须兜住，不许造类名。
"""
import os
import re
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HOST_ROOT = os.path.join(ROOT, "core/src/main/java/io/legado/app/core/host")
ASM_DIR = os.path.join(ROOT, "app/src/main/java/io/legado/app/assembly")
PKG_PREFIX = "io.legado.app.core.host"
SHARD_SIZE = 500
HEADER = "// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。"

# 域词表：来自既有名册的非 misc 域标签，按长度降序做最长后缀匹配。
# 写死在脚本里，避免重跑时反过来依赖上一次生成的名册。
DOMAIN_WORDS = sorted([
    "arrow", "atrium", "bibliotheca", "blank", "card", "char", "chart",
    "collegium", "cord", "cryptoporticus", "cubiculum", "form", "fruit",
    "grain", "infirmary", "ink", "list", "loom", "map", "note", "page",
    "peristyle", "pin", "pinacotheca", "pit", "rank", "scrinium",
    "scriptorium", "seal", "search", "shelf", "solarium", "stack", "step",
    "stone", "tablinum", "tag", "text", "veranda", "weight", "wood", "word",
], key=len, reverse=True)

DECL = re.compile(
    r"^(?:data |sealed |abstract |open |inner |enum |annotation )*"
    r"(?:class|object|interface|enum class)\s+(\w+)", re.M)
IMPORT = re.compile(r"^import\s+([\w.]+)", re.M)


def domain_of(slug):
    for word in DOMAIN_WORDS:
        if slug.endswith(word):
            return word
    return "misc"


def display_of(host_name, slug):
    if not host_name:
        return slug
    return re.sub(r"(?<=[a-z0-9])(?=[A-Z])", " ", host_name[:-4])


def scan_package(slug):
    """返回 (各文件的声明列表, 是否依赖 Android)。"""
    path = os.path.join(HOST_ROOT, slug)
    decls = {}
    imports = set()
    for name in sorted(os.listdir(path)):
        if not name.endswith(".kt"):
            continue
        text = open(os.path.join(path, name), encoding="utf-8", errors="ignore").read()
        decls[name] = DECL.findall(text)
        imports.update(IMPORT.findall(text))
    android = any(i.startswith(("android.", "androidx.")) for i in imports)
    return decls, android


def pick(cands, suffix=None):
    """优先取以 suffix 结尾的声明，否则取第一个。"""
    if suffix:
        for c in cands:
            if c.endswith(suffix):
                return c
    return cands[0] if cands else None


def fqcn(slug, name):
    return "%s.%s.%s" % (PKG_PREFIX, slug, name) if name else None


def build_entries():
    entries = []
    for slug in sorted(os.listdir(HOST_ROOT)):
        if not os.path.isdir(os.path.join(HOST_ROOT, slug)):
            continue
        decls, android = scan_package(slug)
        model = pick([n for f, ns in decls.items() if f.endswith("Model.kt") for n in ns], "Model")
        host = pick([n for f, ns in decls.items() if f.endswith("Host.kt") for n in ns if n.endswith("Host")])
        stats = pick([n for f, ns in decls.items() if f.endswith("Stats.kt") for n in ns], "Stats")
        entries.append({
            "pkg": "%s.%s" % (PKG_PREFIX, slug),
            "domain": domain_of(slug),
            "displayName": display_of(host, slug),
            "modelFqcn": fqcn(slug, model),
            "hostFqcn": fqcn(slug, host),
            "statsFqcn": fqcn(slug, stats),
            "dependsOnAndroid": android,
        })
    return entries


def kt_str(value):
    return "null" if value is None else '"%s"' % value


def render_entry(e):
    return "\n".join([
        "        HostEntry(",
        '            pkg = "%s",' % e["pkg"],
        '            domain = "%s",' % e["domain"],
        '            displayName = "%s",' % e["displayName"],
        "            modelFqcn = %s," % kt_str(e["modelFqcn"]),
        "            hostFqcn = %s," % kt_str(e["hostFqcn"]),
        "            statsFqcn = %s," % kt_str(e["statsFqcn"]),
        "            dependsOnAndroid = %s" % str(e["dependsOnAndroid"]).lower(),
        "        )",
    ])


def render_shard(index, entries):
    body = ",\n".join(render_entry(e) for e in entries)
    return "\n".join([
        HEADER,
        "package io.legado.app.assembly",
        "",
        "internal object HostCatalogShard%02d {" % index,
        "    val entries: List<HostEntry> = listOf(",
        body,
        "    )",
        "}",
        "",
    ])


def render_catalog(shard_count):
    names = ", ".join("HostCatalogShard%02d.entries" % i for i in range(1, shard_count + 1))
    return "\n".join([
        HEADER,
        "package io.legado.app.assembly",
        "",
        "/** host 状态机目录表：条目来自 core/host 扫描，运行时只反射加载，不在启动时全表 Class.forName。 */",
        "object HostCatalog {",
        "    val entries: List<HostEntry> = listOf(",
        "        " + names,
        "    ).flatten()",
        "",
        "    fun count(): Int = entries.size",
        "",
        "    fun descriptorOf(pkg: String): HostEntry? =",
        "        entries.firstOrNull { it.pkg == pkg }",
        "}",
        "",
    ])


def main():
    check = "--check" in sys.argv[1:]
    entries = build_entries()
    chunks = [entries[i:i + SHARD_SIZE] for i in range(0, len(entries), SHARD_SIZE)]
    if not chunks:
        chunks = [[]]
    expected = {"HostCatalogShard%02d.kt" % (i + 1): render_shard(i + 1, c)
                for i, c in enumerate(chunks)}
    expected["HostCatalog.kt"] = render_catalog(len(chunks))

    existing = {f for f in os.listdir(ASM_DIR)
                if re.match(r"HostCatalogShard\d+\.kt$", f)} | {"HostCatalog.kt"}
    stale = sorted(existing - set(expected))
    changed = []
    for name, text in expected.items():
        path = os.path.join(ASM_DIR, name)
        current = open(path, encoding="utf-8").read() if os.path.exists(path) else None
        if current != text:
            changed.append(name)
            if not check:
                open(path, "w", encoding="utf-8").write(text)
    if not check:
        for name in stale:
            os.remove(os.path.join(ASM_DIR, name))

    print("源码包 %d | 生成分片 %d | 条目 %d" % (len(entries), len(chunks), len(entries)))
    print("覆盖/新增 %d 个文件，清理陈旧分片 %d 个" % (len(changed) if check else len(changed), len(stale)))
    if changed:
        print("  变更:", ", ".join(sorted(changed)))
    if stale:
        print("  陈旧:", ", ".join(stale))
    if check and (changed or stale):
        print("名册与源码不一致，请重跑本脚本（不带 --check）")
        return 1
    return 0


if __name__ == "__main__":
    sys.exit(main())
