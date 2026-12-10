#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · host 状态机目录表生成器（T14 装配运行时第一版）。

职责：
  - 扫描 ``core/src/main/java/io/legado/app/core/host/*/`` 下每个包的三个角色文件
    （Host.kt / Stats.kt / Model.kt，文件名可能是驼峰或泛名 ``Host.kt``）；
  - 解析每个文件顶层 class / object / enum class / interface 声明，按角色解析出
    Host / Stats / Model 的 FQCN；解析不到的角色留 null，运行时按「缺类」兜底；
  - 生成 ``app/src/main/java/io/legado/app/assembly/`` 下的 Kotlin 目录表：
    按 500 条一片拆成 ``HostCatalogShardNN.kt``，``HostCatalog.kt`` 聚合全部分片；
  - 顺带落 ``data_scripts/host-catalog-summary.json`` 供自检报告引用。

口径红线：
  - 只读 core/ 源码与写出 assembly/ 下生成物，不改 core/、不改 gradle；
  - 不臆造 FQCN：类名只取源码里亲眼解析到的顶层声明；
  - 幂等：重跑前先清掉上一轮生成的分片文件，再整体重写；
  - ``--check`` 只比对磁盘上生成物与扫描结果是否一致，不写盘。

用法（仓库根）：
  python3 data_scripts/gen-host-catalog.py            # 重写目录表 Kotlin 源
  python3 data_scripts/gen-host-catalog.py --check     # 只校验不落盘
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

REPO_ROOT = Path(__file__).resolve().parent.parent
HOST_DIR = REPO_ROOT / "core/src/main/java/io/legado/app/core/host"
OUT_DIR = REPO_ROOT / "app/src/main/java/io/legado/app/assembly"
SUMMARY = REPO_ROOT / "data_scripts/host-catalog-summary.json"

PKG_PREFIX = "io.legado.app.core.host"
SHARD_SIZE = 500

# 域标签：按 slug 尾部后缀归域；未命中回落 misc。顺序即优先级，长后缀在前。
DOMAIN_SUFFIXES = [
    "weight", "form", "blank", "step", "map", "chart", "rank", "stack",
    "solarium", "atrium", "bibliotheca", "collegium", "cryptoporticus",
    "cubiculum", "infirmary", "peristyle", "pinacotheca", "scrinium",
    "scriptorium", "tablinum", "veranda", "shelf", "jar", "pole", "loom",
    "kiln", "blade", "cord", "bowl", "gate", "wall", "pit", "pin", "tag",
    "card", "note", "list", "page", "book", "room", "hall", "tower",
    "creek", "ford", "dale", "spring", "stone", "metal", "wood", "fire",
    "water", "earth", "wind", "ink", "jade", "herb", "bow", "arrow",
    "armor", "seal", "coin", "grain", "fruit", "flower", "tree", "bird",
    "fish", "beast", "mountain", "river", "sea", "star", "moon", "sun",
    "time", "text", "word", "char", "dict", "search", "annot", "book",
]

DECL_RE = re.compile(
    r"^\s*(?:public |internal |private |abstract |open |sealed |final )*"
    r"(?:data )?(class|object|enum class|interface|data object)\s+(\w+)"
)
PACKAGE_RE = re.compile(r"^\s*package\s+([\w.]+)", re.M)
ANDROID_IMPORT_RE = re.compile(r"^\s*import\s+(android\.|androidx\.)", re.M)


def role_of(stem: str) -> str | None:
    """按文件名判定角色：返回 host / stats / model，泛名也认。"""
    s = stem.lower()
    if s.endswith("host") or s == "host":
        return "host"
    if s.endswith("stats") or s == "stats":
        return "stats"
    if s.endswith("model") or s == "model":
        return "model"
    return None


def parse_file(path: Path) -> dict:
    text = path.read_text(encoding="utf-8")
    pkg_m = PACKAGE_RE.search(text)
    pkg = pkg_m.group(1) if pkg_m else None
    decls: list[tuple[str, str]] = []
    for line in text.splitlines():
        m = DECL_RE.match(line)
        if m:
            decls.append((m.group(1), m.group(2)))
    android = bool(ANDROID_IMPORT_RE.search(text))
    return {"pkg": pkg, "decls": decls, "android": android}


def pick_suffix(decls: list[tuple[str, str]], suffix: str) -> str | None:
    """只选名字以 suffix 结尾的顶层声明；没有匹配返回 None，不退化到首声明。"""
    for _, name in decls:
        if name.endswith(suffix):
            return name
    return None


def first_decl(decls: list[tuple[str, str]]) -> str | None:
    return decls[0][1] if decls else None


def domain_of(slug: str) -> str:
    for suf in DOMAIN_SUFFIXES:
        if slug.endswith(suf):
            return suf
    return "misc"


def camel_split(name: str) -> str:
    parts = re.sub(r"([A-Z]+)([A-Z][a-z])", r"\1 \2", name)
    parts = re.sub(r"([a-z\d])([A-Z])", r"\1 \2", parts)
    return parts.replace("_", " ").strip()


def scan() -> list[dict]:
    entries: list[dict] = []
    if not HOST_DIR.is_dir():
        return entries
    for child in sorted(HOST_DIR.iterdir()):
        if not child.is_dir():
            continue
        slug = child.name
        files = sorted(p for p in child.iterdir() if p.suffix == ".kt")
        by_role: dict[str, list[Path]] = {"host": [], "stats": [], "model": []}
        for f in files:
            role = role_of(f.stem)
            if role:
                by_role[role].append(f)

        parsed: dict[str, list[dict]] = {"host": [], "stats": [], "model": []}
        android = False
        pkg_infer = f"{PKG_PREFIX}.{slug}"
        for role, paths in by_role.items():
            for p in paths:
                d = parse_file(p)
                parsed[role].append(d)
                android = android or d["android"]
                if d["pkg"]:
                    pkg_infer = d["pkg"]

        host_decls = [d for p in parsed["host"] for d in [{"decls": p["decls"]}]]
        stats_decls = [d for p in parsed["stats"] for d in [{"decls": p["decls"]}]]
        model_decls = [d for p in parsed["model"] for d in [{"decls": p["decls"]}]]

        host_all = [(k, n) for d in host_decls for k, n in d["decls"]]
        stats_all = [(k, n) for d in stats_decls for k, n in d["decls"]]
        model_all = [(k, n) for d in model_decls for k, n in d["decls"]]

        host_name = pick_suffix(host_all, "Host") or first_decl(host_all)
        # Stats：先在 Stats.kt 里找以 Stats 结尾的声明；找不到再回 Model.kt 找；
        # 最后才退化为角色文件里的第一个声明（如 Calculator 对象这种纯工具对象）。
        stats_name = pick_suffix(stats_all, "Stats") or pick_suffix(model_all, "Stats")
        if stats_name is None:
            stats_name = first_decl(stats_all) or first_decl(model_all)
        model_name = pick_suffix(model_all, "Model") or first_decl(model_all)

        def fqcn(name: str | None) -> str | None:
            return f"{pkg_infer}.{name}" if name else None

        display = camel_split(host_name[:-4]) if host_name and host_name.endswith("Host") else (
            camel_split(host_name) if host_name else slug
        )

        entries.append({
            "pkg": pkg_infer,
            "slug": slug,
            "domain": domain_of(slug),
            "displayName": display,
            "modelFqcn": fqcn(model_name),
            "hostFqcn": fqcn(host_name),
            "statsFqcn": fqcn(stats_name),
            "android": android,
            "hasHostFile": bool(by_role["host"]),
            "hasStatsFile": bool(by_role["stats"]),
            "hasModelFile": bool(by_role["model"]),
        })
    return entries


def kt_str(value: str | None) -> str:
    if value is None:
        return "null"
    esc = value.replace("\\", "\\\\").replace('"', '\\"')
    return f'"{esc}"'


def entry_line(e: dict) -> str:
    return (
        "        HostEntry(\n"
        f"            pkg = {kt_str(e['pkg'])},\n"
        f"            domain = {kt_str(e['domain'])},\n"
        f"            displayName = {kt_str(e['displayName'])},\n"
        f"            modelFqcn = {kt_str(e['modelFqcn'])},\n"
        f"            hostFqcn = {kt_str(e['hostFqcn'])},\n"
        f"            statsFqcn = {kt_str(e['statsFqcn'])},\n"
        f"            dependsOnAndroid = {'true' if e['android'] else 'false'}\n"
        "        )"
    )


def render_shard(index: int, entries: list[dict]) -> str:
    lines = [
        "// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。",
        "package io.legado.app.assembly",
        "",
        f"internal object HostCatalogShard{index:02d} {{",
        "    val entries: List<HostEntry> = listOf(",
    ]
    lines.append(",\n".join(entry_line(e) for e in entries))
    lines.append("    )")
    lines.append("}")
    return "\n".join(lines) + "\n"


def render_catalog(shard_count: int) -> str:
    shard_refs = ", ".join(f"HostCatalogShard{i:02d}.entries" for i in range(1, shard_count + 1))
    return (
        "// 由 data_scripts/gen-host-catalog.py 生成，禁止手改；重跑脚本即覆盖。\n"
        "package io.legado.app.assembly\n"
        "\n"
        "/** host 状态机目录表：条目来自 core/host 扫描，运行时只反射加载，不在启动时全表 Class.forName。 */\n"
        "object HostCatalog {\n"
        "    val entries: List<HostEntry> = listOf(\n"
        f"        {shard_refs}\n"
        "    ).flatten()\n"
        "\n"
        "    fun count(): Int = entries.size\n"
        "\n"
        "    fun descriptorOf(pkg: String): HostEntry? =\n"
        "        entries.firstOrNull { it.pkg == pkg }\n"
        "}\n"
    )


def write_generated(entries: list[dict], check: bool) -> dict:
    shards = [entries[i:i + SHARD_SIZE] for i in range(0, len(entries), SHARD_SIZE)]
    OUT_DIR.mkdir(parents=True, exist_ok=True)

    catalog_file = OUT_DIR / "HostCatalog.kt"

    payload = {
        "catalog": render_catalog(max(len(shards), 1)),
        "shards": [render_shard(i + 1, s) for i, s in enumerate(shards)],
    }

    if check:
        ok = True  # 幂等校验：只读比对，不删除任何生成物
        if catalog_file.exists():
            ok &= catalog_file.read_text(encoding="utf-8") == payload["catalog"]
        else:
            ok = False
        for i, body in enumerate(payload["shards"], start=1):
            f = OUT_DIR / f"HostCatalogShard{i:02d}.kt"
            if not f.exists() or f.read_text(encoding="utf-8") != body:
                ok = False
        return {"ok": ok, "total": len(entries), "shards": len(shards)}

    # 幂等：清掉上一轮旧分片，避免包增减后残留死条目。
    for old in OUT_DIR.glob("HostCatalogShard*.kt"):
        old.unlink()
    catalog_file.write_text(payload["catalog"], encoding="utf-8")
    for i, body in enumerate(payload["shards"], start=1):
        (OUT_DIR / f"HostCatalogShard{i:02d}.kt").write_text(body, encoding="utf-8")
    return {"ok": True, "total": len(entries), "shards": len(shards)}


def summarize(entries: list[dict]) -> dict:
    def names(pred) -> list[str]:
        return [e["slug"] for e in entries if pred(e)]

    return {
        "totalPackages": len(entries),
        "withHostFile": sum(e["hasHostFile"] for e in entries),
        "withStatsFile": sum(e["hasStatsFile"] for e in entries),
        "withModelFile": sum(e["hasModelFile"] for e in entries),
        "hostFqcnResolved": sum(e["hostFqcn"] is not None for e in entries),
        "statsFqcnResolved": sum(e["statsFqcn"] is not None for e in entries),
        "modelFqcnResolved": sum(e["modelFqcn"] is not None for e in entries),
        "androidDependent": names(lambda e: e["android"]),
        "missingHost": names(lambda e: not e["hasHostFile"]),
        "missingStats": names(lambda e: not e["hasStatsFile"]),
        "missingModel": names(lambda e: not e["hasModelFile"]),
        "emptyDirs": names(lambda e: not e["hasHostFile"] and not e["hasStatsFile"] and not e["hasModelFile"]),
    }


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--check", action="store_true", help="只比对不写盘")
    args = parser.parse_args()

    entries = scan()
    result = write_generated(entries, check=args.check)
    summary = summarize(entries)

    if not args.check:
        SUMMARY.write_text(json.dumps(summary, ensure_ascii=False, indent=2), encoding="utf-8")

    print(f"packages={summary['totalPackages']} "
          f"host={summary['hostFqcnResolved']} stats={summary['statsFqcnResolved']} "
          f"model={summary['modelFqcnResolved']} shards={result['shards']}")
    if args.check and not result["ok"]:
        print("catalog drift: 生成物与扫描结果不一致，请重跑生成脚本", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
