#!/usr/bin/env python3
"""数据包切片生成器（契约 `docs/契约-数据包分层-60MiB-20261203.md` 第三、四节）。

职责：
- 只读扫描 `app/src/main/assets/`，按四档 P0/P1/P2/P3 切片；
- 产出入库件 `data_packs/manifest.json` 与 `data_packs/_unassigned.tsv`；
- 二进制片落 `dist/data_packs/<packId>.zip`（`dist/` 已 gitignore，不入库）；
- 子命令：
  - 默认：分片 + 打包 + 写清单与未归属台账；
  - `--check`：只比对现有清单与实况（字节 / sha256 / 成员），不重写；
  - `--dry-run`：只打印分片计划与总字节，不落盘；
  - `--self-test`：对 P1 / P2 / P3 各取一片，解包到临时目录与源文件逐字节比对；
  - `--fixed-time ISO`：固定 `generatedAtUtc`，保证幂等（连跑两次清单字节一致）。

口径（照契约第三节）：
- P0 内置（≤14 MiB）：字符层五件；calendar / astro / topics 按余量上，超预算下沉 P2；
- P1 首启即下：zh_ci.bin / ci_pinyin.bin / person.txt；
- P2 闲时增量：entity / people / reading / lexicon / dict / en_dict.bin / map 非高程 / 根表，单片 ≤40 MiB；
- P3 按需：books（单部 ≤20 MiB，超限按行切分）、heightmaps（按区域 + 层级分组）。

硬约束：不联网；禁 git 写；禁本地编译；不改 assets 内任何文件（只读与打包）；
单进程，不并发起 worker；产物包只落 `dist/`。
"""

import argparse
import hashlib
import io
import json
import os
import re
import sys
import tempfile
import zipfile
from datetime import datetime, timezone

# ---- 路径常量（相对仓库根，脚本位于 data_scripts/ 下） -------------------------
REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
DATA_PACKS_DIR = os.path.join(REPO_ROOT, "data_packs")
MANIFEST_PATH = os.path.join(DATA_PACKS_DIR, "manifest.json")
UNASSIGNED_TSV = os.path.join(DATA_PACKS_DIR, "_unassigned.tsv")
DIST_PACKS_DIR = os.path.join(REPO_ROOT, "dist", "data_packs")

# ---- 预算与上限（契约第二、三节；单位字节） -----------------------------------
P0_BUDGET = 14 * 1024 * 1024          # P0 内置预算 ≤14 MiB
PACK_CAP = 40 * 1024 * 1024           # P2/P3 单片 ≤40 MiB
BOOK_FILE_CAP = 20 * 1024 * 1024      # P3 单部 ≤20 MiB，超限按行切分
MIN_CORE_VERSION = 1

# zip 内条目时间戳固定为 1980-01-01，避免打包时刻污染包体摘要（幂等关键）
ZIP_FIXED_DATETIME = (1980, 1, 1, 0, 0, 0)

# ---- P0 白名单（契约第三节字符层） --------------------------------------------
P0_ROOT_FILES = {
    "char_dict.txt", "char_pinyin.txt", "char_shuowen.txt",
    "char_usage.txt", "ci_prefix.txt",
}
# P0 候选目录：按此顺序吃预算，超预算的整目录下沉 P2。
P0_CANDIDATE_DIRS = ("calendar/", "astro/", "topics/")

# P1 首启即下三件。
P1_ROOT_FILES = {"zh_ci.bin", "ci_pinyin.bin", "person.txt"}

# 壳资源目录：阅读器皮肤 / 模板 / 第三方 js，留在 APK，不进数据包。
SHELL_DIRS = (
    "web/", "relation/", "textmate/", "defaultData/", "fonts/", "font/",
    "bg/", "scripts/", "licenses/", "epub/",
)
# 壳资源根文件：模板入口 / 开关 / 界面 token。
SHELL_ROOT_FILES = {
    "js_source_template.js", "cronet.json", "18PlusList.txt",
    "ui_tokens.txt", "schema.txt",
}
# 自检 / 比对证据与待办台账：不随数据包分发。
EVIDENCE_BASENAMES = {"_selfcheck.json", "_compare-legacy.json", "_over200m.tsv"}

# 未归属原因码（tsv 第二列；第三列备注）。
REASON_SHELL = "shell"          # 壳资源（皮肤/模板/第三方 js），留 APK
REASON_DOC = "doc"              # 说明 / 法律 / 更新日志文本
REASON_LEDGER = "ledger"        # 生成台账（清单本身）
REASON_EVIDENCE = "evidence"    # 自检 / 比对证据
REASON_TODO = "todo"             # 待办工作清单
REASON_UNCLASSIFIED = "unclassified"  # 未匹配规则，需人工归类


# ---------------------------------------------------------------- 基础工具 ----
def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def member_digest(mem: dict) -> str:
    """单成员落盘字节的 SHA-256（小写 hex），与 App 侧 `PackIntegrity.memberDigest` 同口径。

    为什么分两路：分片件（超限按行切开）规划阶段已把首片字节挂在 `parts`，打包阶段直接
    对该分片字节算摘要，不再二次读源；普通件走 `sha256_file` 1 MiB 分块流式喂哈希，
    大表不整份进内存。摘要对应的是解包落位后的成员字节，供读侧逐件比对。
    """
    if mem["parts"] is not None:
        return sha256_bytes(mem["parts"][0])
    return sha256_file(os.path.join(ASSETS_DIR, mem["rel"]))


def _member_digest_map(rec: dict) -> dict[str, str]:
    """清单登记的成员摘要表；键名双兼容 `memberDigests` / `member_digests`；旧清单落空表。

    为什么落空表而不是抛错：存量清单（X105 之前打包链产物）不带成员摘要，读侧必须
    能如实标「未校验」，由调用方按旧口径收口，不能因缺字段崩在检查链上。
    """
    raw = rec.get("memberDigests")
    if raw is None:
        raw = rec.get("member_digests")
    return raw if isinstance(raw, dict) else {}


def scan_assets() -> list[tuple[str, int]]:
    """只读扫描 assets，返回 (相对路径, 字节数)，按路径排序保证确定性。"""
    items: list[tuple[str, int]] = []
    for dirpath, _dirnames, filenames in os.walk(ASSETS_DIR):
        for name in filenames:
            full = os.path.join(dirpath, name)
            rel = os.path.relpath(full, ASSETS_DIR).replace(os.sep, "/")
            items.append((rel, os.path.getsize(full)))
    items.sort(key=lambda x: x[0])
    return items


# ------------------------------------------------------------- 归类规则 ------
def classify(rel: str) -> tuple[str, str, str | None]:
    """归类单件。

    返回 (bucket, group, reason)：
    bucket ∈ P0 / P1 / P2 / P3 / UNASSIGNED / EXCLUDED；
    group 为分组键（打包片 id 的来源）；reason 仅 UNASSIGNED 时给出。
    """
    # 契约第一节：_unresolved 整目录已排除出 APK，绝不进任何片。
    if rel == "_unresolved" or rel.startswith("_unresolved/"):
        return "EXCLUDED", "_unresolved", None

    top = rel.split("/", 1)[0]
    base = os.path.basename(rel)

    # 壳资源目录优先命中（其下一切文件都不进包）。
    for shell_dir in SHELL_DIRS:
        if rel.startswith(shell_dir):
            return "UNASSIGNED", "-", REASON_SHELL

    if rel in P0_ROOT_FILES:
        return "P0", "builtin", None
    # P0 候选目录：是否进内置由预算分配阶段定，超预算整体下沉 P2。
    for cand_dir in P0_CANDIDATE_DIRS:
        if rel.startswith(cand_dir):
            return "P0CAND", "builtin", None
    if rel in P1_ROOT_FILES:
        return "P1", "core", None

    if top in SHELL_ROOT_FILES or base in SHELL_ROOT_FILES:
        return "UNASSIGNED", "-", REASON_SHELL
    if rel.endswith(".md"):
        return "UNASSIGNED", "-", REASON_DOC
    if base == "data_manifest.json":
        return "UNASSIGNED", "-", REASON_LEDGER
    if base in EVIDENCE_BASENAMES:
        return "UNASSIGNED", "-", REASON_EVIDENCE
    if base.startswith("_todo"):
        return "UNASSIGNED", "-", REASON_TODO

    # P3：书籍原文 / 高程地形。
    if rel.startswith("books/"):
        return "P3", "books", None
    if rel.startswith("map/heightmaps/"):
        return "P3", "height", None

    # P2：按子域分组。
    if rel.startswith("entity/") or rel.startswith("artifact/"):
        return "P2", "entity", None
    if rel.startswith("people/") or top.startswith("person"):
        return "P2", "people", None
    if rel.startswith("reading/"):
        return "P2", "reading", None
    if rel.startswith("lexicon/"):
        return "P2", "lexicon", None
    if rel.startswith("dict/"):
        return "P2", "dict", None
    if rel == "en_dict.bin":
        return "P2", "endict", None
    if rel.startswith("poetry/"):
        return "P2", "poetry", None
    if rel.startswith("map/"):
        return "P2", "mapgeo", None

    # 根目录业务表：地名 / 世界地名 / 典故 / 纪年 / 常用字表。
    root_tables = {
        "place.txt", "place_entity.txt", "place_name.txt", "place_geo.json",
        "world_place.txt", "world_place_en.txt", "allusion.txt",
        "era.json", "st.txt", "ts.txt", "princes.txt",
    }
    if rel in root_tables:
        return "P2", "rootdata", None

    # 兜底：不静默漏，记进未归属台账待人工归类。
    return "UNASSIGNED", "-", REASON_UNCLASSIFIED


# ------------------------------------------------------------- 分片构建 ------
def split_oversized(data: bytes, cap: int) -> list[bytes]:
    """超上限文本按行切分；保行尾换行；非文本按原始字节块兜底。"""
    if len(data) <= cap:
        return [data]
    parts: list[bytes] = []
    try:
        lines = data.splitlines(keepends=True)
        cur = bytearray()
        for line in lines:
            if cur and len(cur) + len(line) > cap:
                parts.append(bytes(cur))
                cur = bytearray()
            cur += line
        if cur:
            parts.append(bytes(cur))
    except UnicodeDecodeError:
        for i in range(0, len(data), cap):
            parts.append(data[i:i + cap])
    return parts


def _pack_slug(tier: str, group: str, index: int, total: int) -> str:
    """生成 packId；多片时补两位序号。"""
    prefix = {"P0": "p0", "P1": "p1", "P2": "p2", "P3": "p3"}[tier]
    slug = {
        "core": "core", "entity": "entity", "people": "people",
        "reading": "reading", "lexicon": "lexicon", "dict": "dict",
        "endict": "en-dict", "mapgeo": "map-geo", "rootdata": "root-data",
        "poetry": "poetry", "books": "books",
    }.get(group, group)
    pack_id = f"{prefix}-{slug}"
    if total > 1:
        pack_id = f"{pack_id}-{index + 1:02d}"
    return pack_id


def plan_packs(items: list[tuple[str, int]]) -> tuple[list[dict], list[tuple[str, str]]]:
    """归类 + 装箱，返回 (片计划列表, 未归属条目 [(rel, reason)])。

    片计划为 dict：packId / tier / group / members=[成员 dict] / parts 占位。
    """
    p0_members: list[dict] = []
    groups: dict[str, list[dict]] = {}
    unassigned: list[tuple[str, str]] = []
    p0_cand: dict[str, list[dict]] = {d: [] for d in P0_CANDIDATE_DIRS}

    def _member(rel: str, size: int, parts: list[bytes] | None = None) -> dict:
        return {"rel": rel, "size": size, "parts": parts}

    for rel, size in items:
        bucket, group, reason = classify(rel)
        if bucket == "EXCLUDED":
            continue
        if bucket == "UNASSIGNED":
            unassigned.append((rel, reason or REASON_UNCLASSIFIED))
            continue
        if bucket == "P0":
            p0_members.append(_member(rel, size))
            continue
        if bucket == "P0CAND":
            for cand_dir in P0_CANDIDATE_DIRS:
                if rel.startswith(cand_dir):
                    p0_cand[cand_dir].append(_member(rel, size))
            continue
        if bucket == "P1":
            groups.setdefault("P1:core", []).append(_member(rel, size))
            continue
        if bucket in ("P2", "P3"):
            if group == "height":
                # 高程按 区域/层级 归组：map/heightmaps/<region>/<zoom>/...；
                # 根级与区域级元文件（_index/_defects/_missing/_sample）归 meta 组。
                parts = rel.split("/")
                if len(parts) == 3:
                    height_group = "height-meta"
                elif parts[3].startswith("z"):
                    height_group = f"height-{parts[2]}-{parts[3]}"
                else:
                    height_group = f"height-{parts[2]}-meta"
                groups.setdefault(f"P3:{height_group}", []).append(_member(rel, size))
            elif group == "books":
                groups.setdefault("P3:books", []).append(_member(rel, size))
            else:
                groups.setdefault(f"{bucket}:{group}", []).append(_member(rel, size))
            continue

    # P0 预算分配：字符层五件先占，再按目录顺序吃余量；超预算整目录下沉 P2。
    p0_bytes = sum(m["size"] for m in p0_members)
    for cand_dir in P0_CANDIDATE_DIRS:
        cand = p0_cand[cand_dir]
        cand_bytes = sum(m["size"] for m in cand)
        if p0_bytes + cand_bytes <= P0_BUDGET:
            p0_members.extend(cand)
            p0_bytes += cand_bytes
        else:
            groups.setdefault("P2:rootdata", []).extend(cand)

    packs: list[dict] = []

    # P0 内置记录（不产 zip；清单内登记成员与摘要口径）。
    if p0_members:
        packs.append({
            "packId": "p0-builtin", "tier": "P0", "group": "builtin",
            "members": sorted(p0_members, key=lambda m: m["rel"]),
        })

    # 各分组贪心装箱。
    for key, members in sorted(groups.items()):
        tier, group = key.split(":", 1)
        members.sort(key=lambda m: m["rel"])
        file_cap = BOOK_FILE_CAP if group == "books" else PACK_CAP

        buckets: list[list[dict]] = [[]]
        bucket_bytes = [0]
        for mem in members:
            rel, size = mem["rel"], mem["size"]
            if bucket_bytes[-1] and bucket_bytes[-1] + size > PACK_CAP:
                buckets.append([])
                bucket_bytes.append(0)
            if size > file_cap:
                # 单文件超限：按行切成多片，分片字节此刻读一次挂到记录上，
                # 打包阶段不再二次读源，规避并发改写导致的分片数漂移。
                parts = split_oversized(_read_source(rel), file_cap)
                for idx, part in enumerate(parts):
                    part_name = f"{rel}.part{idx + 1:02d}"
                    if bucket_bytes[-1] and bucket_bytes[-1] + len(part) > PACK_CAP:
                        buckets.append([])
                        bucket_bytes.append(0)
                    buckets[-1].append(_member(part_name, len(part), parts=[part]))
                    bucket_bytes[-1] += len(part)
                continue
            buckets[-1].append(mem)
            bucket_bytes[-1] += size

        buckets = [b for b in buckets if b]
        for idx, bucket in enumerate(buckets):
            if tier == "P3" and group == "books":
                pack_id = f"p3-books-{idx + 1:02d}"
            elif tier == "P3" and group.startswith("height"):
                pack_id = f"p3-{group}"
                if len(buckets) > 1:
                    pack_id = f"{pack_id}-{idx + 1:02d}"
            else:
                pack_id = _pack_slug(tier, group, idx, len(buckets))
            packs.append({
                "packId": pack_id, "tier": tier, "group": group,
                "members": bucket,
            })

    packs.sort(key=lambda p: (p["tier"], p["packId"]))
    return packs, unassigned


def _read_source(rel: str) -> bytes:
    with open(os.path.join(ASSETS_DIR, rel), "rb") as f:
        return f.read()


# ------------------------------------------------------------- 打包与清单 ----
def build_zip(pack: dict, zip_path: str) -> tuple[int, str]:
    """把片成员写入 zip（固定时间戳、确定性条目序），返回 (包体字节, sha256)。"""
    buf = io.BytesIO()
    with zipfile.ZipFile(buf, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as zf:
        for mem in sorted(pack["members"], key=lambda m: m["rel"]):
            rel = mem["rel"]
            if mem["parts"] is not None:
                # 分片件：规划阶段已读源切好，直接取对应分片，不再二次读盘。
                payload = mem["parts"][0]
            else:
                payload = _read_source(rel)
            info = zipfile.ZipInfo(rel, date_time=ZIP_FIXED_DATETIME)
            info.compress_type = zipfile.ZIP_DEFLATED
            zf.writestr(info, payload)
    data = buf.getvalue()
    os.makedirs(os.path.dirname(zip_path), exist_ok=True)
    with open(zip_path, "wb") as f:
        f.write(data)
    return len(data), sha256_bytes(data)


def p0_digest(members: list[dict]) -> str:
    """P0 内置记录摘要：成员路径 + 字节串逐件并入哈希。"""
    h = hashlib.sha256()
    for mem in sorted(members, key=lambda m: m["rel"]):
        h.update(mem["rel"].encode("utf-8"))
        h.update(b"\0")
        h.update(_read_source(mem["rel"]))
    return h.hexdigest()


def write_manifest(packs: list[dict], generated_at: str) -> dict:
    """组装并写 manifest.json（入库）。"""
    records: list[dict] = []
    for pack in packs:
        member_paths = sorted(m["rel"] for m in pack["members"])
        # 逐件成员摘要：成员相对路径 → 落盘字节 SHA-256（小写 hex），供读侧解包后逐件复核。
        member_digests = {m["rel"]: member_digest(m) for m in pack["members"]}
        if pack["tier"] == "P0":
            records.append({
                "packId": pack["packId"],
                "tier": "P0",
                "bytes": sum(m["size"] for m in pack["members"]),
                "sha256": p0_digest(pack["members"]),
                "memberPaths": member_paths,
                "memberDigests": member_digests,
                "minCoreVersion": MIN_CORE_VERSION,
                "requires": [],
            })
        else:
            zip_path = os.path.join(DIST_PACKS_DIR, f"{pack['packId']}.zip")
            size, digest = build_zip(pack, zip_path)
            records.append({
                "packId": pack["packId"],
                "tier": pack["tier"],
                "bytes": size,
                "sha256": digest,
                "memberPaths": member_paths,
                "memberDigests": member_digests,
                "minCoreVersion": MIN_CORE_VERSION,
                "requires": [],
            })

    manifest = {
        "schema": 1,
        "generatedAtUtc": generated_at,
        "packs": records,
    }
    os.makedirs(DATA_PACKS_DIR, exist_ok=True)
    with open(MANIFEST_PATH, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write("\n")
    return manifest


def write_unassigned(unassigned: list[tuple[str, str]]) -> None:
    os.makedirs(DATA_PACKS_DIR, exist_ok=True)
    with open(UNASSIGNED_TSV, "w", encoding="utf-8") as f:
        f.write("# path\treason\tnote\n")
        for rel, reason in sorted(unassigned):
            f.write(f"{rel}\t{reason}\t\n")


# ------------------------------------------------------------- 子命令实现 ----
def parse_fixed_time(text: str | None) -> str:
    if not text:
        return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")
    dt = datetime.fromisoformat(text.replace("Z", "+00:00"))
    if dt.tzinfo is None:
        dt = dt.replace(tzinfo=timezone.utc)
    return dt.astimezone(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")


def cmd_build(fixed_time: str | None) -> dict:
    items = scan_assets()
    packs, unassigned = plan_packs(items)
    generated_at = parse_fixed_time(fixed_time)
    manifest = write_manifest(packs, generated_at)
    write_unassigned(unassigned)
    return manifest


def tier_stats(packs: list[dict]) -> dict:
    stats: dict[str, dict] = {}
    for pack in packs:
        st = stats.setdefault(pack["tier"], {"count": 0, "bytes": 0})
        st["count"] += 1
        st["bytes"] += pack["bytes"]
    return stats


def cmd_check() -> int:
    if not os.path.exists(MANIFEST_PATH):
        print(f"MANIFEST-MISSING: {MANIFEST_PATH}")
        return 1
    with open(MANIFEST_PATH, "r", encoding="utf-8") as f:
        manifest = json.load(f)

    # 三档归集：硬不符 / 未校验（旧清单无成员摘要表，不许算通过）/ 已逐件复核通过。
    failures: list[str] = []
    unverified: list[str] = []
    checked_ok = 0

    for rec in manifest["packs"]:
        pid = rec["packId"]
        expected = _member_digest_map(rec)

        if rec["tier"] == "P0":
            # P0 内置成员落在 assets 源目录：先保既有在场 / 空文件闸，再进与 P1+ 同一套
            # 成员摘要链（重算源文件字节 SHA-256 与清单登记值逐件比对），不再顶部直归完好。
            for rel in rec["memberPaths"]:
                src = os.path.join(ASSETS_DIR, rel)
                if not os.path.exists(src):
                    failures.append(f"{pid}: 成员缺失 {rel}")
                    continue
                if os.path.getsize(src) <= 0:
                    failures.append(f"{pid}: 成员空文件 {rel}")
            if not expected:
                unverified.append(pid)
                continue
            pack_ok = True
            for rel in rec["memberPaths"]:
                src = os.path.join(ASSETS_DIR, rel)
                if not os.path.exists(src):
                    continue
                want = expected.get(rel)
                if want is None:
                    failures.append(f"{pid}:{rel} 清单缺成员摘要")
                    pack_ok = False
                    continue
                actual = sha256_file(src)
                if actual.lower() != str(want).lower():
                    failures.append(f"{pid}:{rel} 成员摘要不符 期望 {want} 实际 {actual}")
                    pack_ok = False
            if pack_ok:
                checked_ok += 1
            continue

        zip_path = os.path.join(DIST_PACKS_DIR, f"{pid}.zip")
        if not os.path.exists(zip_path):
            failures.append(f"{pid}: 包体缺失 {zip_path}")
            continue
        actual_bytes = os.path.getsize(zip_path)
        if actual_bytes != rec["bytes"]:
            failures.append(f"{pid}: 字节不符（清单 {rec['bytes']} / 实况 {actual_bytes}）")
        if sha256_file(zip_path) != rec["sha256"]:
            failures.append(f"{pid}: sha256 不符")
        with zipfile.ZipFile(zip_path) as zf:
            names = set(zf.namelist())
            for rel in rec["memberPaths"]:
                if rel not in names:
                    failures.append(f"{pid}: 成员缺失于包内 {rel}")
        if not expected:
            # 旧清单无成员摘要表：归档摘要解包后不可复算，本片如实记「未校验」，不计通过。
            unverified.append(pid)
            continue
        pack_ok = True
        with zipfile.ZipFile(zip_path) as zf:
            for rel in rec["memberPaths"]:
                if rel not in names:
                    continue
                want = expected.get(rel)
                if want is None:
                    failures.append(f"{pid}:{rel} 清单缺成员摘要")
                    pack_ok = False
                    continue
                actual = sha256_bytes(zf.read(rel))
                if actual.lower() != str(want).lower():
                    failures.append(f"{pid}:{rel} 成员摘要不符 期望 {want} 实际 {actual}")
                    pack_ok = False
        if pack_ok:
            checked_ok += 1

    total = len(manifest["packs"])
    if failures:
        for line in failures:
            print(f"✗ {line}")
        print(f"DATA-PACKS-CHECK: FAIL（{len(failures)} 处不符 / {total} 片；未校验 {len(unverified)} 片）")
        return 1
    if unverified:
        for pid in unverified:
            print(f"! {pid}: 未校验（清单缺 memberDigests，不计通过）")
        print(f"DATA-PACKS-CHECK: WARN（{len(unverified)} 片未校验；{checked_ok} 片成员摘要逐件一致）")
        return 1
    print(f"DATA-PACKS-CHECK: PASS（{total} 片成员摘要与落盘字节逐件一致）")
    return 0


def cmd_dry_run() -> int:
    items = scan_assets()
    packs, unassigned = plan_packs(items)
    print("== 分片计划（dry-run，不落盘）==")
    by_tier: dict[str, list[dict]] = {}
    for pack in packs:
        by_tier.setdefault(pack["tier"], []).append(pack)
    for tier in ("P0", "P1", "P2", "P3"):
        tier_packs = by_tier.get(tier, [])
        total = sum(m["size"] for p in tier_packs for m in p["members"])
        print(f"{tier}: {len(tier_packs)} 片 / 成员源字节 {total}")
        for pack in tier_packs:
            members = len(pack["members"])
            pbytes = sum(m["size"] for m in pack["members"])
            print(f"  - {pack['packId']}: {members} 成员 / {pbytes} 字节")
    print(f"_unassigned: {len(unassigned)} 条")
    return 0


def _collect_source_members(zip_path: str) -> dict[str, bytes]:
    """读包内全部条目，按分片件归并回源文件字节。"""
    collected: dict[str, bytes] = {}
    with zipfile.ZipFile(zip_path) as zf:
        for name in zf.namelist():
            data = zf.read(name)
            if re.search(r"\.part\d{2}$", name):
                source_rel = re.sub(r"\.part\d{2}$", "", name)
                collected[source_rel] = collected.get(source_rel, b"") + data
            else:
                collected[name] = data
    return collected


def cmd_self_test() -> int:
    # 缺件才补建；已存在则复用，不重写清单时间戳（幂等口径）。
    if not os.path.exists(MANIFEST_PATH) or not os.path.isdir(DIST_PACKS_DIR):
        cmd_build(None)
    with open(MANIFEST_PATH, "r", encoding="utf-8") as f:
        manifest = json.load(f)

    chosen: list[dict] = []
    for tier in ("P1", "P2", "P3"):
        for rec in manifest["packs"]:
            if rec["tier"] == tier:
                chosen.append(rec)
                break
    if len(chosen) < 3:
        print(f"SELFTEST: SKIP（可测片不足 3，实得 {len(chosen)}）")
        return 1

    all_ok = True
    for rec in chosen:
        pid = rec["packId"]
        zip_path = os.path.join(DIST_PACKS_DIR, f"{pid}.zip")
        ok = True
        detail: list[str] = []
        with zipfile.ZipFile(zip_path) as zf:
            names = set(zf.namelist())
            for rel in rec["memberPaths"]:
                if rel not in names:
                    ok = False
                    detail.append(f"缺成员 {rel}")
        extracted = _collect_source_members(zip_path)
        for source_rel, payload in extracted.items():
            src = os.path.join(ASSETS_DIR, source_rel)
            if not os.path.exists(src):
                ok = False
                detail.append(f"源缺失 {source_rel}")
                continue
            with open(src, "rb") as f:
                if f.read() != payload:
                    ok = False
                    detail.append(f"字节不符 {source_rel}")
        status = "PASS" if ok else "FAIL"
        if not ok:
            all_ok = False
        print(f"SELFTEST: {pid} {status}（成员 {len(rec['memberPaths'])}）"
              + ("" if ok else " | " + "; ".join(detail)))
    print("SELFTEST: " + ("ALL PASS（三片解包逐字节比对一致）" if all_ok else "FAIL"))
    return 0 if all_ok else 1


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="数据包切片生成器（契约 60MiB 四档分层）")
    ap.add_argument("--check", action="store_true", help="只比对现有清单与实况，不重写")
    ap.add_argument("--dry-run", action="store_true", help="只打印分片计划与总字节")
    ap.add_argument("--self-test", action="store_true",
                    help="解包三片到临时目录与源文件逐字节比对")
    ap.add_argument("--fixed-time", metavar="ISO",
                    help="固定 generatedAtUtc（如 2026-12-03T00:00:00Z），保证幂等")
    args = ap.parse_args(argv)

    if args.check:
        return cmd_check()
    if args.dry_run:
        return cmd_dry_run()
    if args.self_test:
        return cmd_self_test()

    manifest = cmd_build(args.fixed_time)
    stats = tier_stats(manifest["packs"])
    print(f"BUILD: 写入 {MANIFEST_PATH}")
    for tier in ("P0", "P1", "P2", "P3"):
        st = stats.get(tier, {"count": 0, "bytes": 0})
        print(f"{tier}: {st['count']} 片 / {st['bytes']} 字节")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
