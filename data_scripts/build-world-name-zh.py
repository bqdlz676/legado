#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界地名中文名回填（GeoNames alternateNamesV2 -> 中文名旁表 + 源锚列）。

为什么独立成脚本
  世界三表（city / admin1 / country）既有 ``name_zh`` 列几乎全空；中文名只能认
  GeoNames alternateNames 源表里真实带 zh 语区标签的记录，**不许音译造名、不许凭
  常识译名补「纽约」「伦敦」**。本脚本只读离线快照（或按 Range 分片续传拉取），流式
  过滤整包 alternateNamesV2.txt（解压后约 1.5 GB，绝不整表读进内存），产出：

产物
  - ``map/world/world_name_zh.tsv``：id / name_zh / aliases / lang / is_preferred /
    source（``geonames-alt:<alternateNameId>``）。同一 id 多个中文名全保留，排序后
    第一个作主名，其余进别名列（``;`` 分隔）。
  - 三主表**追加列** ``name_zh_src``：写主名对应的 ``geonames-alt:<altId>``，无则空；
    既有列与既有行其余字段字节不变（只在行尾追加一个制表位 + 值）。
  - ``map/world/world_unresolved.tsv``：补到中文名的行销账；world 域台账同步销账，
    留痕写 ``_unresolved/_retired.tsv``；补不到的按源库观测重分三类 reason。

口径纪律
  - 语区白名单：``zh / zh-Hans / zh-Hant / zh-CN / zh-TW``；其余语区一律不进旁表。
  - 主名优先序：``isPreferredName=1`` > ``zh-Hans(zh-CN)`` > ``zh`` > ``zh-Hant(zh-TW)``；
    同层按 alternateNameId 升序，保证两次跑出字节一致。
  - 流式：源 txt 逐行解压过滤；watch 集合只存 id 与命中记录，不整包驻留。
  - 幂等：旁表按数字 id 排序；主表/未解表保持原行序，仅追加/过滤；产物不含时间戳。
  - 纯标准库；不跑编译；不做 git 写。

用法（仓库根）
  python3 data_scripts/build-world-name-zh.py              # 缺包则 Range 分片下载后装配
  python3 data_scripts/build-world-name-zh.py --offline    # 不联网，只用在盘快照
  python3 data_scripts/build-world-name-zh.py --check      # 只读复核，不写任何产物
  python3 data_scripts/build-world-name-zh.py --jobs 3 --chunk 1000000
"""
from __future__ import annotations

import argparse
import hashlib
import json
import random
import re
import sys
import threading
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
WORLD_DIR = ASSETS / "map" / "world"
CACHE_DIR = ROOT / "data_scripts" / "_cache" / "geonames-20261202"
ZIP_PATH = CACHE_DIR / "alternateNamesV2.zip"
MEMBER_NAME = "alternateNamesV2.txt"
SIDE_TSV = WORLD_DIR / "world_name_zh.tsv"
UNRES_TSV = WORLD_DIR / "world_unresolved.tsv"

SOURCE_URL = "https://download.geonames.org/export/dump/alternateNamesV2.zip"
ALLOWED_HOST = "download.geonames.org"
# 128 KiB 小片：慢链实测单连接 18–29 KB/s，1 MiB 片要 50–200s 跑不完会被看门狗
# 弃线卡死在分片边界；小片 6–7s 一片，既低于代理截断线（约 1.25 MiB）又能续传。
CHUNK_BYTES = 131_072
RETRY_ATTEMPTS = 8
HTTP_TIMEOUT = 30                # 单次 socket 读写超时；代理僵连靠看门狗兜底
CHUNK_HARD_TIMEOUT = 60          # 单片看门狗上限：超时弃线重连，防套接字假死拖死整路
DEFAULT_JOBS = 3

# 三主表：文件名 / id 列下标 / 国家列下标。既有列序不动，只在表尾追加 name_zh_src。
MAIN_TABLES = [
    ("world_city.tsv", 0, 1),
    ("world_admin1.tsv", 0, 1),
    ("world_country.tsv", 0, 1),
]
SRC_COL = "name_zh_src"
SRC_PREFIX = "geonames-alt:"

# 中文名语区白名单；zh-CN 并入简体层，zh-TW 并入繁体层。
ZH_LANGS = {"zh", "zh-Hans", "zh-Hant", "zh-CN", "zh-TW"}
LANG_TIER = {"zh-Hans": 1, "zh-CN": 1, "zh": 2, "zh-Hant": 3, "zh-TW": 3}

# 补不到的三类 reason（字面量进表，勿改；报告与门禁按此对账）。
R_NO_ALT = "GeoNames 无 zh 记录"   # 源库对该 id 连一条 alternate name 都没有
R_EN_ONLY = "仅英文名"            # 源库有 alt，但只有 en 系，无 zh
R_LOCAL_ONLY = "语区本就无中译"    # 源库有本地/其他语 alt，无 en 也无 zh
OLD_NO_ZH = "无中文名"
# 非译名类旧 reason（边界框 / 首都坐标）：本单只补中文名，原样保留不重分。
NON_TRANSLATION_REASONS = {"无国界框可判", "无首都坐标"}

# 流式扫描时挂在 watch 集合上的观测位：bit0=有任意 alt，bit1=有 en 系 alt。
FLAG_ANY = 1
FLAG_EN = 2

SIDE_HEADER = ["id", "name_zh", "aliases", "lang", "is_preferred", "source"]


# --------------------------------------------------------------------------- #
# 基础工具
# --------------------------------------------------------------------------- #

def sanitize(cell: str) -> str:
    """单元格去制表符/换行，避免撑破 TSV 列；首尾空白裁掉。"""
    return (cell or "").replace("\t", " ").replace("\r", " ").replace("\n", " ").strip()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def check_host_allowed(url: str) -> None:
    m = re.match(r"^https://([^/]+)/", url)
    if not m or m.group(1).lower() != ALLOWED_HOST:
        raise ValueError(f"域名不在 GeoNames 放行清单内，拒绝联网：{url}")


def http_get(url: str, range_spec: str | None) -> tuple[bytes, dict]:
    headers = {"User-Agent": "luowen-data-builder/1.0 (world gazetteer zh names)"}
    if range_spec:
        headers["Range"] = range_spec
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
        return resp.read(), dict(resp.headers)


def http_get_watchdog(url: str, range_spec: str | None) -> tuple[bytes, dict]:
    """分片取数加硬看门狗：代理僵连不触发 socket 超时时，到点弃线抛超时重连。

    为什么另起线程：urlopen 阻塞在僵死代理上时主线程无法自醒；daemon 线程随进程退出，
    弃掉的旧连接由代理侧超时回收，不泄漏句柄到下一分片。
    """
    box: dict[str, object] = {}

    def work() -> None:
        try:
            box["body"], box["headers"] = http_get(url, range_spec)
        except Exception as exc:  # 透传给上层重试计数
            box["err"] = exc

    t = threading.Thread(target=work, daemon=True)
    t.start()
    t.join(CHUNK_HARD_TIMEOUT)
    if t.is_alive():
        raise TimeoutError(f"分片看门狗超时（{CHUNK_HARD_TIMEOUT}s）@{range_spec}")
    if "err" in box:
        raise box["err"]  # type: ignore[misc]
    return box["body"], box["headers"]  # type: ignore[return-value]


def head_length(url: str) -> int | None:
    try:
        check_host_allowed(url)
        req = urllib.request.Request(url, method="HEAD")
        with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
            cl = resp.headers.get("Content-Length")
            return int(cl) if cl else None
    except (urllib.error.URLError, ValueError, OSError):
        return None


# --------------------------------------------------------------------------- #
# B 补源：3 路 Range 分片续传（单进程内线程并发；进程已由外层 nice -n 10 降优先级）
# --------------------------------------------------------------------------- #

def download_zip(dest: Path, jobs: int, chunk: int) -> dict:
    """分片下载整包到 dest；part 文件按段续传，拼回后 testzip 校验。返回测速统计。"""
    check_host_allowed(SOURCE_URL)
    CACHE_DIR.mkdir(parents=True, exist_ok=True)

    if dest.is_file():
        try:
            with zipfile.ZipFile(dest) as zf:
                if zf.testzip() is None:
                    return {"downloaded": False, "bytes": dest.stat().st_size,
                            "elapsed_s": 0.0, "note": "在盘完整，跳过下载"}
        except (zipfile.BadZipFile, OSError):
            pass  # 残留坏包，重下

    total = head_length(SOURCE_URL)
    if total is None:
        raise OSError("HEAD 取不到 Content-Length，无法分片")
    seg = (total + jobs - 1) // jobs
    parts = [dest.with_name(dest.name + f".part{i}") for i in range(jobs)]
    t0 = time.monotonic()
    errors: list[Exception] = []
    lock = threading.Lock()

    def worker(i: int) -> None:
        lo = i * seg
        hi = min(total, lo + seg) - 1
        if lo > hi:
            return
        part = parts[i]
        have = part.stat().st_size if part.is_file() else 0
        # 残留段超出本段长度（整包变短等），作废重来。
        if have > (hi - lo + 1):
            part.unlink(missing_ok=True)
            have = 0
        pos = lo + have
        mode = "ab" if have else "wb"
        with part.open(mode) as buf:
            while pos <= hi:
                end = min(pos + chunk - 1, hi)
                body = b""
                last_err: Exception | None = None
                for attempt in range(1, RETRY_ATTEMPTS + 1):
                    try:
                        body, _headers = http_get_watchdog(
                            SOURCE_URL, f"bytes={pos}-{end}")
                        if body:
                            break
                        last_err = OSError(f"空分片 @{pos}")
                    except Exception as exc:  # 代理断连/超时：退避重试
                        last_err = exc
                        time.sleep(min(2 * attempt, 10))
                if not body:
                    with lock:
                        errors.append(last_err or OSError(f"分片失败 @{pos}"))
                    return
                buf.write(body)
                buf.flush()
                pos += len(body)

    threads = [threading.Thread(target=worker, args=(i,), daemon=True)
               for i in range(jobs)]
    for t in threads:
        t.start()
    for t in threads:
        t.join()
    if errors:
        raise OSError(f"分片下载失败：{errors[0]!r}")

    # 顺序拼接三段（段边界由 Range 保证），拼完删 part。
    tmp = dest.with_name(dest.name + ".concat")
    with tmp.open("wb") as out:
        for part in parts:
            with part.open("rb") as f:
                while True:
                    buf = f.read(1 << 20)
                    if not buf:
                        break
                    out.write(buf)
    elapsed = time.monotonic() - t0
    if tmp.stat().st_size != total:
        raise OSError(f"拼包长度不符：{tmp.stat().st_size} != {total}")
    tmp.replace(dest)
    for part in parts:
        part.unlink(missing_ok=True)

    with zipfile.ZipFile(dest) as zf:
        if zf.testzip() is not None:
            raise zipfile.BadZipFile("zip testzip 校验失败")
    return {"downloaded": True, "bytes": total, "elapsed_s": round(elapsed, 2),
            "kb_s": round(total / elapsed / 1024, 1) if elapsed > 0 else 0.0}


# --------------------------------------------------------------------------- #
# 主表 / 未解表读取
# --------------------------------------------------------------------------- #

def read_main_tables() -> tuple[dict[str, dict], dict[str, list]]:
    """读三主表。返回 (watch{id: {"country":str, "tables":[name]}}, rows{file:[lines]})。"""
    watch: dict[str, dict] = {}
    raw: dict[str, list[str]] = {}
    for fname, id_col, cc_col in MAIN_TABLES:
        path = WORLD_DIR / fname
        lines = path.read_text(encoding="utf-8").splitlines()
        raw[fname] = lines
        for line in lines[1:]:  # 首行为注释表头
            if not line.strip():
                continue
            cols = line.split("\t")
            if len(cols) <= id_col:
                continue
            gid = cols[id_col].strip()
            if not gid:
                continue
            cc = cols[cc_col].strip() if len(cols) > cc_col else ""
            ent = watch.setdefault(gid, {"country": cc, "tables": []})
            ent["tables"].append(fname)
    return watch, raw


def read_unresolved() -> tuple[list[str], list[list[str]]]:
    lines = UNRES_TSV.read_text(encoding="utf-8").splitlines()
    header, rows = lines[0], []
    for line in lines[1:]:
        if not line.strip():
            continue
        rows.append(line.split("\t"))
    return [header], rows


# --------------------------------------------------------------------------- #
# C 流式抽取：只命中 watch 集合；zh 记录全留，另观测 en/any 位供 reason 分类
# --------------------------------------------------------------------------- #

def scan_source(watch: set[str]) -> tuple[dict[str, list], dict[str, int], int]:
    """流式扫 alternateNamesV2.txt。

    返回 (zh_records{gid: [(pref_tier, lang_tier, altId, name, pref, lang)]},
          flags{gid: int}, 源总行数)。
    """
    zh_records: dict[str, list] = {}
    flags: dict[str, int] = {}
    total_lines = 0
    with zipfile.ZipFile(ZIP_PATH) as zf:
        names = zf.namelist()
        member = MEMBER_NAME if MEMBER_NAME in names else next(
            (n for n in names if n.endswith(".txt")), names[0])
        with zf.open(member) as fh:
            for raw in fh:
                total_lines += 1
                line = raw.rstrip(b"\r\n").decode("utf-8", errors="ignore")
                if not line:
                    continue
                cols = line.split("\t")
                if len(cols) < 5:
                    continue
                alt_id, gid, iso, name, pref = cols[0].strip(), cols[1].strip(), \
                    cols[2].strip(), cols[3], cols[4].strip()
                if gid not in watch:
                    continue
                fl = flags.get(gid, 0) | FLAG_ANY
                # en 系：en / en-US / en-GB；不纳 enm（中古英语）等前缀相近标签。
                if iso == "en" or iso.startswith("en-"):
                    fl |= FLAG_EN
                flags[gid] = fl
                if iso in ZH_LANGS:
                    clean_name = sanitize(name)
                    if not clean_name:
                        continue
                    pref_tier = 0 if pref == "1" else 1
                    rec = (pref_tier, LANG_TIER[iso], int(alt_id), clean_name,
                           pref, iso)
                    zh_records.setdefault(gid, []).append(rec)
    return zh_records, flags, total_lines


def resolve_id(recs: list[tuple]) -> tuple[tuple, list[str]]:
    """主名排序 + 别名去重。返回 (primary, aliases)。"""
    recs = sorted(recs, key=lambda r: (r[0], r[1], r[2]))
    primary = recs[0]
    aliases: list[str] = []
    seen = {primary[3]}
    for rec in recs[1:]:
        if rec[3] not in seen:
            seen.add(rec[3])
            aliases.append(rec[3])
    return primary, aliases


# --------------------------------------------------------------------------- #
# D 产物一：中文名旁表
# --------------------------------------------------------------------------- #

def write_side_table(resolved: dict[str, tuple[tuple, list[str]]]) -> None:
    tmp = SIDE_TSV.with_suffix(".tsv.tmp")
    with tmp.open("w", encoding="utf-8", newline="") as f:
        f.write("#" + "\t".join(SIDE_HEADER) + "\n")
        for gid in sorted(resolved, key=lambda x: int(x)):
            primary, aliases = resolved[gid]
            _pt, _lt, alt_id, name_zh, pref, lang = primary
            f.write("\t".join([
                gid, name_zh, ";".join(aliases), lang, pref,
                SRC_PREFIX + str(alt_id),
            ]) + "\n")
    tmp.replace(SIDE_TSV)


# --------------------------------------------------------------------------- #
# E 产物二：三主表追加 name_zh_src 列（既有字节前缀不动）
# --------------------------------------------------------------------------- #

def backfill_tables(raw: dict[str, list[str]],
                    src_by_id: dict[str, str]) -> dict[str, int]:
    """追加（或二次运行时覆写）name_zh_src 列。

    幂等口径：表头已带 SRC_COL 时原地替换该列值，不再追加第二列；既有列与既有行
    其余字段字节不动。
    """
    counts: dict[str, int] = {}
    for fname, id_col, _cc in MAIN_TABLES:
        lines = raw[fname]
        out_path = WORLD_DIR / fname
        tmp = out_path.with_suffix(".tsv.tmp")
        header_cols = lines[0].lstrip("#").split("\t")
        if SRC_COL in header_cols:
            src_idx = header_cols.index(SRC_COL)
            new_header = lines[0]
        else:
            src_idx = len(header_cols)
            new_header = lines[0].rstrip("\n") + "\t" + SRC_COL
        filled = 0
        with tmp.open("w", encoding="utf-8", newline="") as f:
            f.write(new_header + "\n")
            for line in lines[1:]:
                if not line.strip():
                    f.write("\n")
                    continue
                cols = line.split("\t")
                gid = cols[id_col].strip()
                src = src_by_id.get(gid, "")
                if src:
                    filled += 1
                # 补齐到锚列下标，再覆写锚列；列宽对齐表头。
                while len(cols) <= src_idx:
                    cols.append("")
                cols[src_idx] = src
                f.write("\t".join(cols) + "\n")
        tmp.replace(out_path)
        counts[fname] = filled
    return counts


# --------------------------------------------------------------------------- #
# F 产物三：未解表销账 + reason 三类重分
# --------------------------------------------------------------------------- #

def classify(flags: dict[str, int], gid: str) -> str:
    fl = flags.get(gid, 0)
    if not (fl & FLAG_ANY):
        return R_NO_ALT
    if fl & FLAG_EN:
        return R_EN_ONLY
    return R_LOCAL_ONLY


def rewrite_unresolved(resolved_ids: set[str],
                       flags: dict[str, int]) -> dict[str, int]:
    _header, rows = read_unresolved()
    retired = 0
    buckets = {R_NO_ALT: 0, R_EN_ONLY: 0, R_LOCAL_ONLY: 0,
               "保留非译名类": 0}
    kept: list[list[str]] = []
    for cols in rows:
        gid = cols[0].strip()
        if gid in resolved_ids:
            retired += 1  # 销账：不进新源表；台账留痕由 retire_world_ledger 写 _retired.tsv
            continue
        reason = cols[1].strip() if len(cols) > 1 else ""
        if reason == OLD_NO_ZH:
            cols[1] = classify(flags, gid)
            buckets[cols[1]] += 1
        else:
            buckets["保留非译名类"] += 1
        kept.append(cols)

    tmp = UNRES_TSV.with_suffix(".tsv.tmp")
    with tmp.open("w", encoding="utf-8", newline="") as f:
        f.write("#id\treason\tsubject\tcountry\ttriedSources\tnextSources\tretryPolicy\n")
        for cols in kept:
            f.write("\t".join(sanitize(c) for c in cols) + "\n")
    tmp.replace(UNRES_TSV)
    return {"retired": retired, "buckets": buckets}


def _tsv_meta(path: Path) -> dict:
    """行数（去注释表头/空行）/ 字节 / sha256，口径与既有 world/_index.json 一致。"""
    rows = 0
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.lstrip().startswith("#"):
            rows += 1
    return {"rows": rows, "bytes": path.stat().st_size,
            "sha256": sha256_file(path)}


def update_index(resolved_count: int, unresolved_after: int) -> None:
    """随产物同步 world/_index.json：文件行数/字节/sha、未决计数、中文名旁表登记。

    为什么生成器内做：索引 sha 漂移会被 manifest 复核判红；本单改了哪些表就在这里
    逐件重算，不手填数字。既有条目顺序不动，只更新值与新增旁表条目。
    """
    import json as _json
    index_path = WORLD_DIR / "_index.json"
    index = _json.loads(index_path.read_text(encoding="utf-8"))

    for fname, _i, _c in MAIN_TABLES:
        index["files"][fname] = _tsv_meta(WORLD_DIR / fname)
    index["files"]["world_unresolved.tsv"] = _tsv_meta(UNRES_TSV)
    index["files"]["world_name_zh.tsv"] = _tsv_meta(SIDE_TSV)

    snap = index.setdefault("sourceSnapshot", {})
    snap["sourceAlternateNames"] = "alternateNamesV2.zip"
    snap.setdefault("sourceSha256", {})["alternateNamesV2.zip"] = sha256_file(ZIP_PATH)

    totals = index.setdefault("totals", {})
    totals["unresolved"] = unresolved_after
    totals["zhNames"] = resolved_count
    index["note"] = ("世界现代地名层；国家/一级区/城镇三级，id 取 GeoNames geonameid。"
                     "中文名以 world_name_zh.tsv 旁表为准（GeoNames alternateNames zh 语区），"
                     "主表 name_zh_src 列记源锚 geonames-alt:<alternateNameId>，未命中留空。")

    tmp = index_path.with_suffix(".json.tmp")
    tmp.write_text(_json.dumps(index, ensure_ascii=False, indent=2) + "\n",
                   encoding="utf-8")
    tmp.replace(index_path)


LEDGER_DIR = ASSETS / "_unresolved"
WORLD_LEDGER = LEDGER_DIR / "world.tsv"
RETIRED_FILE = LEDGER_DIR / "_retired.tsv"
LEDGER_COLUMNS = ["id", "domain", "subject", "missingFields", "triedSources",
                  "nextSources", "retryPolicy", "attempts", "lastAttemptUtc",
                  "status", "note"]
RETIRED_COLUMNS = ["id", "domain", "subject", "retiredFromSource",
                   "retiredAtUtc", "note"]


def _now_utc() -> str:
    import datetime
    return datetime.datetime.now(datetime.timezone.utc).strftime(
        "%Y-%m-%dT%H:%M:%SZ")


def retire_world_ledger() -> dict:
    """只对 world 域台账销账（不动 people/place/water 等其他域台账）。

    口径沿用 collect-unresolved.py --sync-ledger：源表已无的 id 从 world.tsv 移出，
    追加留痕到 _retired.tsv；保留行的 attempts / lastAttemptUtc / status / note 不动。
    为什么不调全局 sync-ledger：该脚本会重写全部域台账文件，本单爆炸半径只限 world。
    """
    _h, rows = read_unresolved()
    new_by_id: dict[str, dict] = {}
    for cols in rows:
        gid = cols[0].strip()
        lid = "world-" + gid
        entry = {
            "id": lid, "domain": "world",
            "subject": cols[2].strip() if len(cols) > 2 else "",
            "missingFields": cols[1].strip() if len(cols) > 1 else "",
            "triedSources": cols[4].strip() if len(cols) > 4 else "",
            "nextSources": cols[5].strip() if len(cols) > 5 else "",
            "retryPolicy": cols[6].strip() if len(cols) > 6 else "",
        }
        # 同一 gid 源表多行（多 reason）时首行胜出，与 collect-unresolved.py
        # 的 registry.setdefault(id, row) 口径一致；末行覆盖会让台账对象名/原因
        # 与采集器推导不一致，被完整性闸判「对象名不一致」。
        new_by_id.setdefault(lid, entry)

    old_by_id: dict[str, dict] = {}
    if WORLD_LEDGER.is_file():
        for line in WORLD_LEDGER.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if c[0] == "id":
                continue
            padded = (c + [""] * len(LEDGER_COLUMNS))[:len(LEDGER_COLUMNS)]
            old_by_id[padded[0]] = dict(zip(LEDGER_COLUMNS, padded))

    out: dict[str, dict] = {}
    for lid, nrow in new_by_id.items():
        old = old_by_id.get(lid)
        merged = dict(nrow)
        if old:  # 保留已重试记录与状态，不清零
            for k in ("attempts", "lastAttemptUtc", "status", "note"):
                merged[k] = old.get(k, "")
        else:
            merged.update({"attempts": "0", "lastAttemptUtc": "",
                           "status": "NEW", "note": ""})
        out[lid] = merged

    retired_existing: dict[str, dict] = {}
    if RETIRED_FILE.is_file():
        for line in RETIRED_FILE.read_text(encoding="utf-8").splitlines():
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            c = line.split("\t")
            if c[0] == "id":
                continue
            padded = (c + [""] * len(RETIRED_COLUMNS))[:len(RETIRED_COLUMNS)]
            retired_existing[padded[0]] = dict(zip(RETIRED_COLUMNS, padded))

    retired_added = 0
    now = _now_utc()
    for lid, old in old_by_id.items():
        if lid in new_by_id or lid in retired_existing:
            continue
        retired_existing[lid] = {
            "id": lid, "domain": "world",
            "subject": old.get("subject", ""),
            "retiredFromSource": "", "retiredAtUtc": now,
            "note": old.get("note", ""),
        }
        retired_added += 1

    # 写 world 台账：按 id 排序、统一 11 列，口径同 write_domain_ledger。
    tmp = WORLD_LEDGER.with_suffix(".tsv.tmp")
    with tmp.open("w", encoding="utf-8", newline="") as f:
        f.write("# world 域未解台账（build-world-name-zh.py 销账；"
                "统一 schema 见 README.md）\n")
        f.write("\t".join(LEDGER_COLUMNS) + "\n")
        for lid in sorted(out):
            f.write("\t".join(sanitize(out[lid].get(c, ""))
                              for c in LEDGER_COLUMNS) + "\n")
    tmp.replace(WORLD_LEDGER)

    # 留痕全量覆写（既有时间戳保留，不反复重写）。
    rtmp = RETIRED_FILE.with_suffix(".tsv.tmp")
    with rtmp.open("w", encoding="utf-8", newline="") as f:
        f.write("# _retired.tsv — 源表已无的 id 从域台账移出，不在此删除。\n")
        f.write("\t".join(RETIRED_COLUMNS) + "\n")
        for lid in sorted(retired_existing):
            f.write("\t".join(sanitize(retired_existing[lid].get(c, ""))
                              for c in RETIRED_COLUMNS) + "\n")
    rtmp.replace(RETIRED_FILE)
    return {"retained": len(out), "retired_added": retired_added}


# --------------------------------------------------------------------------- #
# G 抽样自检：回源核对 alternateNameId / geonameid / 中文串逐字一致
# --------------------------------------------------------------------------- #

def load_side_table() -> list[dict]:
    rows: list[dict] = []
    if not SIDE_TSV.is_file():
        return rows
    for line in SIDE_TSV.read_text(encoding="utf-8").splitlines()[1:]:
        if not line.strip():
            continue
        gid, name_zh, aliases, lang, pref, source = line.split("\t")
        alt_id = source[len(SRC_PREFIX):]
        rows.append({"id": gid, "name_zh": name_zh, "alt_id": alt_id,
                     "aliases": aliases, "lang": lang, "pref": pref})
    return rows


def sample_self_check(rows: list[dict], sample_ratio: float = 0.003,
                      min_n: int = 50) -> dict:
    import math
    n = len(rows)
    k = max(min_n, math.ceil(n * sample_ratio))  # 千分之三，向上取整；下限 50
    k = min(k, n)
    seed = hashlib.sha256("|".join(r["id"] for r in rows).encode()).hexdigest()
    rng = random.Random(seed)
    picked = rng.sample(rows, k)
    want = {r["alt_id"]: r for r in picked}

    found: dict[str, tuple[str, str]] = {}
    with zipfile.ZipFile(ZIP_PATH) as zf:
        names = zf.namelist()
        member = MEMBER_NAME if MEMBER_NAME in names else names[0]
        with zf.open(member) as fh:
            for raw in fh:
                line = raw.rstrip(b"\r\n").decode("utf-8", errors="ignore")
                cols = line.split("\t")
                if len(cols) < 5 or cols[0].strip() not in want:
                    continue
                found[cols[0].strip()] = (cols[1].strip(), sanitize(cols[3]))
                if len(found) == len(want):
                    break

    mismatches: list[str] = []
    for alt_id, rec in want.items():
        if alt_id not in found:
            mismatches.append(f"{rec['id']}: altId {alt_id} 源文件缺失")
            continue
        src_gid, src_name = found[alt_id]
        if src_gid != rec["id"]:
            mismatches.append(f"{rec['id']}: geonameid 不一致（源 {src_gid}）")
        if src_name != rec["name_zh"]:
            mismatches.append(f"{rec['id']}: 中文串不一致（源「{src_name}」）")
    return {"sampled": k, "checked": len(found), "mismatches": mismatches}


# --------------------------------------------------------------------------- #
# --check 复核：旁表 / 主表锚列 / 未解表与源库一致
# --------------------------------------------------------------------------- #

def verify(resolved: dict[str, tuple[tuple, list[str]]],
           src_by_id: dict[str, str]) -> list[str]:
    problems: list[str] = []
    side = {r["id"]: r for r in load_side_table()}
    if set(side) != set(resolved):
        problems.append(f"旁表 id 集合与扫描结果不符：旁表 {len(side)} / 扫描 {len(resolved)}")
    for gid, (primary, aliases) in resolved.items():
        if gid not in side:
            continue
        _pt, _lt, alt_id, name_zh, pref, lang = primary
        row = side[gid]
        if row["name_zh"] != name_zh or row["alt_id"] != str(alt_id) \
                or row["pref"] != pref or row["lang"] != lang:
            problems.append(f"{gid}: 旁表行与扫描结果不符")
        expect_aliases = ";".join(aliases)
        if row["aliases"] != expect_aliases:
            problems.append(f"{gid}: 别名列不符")

    # 主表锚列与旁表 source 一致。
    for fname, id_col, _cc in MAIN_TABLES:
        lines = (WORLD_DIR / fname).read_text(encoding="utf-8").splitlines()
        header = lines[0].split("\t")
        if SRC_COL not in header:
            problems.append(f"{fname}: 缺 {SRC_COL} 列")
            continue
        src_idx = header.index(SRC_COL)
        for line in lines[1:]:
            if not line.strip():
                continue
            cols = line.split("\t")
            gid = cols[id_col].strip()
            val = cols[src_idx].strip() if len(cols) > src_idx else ""
            expect = src_by_id.get(gid, "")
            if val != expect:
                problems.append(f"{fname} {gid}: 锚列不符（{val!r} != {expect!r}）")
                break
    return problems


# --------------------------------------------------------------------------- #
# 主流程
# --------------------------------------------------------------------------- #

def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="世界地名中文名回填生成器")
    ap.add_argument("--offline", action="store_true", help="不联网，只用在盘快照")
    ap.add_argument("--check", action="store_true", help="只读复核，不写产物")
    ap.add_argument("--jobs", type=int, default=DEFAULT_JOBS, help="下载并发路数（2-3）")
    ap.add_argument("--chunk", type=int, default=CHUNK_BYTES, help="Range 分片字节")
    ap.add_argument("--fetch-only", action="store_true",
                    help="只补源并校验 zip 完整性与源总行数，不装配产物")
    args = ap.parse_args(argv)

    stats: dict[str, object] = {}

    # B 补源
    if args.offline:
        if not ZIP_PATH.is_file():
            print(f"FAIL: --offline 但快照缺失：{ZIP_PATH}")
            return 2
        dl = {"downloaded": False, "bytes": ZIP_PATH.stat().st_size,
              "elapsed_s": 0.0, "kb_s": 0.0, "note": "offline 复用在盘快照"}
    else:
        dl = download_zip(ZIP_PATH, args.jobs, args.chunk)
    stats["download"] = dl

    with zipfile.ZipFile(ZIP_PATH) as zf:
        if zf.testzip() is not None:
            print("FAIL: zip 完整性校验失败")
            return 1
        member = MEMBER_NAME if MEMBER_NAME in zf.namelist() else zf.namelist()[0]
        member_info = zf.getinfo(member)
    stats["zip_member"] = {"name": member, "uncompressed_bytes": member_info.file_size}

    if args.fetch_only:
        line_count = 0
        with zipfile.ZipFile(ZIP_PATH) as zf, zf.open(member) as fh:
            for _ in fh:
                line_count += 1
        stats["source_total_lines"] = line_count
        stats["sha256"] = {"alternateNamesV2.zip": sha256_file(ZIP_PATH)}
        print("NAME-ZH-FETCH: PASS")
        print(json.dumps(stats, ensure_ascii=False, indent=2))
        return 0

    watch, raw = read_main_tables()
    watch_ids = set(watch)
    stats["main_rows"] = {fname: len(lines) - 1 for fname, lines in raw.items()}

    zh_records, flags, total_lines = scan_source(watch_ids)
    stats["source_total_lines"] = total_lines
    stats["zh_alt_rows_hit"] = sum(len(v) for v in zh_records.values())

    resolved: dict[str, tuple[tuple, list[str]]] = {}
    src_by_id: dict[str, str] = {}
    for gid, recs in zh_records.items():
        primary, aliases = resolve_id(recs)
        resolved[gid] = (primary, aliases)
        src_by_id[gid] = SRC_PREFIX + str(primary[2])
    stats["resolved_ids"] = len(resolved)

    per_table: dict[str, int] = {}
    for fname, id_col, _cc in MAIN_TABLES:
        cnt = 0
        for line in raw[fname][1:]:
            if line.strip() and line.split("\t")[id_col].strip() in resolved:
                cnt += 1
        per_table[fname] = cnt
    stats["resolved_per_table"] = per_table

    if args.check:
        problems = verify(resolved, src_by_id)
        sample = sample_self_check(load_side_table())
        stats["verify_problems"] = problems
        stats["sample"] = sample
        print("NAME-ZH-CHECK: " + ("PASS" if not problems and not sample["mismatches"]
              else "FAIL"))
        print(json.dumps(stats, ensure_ascii=False, indent=2))
        return 1 if problems or sample["mismatches"] else 0

    # D 旁表 / E 主表锚列 / F 未解表
    write_side_table(resolved)
    stats["backfill"] = backfill_tables(raw, src_by_id)

    _h, unres_rows = read_unresolved()
    before = len(unres_rows)
    unresolved_stats = rewrite_unresolved(set(resolved), flags)
    stats["unresolved_before"] = before
    stats["unresolved_after"] = before - unresolved_stats["retired"]
    stats["unresolved"] = unresolved_stats

    stats["ledger"] = retire_world_ledger()
    update_index(len(resolved), stats["unresolved_after"])

    sample = sample_self_check(load_side_table())
    stats["sample"] = sample
    if sample["mismatches"]:
        print("FAIL: 抽样自检不一致：")
        for m in sample["mismatches"][:20]:
            print("  ✗ " + m)
        return 1

    # 产物 sha256（幂等对照用）
    stats["sha256"] = {p.name: sha256_file(p) for p in
                       [SIDE_TSV] + [WORLD_DIR / f for f, _i, _c in MAIN_TABLES]
                       + [UNRES_TSV]}
    print("NAME-ZH-BUILD: PASS")
    print(json.dumps(stats, ensure_ascii=False, indent=2))
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
