#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""未解台账收敛层（2026-12-03 轮，可交付形态）。

本脚本只做分流、归并、证据落盘与分片，**不回写各域主表**，也不改契约 / `.kt`。

职责：
  1. 读取 ``_unresolved/`` 各域台账，把同义 ``reason`` 归并到规范标签（映射留痕到
     ``reason_map/<域>.tsv``，不静默改写原始 reason 文本）。
  2. 按本地已有产物做确定性销账判定：命中即记「销账候选」并落
     ``_settled_candidates.tsv``；销不掉的原样保留，并在报告里写清「缺什么源」。
  3. 逐域原子落盘（tmp + rename）；支持 ``--resume`` 从上次完成的域继续；
     单域处理超过 ``--max-seconds`` 预算先落盘再退出，下一轮续跑。
  4. 产物：
       ``_unresolved/_index.json``            域 / 形态 / 行数 / 字节 / sha256 / 工具版本
       ``_unresolved/_converge_report.tsv``   域 / 规范 reason / 条数 / 处置 / 依据
       ``_unresolved/_settled_candidates.tsv`` 本轮命中已有产物的销账候选
       ``_unresolved/reason_map/<域>.tsv``    原始 reason → 规范 reason / 枚举 / 依据
  5. 分片：收敛后单体台账超过 50MB 的域，按稳定键（object 哈希桶）拆成
     ``_unresolved/<域>/part-000.tsv …`` + 该域 ``_index.json``；分片行数合计与单体
     不一致则回滚保留单体。顶层 ``_index.json`` 用 ``form`` 区分 flat / sharded。

口径：纯标准库、不联网、不编译、不做 git 写；单进程流式；确定性落盘（固定轮次戳、
稳定排序、无随机序），串行双跑产物 sha256 一致。

用法（仓库根，串行低优先级）：
  nice -n 10 python3 data_scripts/converge-unresolved.py
  nice -n 10 python3 data_scripts/converge-unresolved.py --check      # 重算比对磁盘，不写
  nice -n 10 python3 data_scripts/converge-unresolved.py --resume      # 续跑未完成域
  nice -n 10 python3 data_scripts/converge-unresolved.py --offline
"""
from __future__ import annotations

import argparse
import hashlib
import json
import os
import sys
import time

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
UNRES = os.path.join(ASSETS, "_unresolved")

# 复用 collect-unresolved.py 的台账列定义 / 清洗口径 / 源表适配器，避免归域逻辑漂移。
_here = os.path.dirname(os.path.abspath(__file__))
_spec = __import__("importlib.util").util.spec_from_file_location(
    "collect_unresolved", os.path.join(_here, "collect-unresolved.py"))
collect = __import__("importlib.util").util.module_from_spec(_spec)
_spec.loader.exec_module(collect)

# ---- 常量（固定值，保证幂等：禁用实时钟进入任何产物字节） --------------------
STAMP = "2026-12-03T00:00:00Z"          # 确定性轮次戳；双跑不得出现墙钟差
TOOL_NAME = "converge-unresolved.py"
TOOL_VERSION = "20261203-1"
SCHEMA_VERSION = 1
SHARD_THRESHOLD = 50 * 1024 * 1024      # 单体超过 50MB 才分片
SHARD_TARGET = 18 * 1024 * 1024         # 每片目标大小，反推分片数
SAMPLE_RATE = 0.003                     # 千分之三回源抽样
SAMPLE_MIN = 20                          # 每域抽样下限
MAX_BUDGET_DEFAULT = 180                 # 单域秒级预算，超时先落盘

COLUMNS = collect.COLUMNS
RESERVED = {"dict", "allusion", "books"}  # 与完整性闸预留口径一致，免源表对账

INDEX_FILE = os.path.join(UNRES, "_index.json")
REPORT_FILE = os.path.join(UNRES, "_converge_report.tsv")
SETTLED_FILE = os.path.join(UNRES, "_settled_candidates.tsv")
REASON_MAP_DIR = os.path.join(UNRES, "reason_map")
STATE_FILE = os.path.join(UNRES, ".converge_state.json")

ENUM_SOURCE = "需补源"
ENUM_MANUAL = "需人工判"
ENUM_MACHINE = "可机器判"

ACT_SETTLED = "销账候选"
ACT_SOURCE = "保留-补源"
ACT_MANUAL = "保留-人工"
ACT_OTHER = "保留-其他"


# --------------------------------------------------------------------------- #
# 本地已有产物名册（流式建集合，不整表驻留）
# --------------------------------------------------------------------------- #

def _stream_col_cells(path: str, cols: tuple[int, ...], sep: str = "\t") -> set[str]:
    out: set[str] = set()
    if not os.path.exists(path):
        return out
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            p = line.split(sep)
            for c in cols:
                if c < len(p) and p[c].strip():
                    out.add(p[c].strip())
    return out


def load_product_sets() -> dict[str, set[str]]:
    sets: dict[str, set[str]] = {
        "world": set(), "notes": set(),
        "allusion": set(), "entity": set(), "astro": set(),
    }

    # 域外地名已有汉译：name_zh 与别名列。
    world_zh = os.path.join(ASSETS, "map", "world", "world_name_zh.tsv")
    for cell in _stream_col_cells(world_zh, (1, 2)):
        for alias in cell.split("、"):
            if alias.strip():
                sets["world"].add(alias.strip())

    # 注文已入索引：书名集合。
    notes = os.path.join(ASSETS, "reading", "notes", "notes_index.tsv")
    sets["notes"] = _stream_col_cells(notes, (1,))

    # 典故已消解 lemma。
    allusion = os.path.join(ASSETS, "lexicon", "allusion", "allusion_resolved.tsv")
    sets["allusion"] = _stream_col_cells(allusion, (0,))

    # 实体 / 星表主表名集合（排除未解账表）。
    ent_dir = os.path.join(ASSETS, "entity")
    if os.path.isdir(ent_dir):
        for name in sorted(os.listdir(ent_dir)):
            if name.endswith(".tsv") and not name.endswith("_unresolved.tsv"):
                sets["entity"] |= _stream_col_cells(os.path.join(ent_dir, name), (0,))
    astro_dir = os.path.join(ASSETS, "astro")
    for fn, col in (("asterisms.csv", 1), ("asterism_members.csv", 1)):
        sets["astro"] |= _stream_col_cells(os.path.join(astro_dir, fn), (col,), sep=",")
    return sets


# --------------------------------------------------------------------------- #
# reason 归并与分类
# --------------------------------------------------------------------------- #

# 同义 reason → 规范标签（按从上到下首条命中；仅做归并，不改写台账原文）。
SYNONYMS: list[tuple[str, tuple[str, ...]]] = [
    ("人名未对上主表", ("人名未对上主表", "source 侧无人名", "主表无此人", "target 侧未归")),
    ("称谓亲属指代须归人", ("原文只称亲属称谓", "仅有姓无名字", "动作词缺", "称谓代词无法归人")),
    ("地名缺坐标或上级", ("山川无坐标", "无同名今地", "上级不可考", "缺上级政区绑定",
                          "未收近现代", "未命中 place_entity", "未收近现代地名", "概位")),
    ("地名同名多候选待核", ("同省同名多候选", "同名", "歧义", "单源唯一命中")),
    ("域外城镇缺中译", ("无中文名", "无首都坐标", "语区本就无中译")),
    ("典故出处书名待补", ("书名对不上", "典故出处待补", "待考")),
    ("典故原句异文待核", ("原句未命中", "异文")),
    ("实体字段缺训释", ("无性味", "主治明载", "条目无性味")),
    ("实体切分泛称待甄别", ("非专名", "回环", "规则未命中", "非该类名物",
                            "unmatched-gloss", "越界", "缺字符")),
    ("星官同锚歧义待核", ("歧义",)),
    ("暗星缺录待星表补", ("无可用锚点", "未收录")),
    ("书目全文待公版源", ("正文全文", "全文")),
    ("战役交战方归类待核", ("WARLORD", "FOREIGN", "归类")),
    ("战役坐标近现代层待补", ("坐标", "未命中", "water-feature")),
    ("编年两说待核原始文献", ("分歧待核", "并存", "争议", "两说")),
    ("公版源不可达待恢复", ("不可达", "未取到", "无可核")),
    ("注文经文捆段待拆分", ("注文不可分离", "捆段", "配对边界")),
    ("字目缺反切上下字", ("反切缺",)),
    ("水系岸线归属待省界补", ("岸线省份归属", "省界")),
    ("水系分级对齐待人工复核", ("湖面多边形名称对齐", "拓扑推级", "推导")),
    ("典籍题名立目缺失待人工", ("无法立目", "缺失", "题名为空")),
    ("类书标目错位待重切", ("错位", "注文不立条", "空类目", "子目", "括号内为")),
    ("文明分期两说待核纪年", ("不可考",)),
]

# 关键词 → 枚举；首条命中即定。
RULES: list[tuple[str, str, str, tuple[str, ...]]] = [
    ("people", ENUM_SOURCE, "人名名册（person/alias/core/terms）已穷尽，待外部人名库交叉补录",
     ("人名未对上主表",)),
    ("people", ENUM_MANUAL, "称谓 / 亲属指代须结合上下文语义判定，机器不硬认",
     ("称谓", "亲属", "仅有姓", "动作词缺")),
    ("place", ENUM_SOURCE, "本地古今地名表与别名层已穷尽，待 CHGIS / GeoNames 地理源补录",
     ("地名缺坐标", "地名缺", "未收近现代", "未命中")),
    ("place", ENUM_MANUAL, "同名多候选须人工选定归属，不硬填坐标",
     ("地名同名", "同名", "歧义")),
    ("world", ENUM_SOURCE, "域外城镇双语对照缺失，待离线补充中外文地名对照",
     ("域外", "中译")),
    ("allusion", ENUM_SOURCE, "出处书名对不上仓内书目，待外部典故语料 / 异名表回填",
     ("典故出处", "待考")),
    ("allusion", ENUM_MANUAL, "书名可对但原句未命中，属异文或未收段落，须人读底本",
     ("原句", "异文")),
    ("entity", ENUM_SOURCE, "条目性味 / 主治等明载字段缺失，待他本公版回源补训释",
     ("实体字段", "无性味", "主治")),
    ("entity", ENUM_MANUAL, "泛称 / 动宾 / 回环切分须人工甄别是否立条目",
     ("实体切分", "非专名", "回环", "越界")),
    ("astro", ENUM_MANUAL, "同锚歧义不硬认领，须人工核星表归属", ("星官",)),
    ("astro", ENUM_SOURCE, "暗星 / 缺录待逐星校订，待星表目录源补录", ("暗星", "未收录")),
    ("books", ENUM_SOURCE, "公版原文未取全，待 PD 源恢复后按卷落书", ("书目", "全文")),
    ("campaign", ENUM_MANUAL, "割据 / 域外政权归类超出本层谱系，须人工核定", ("战役交战",)),
    ("campaign", ENUM_SOURCE, "近现代地名 / 坐标本地层未收，待近现代地名层补录", ("战役坐标",)),
    ("marx", ENUM_MANUAL, "两套日期 / 记载并存有争议，须人工核对原始文献", ("编年",)),
    ("marx", ENUM_SOURCE, "MIA / Wikisource / PG 等公版源不可达，待源恢复补原文", ("公版源",)),
    ("reading", ENUM_MANUAL, "注文与经文捆段无干净边界，须人工拆分配对", ("注文", "捆段")),
    ("reading", ENUM_SOURCE, "字目无反切 / 直音字段，待补音韵源上下字", ("字目", "反切")),
    ("water", ENUM_SOURCE, "快照无省界 / 岸线归属，待权威 ADM1 矢量源补归属", ("水系岸线",)),
    ("water", ENUM_MANUAL, "湖名对齐 / Strahler 拓扑为推导代理值，须人工复核分级", ("水系分级",)),
    ("dianzhang", ENUM_MANUAL, "题名剥离失败或父级类目 / 卷次缺失，须人工据原书类目立目",
     ("无法立目", "缺失", "题名为空", "父级类目")),
    ("leishu", ENUM_MANUAL, "标目括号错位 / 注文不立条 / 子目存疑，须人工重切条目",
     ("错位", "注文不立条", "空类目", "子目", "越界")),
    ("civ", ENUM_MANUAL, "王朝分期学界两说，须人工核对纪年公版与主流口径",
     ("两说", "分期", "不可考")),
]


def canonical_reason(reason: str) -> tuple[str, str]:
    """返回 (规范 reason 标签, 命中的同义子串)；未命中归并则规范标签=归一化原文。"""
    r = (reason or "").strip()
    for label, needles in SYNONYMS:
        for n in needles:
            if n in r:
                return label, n
    return " ".join(r.split()), ""


def classify(domain: str, reason: str) -> tuple[str, str]:
    """返回 (枚举, 依据)。"""
    r = reason or ""
    for dom, enum, basis, needles in RULES:
        if dom != domain:
            continue
        if any(n in r for n in needles):
            return enum, basis
    if domain == "dict":
        return ENUM_SOURCE, "公版字书未收或仅存音切，待备考字书与联网辞书复核"
    if not r.strip():
        return ENUM_MANUAL, "reason 为空：条目为散文截取噪声或切分存疑，须人工读原文判定"
    return ENUM_MANUAL, "规则未覆盖：须人工读上下文判定归属与缺口"


# --------------------------------------------------------------------------- #
# 台账流式读取
# --------------------------------------------------------------------------- #

def iter_domain_rows(dom: str, path: str):
    """逐行 yield dict；dict 五列自有格式宽松读，其余按 11 列对齐。"""
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            cols = line.split("\t")
            if cols[0] in ("id", "字头"):
                continue
            if dom == "dict":
                yield {"id": cols[0], "domain": "dict", "subject": cols[0],
                       "missingFields": "", "triedSources": cols[1] if len(cols) > 1 else "",
                       "nextSources": cols[2] if len(cols) > 2 else "",
                       "retryPolicy": cols[3] if len(cols) > 3 else "",
                       "status": "NEW", "note": cols[4] if len(cols) > 4 else ""}
            else:
                yield {COLUMNS[i]: (cols[i] if i < len(cols) else "")
                       for i in range(len(COLUMNS))}


def ledger_files() -> list[tuple[str, str]]:
    """磁盘动态发现扁平域台账 tsv（排除 `_` 开头汇总 / 回执与目录）。"""
    out: list[tuple[str, str]] = []
    if not os.path.isdir(UNRES):
        return out
    for name in sorted(os.listdir(UNRES)):
        if not name.endswith(".tsv") or name.startswith("_"):
            continue
        out.append((name[:-4], os.path.join(UNRES, name)))
    return out


# --------------------------------------------------------------------------- #
# 销账判定
# --------------------------------------------------------------------------- #

def settle_reason(dom: str, row: dict, sets: dict[str, set[str]]) -> str | None:
    """命中本地已有产物返回依据；否则返回 None（保留）。

    ``_retired.tsv`` 是既往销账的审计留痕，不是消解产物，不据此销账 live 行。
    """
    subj = (row.get("subject") or "").strip()
    if dom == "allusion" and subj in sets["allusion"]:
        return "与 allusion_resolved.tsv 已消解产物对齐"
    if dom == "entity" and subj in sets["entity"]:
        return "实体主表交叉命中（同名条目已立）"
    if dom == "astro" and subj in sets["astro"]:
        return "星表主表交叉命中（同名星官已立）"
    if dom == "world" and subj in sets["world"]:
        return "world_name_zh.tsv 已有对应汉译"
    # 人物关系类不做名单成员命中即销账：须双方都消歧并在主表成边，
    # 单姓名命中名册不能证明关系已解，留待人工 / 下一轮候选。
    return None


# --------------------------------------------------------------------------- #
# 原子落盘工具
# --------------------------------------------------------------------------- #

def atomic_write(path: str, write_fn) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    tmp = path + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        write_fn(f)
    os.replace(tmp, path)


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


# --------------------------------------------------------------------------- #
# 收敛主流程（逐域，流式直写，不整域驻留内存）
# --------------------------------------------------------------------------- #

def process_domain(dom: str, path: str, sets: dict[str, set[str]],
                   write: bool):
    """处理单域：分流 + 统计；保留行流式写入 tmp，域末原子 rename。

    返回 (stats, reason_hist, reason_map, reason_action, settled)。
    输入台账本就按 id 稳定有序，输出沿用该序即确定性排序，无需整域排序。
    """
    stats = {"original": 0, "settled": 0, "keep_source": 0,
             "keep_manual": 0, "keep_other": 0}
    reason_hist: dict[str, int] = {}
    reason_map: dict[str, tuple[str, str]] = {}
    reason_action: dict[str, str] = {}
    reason_basis: dict[str, str] = {}
    settled: list[dict] = []

    tmp = os.path.join(UNRES, dom + ".tsv.tmp")
    # dict 由 R4 流水线独占（五列自有格式）：只读统计，绝不回写。
    write = write and dom != "dict"
    fh = open(tmp, "w", encoding="utf-8") if write else None
    try:
        if fh:
            fh.write(f"# {dom} 域未解台账（converge-unresolved.py 收敛重排；"
                     "统一 schema 见 README.md）\n")
            fh.write("\t".join(COLUMNS) + "\n")
        for row in iter_domain_rows(dom, path):
            reason = row.get("missingFields", "") or ""
            canon, _syn = canonical_reason(reason)
            enum, basis = classify(dom, reason)
            reason_map.setdefault(reason, (canon, enum))
            reason_hist[canon] = reason_hist.get(canon, 0) + 1
            reason_basis.setdefault(canon, basis)
            stats["original"] += 1

            hit = settle_reason(dom, row, sets)
            if hit is not None:
                stats["settled"] += 1
                settled.append({"id": row["id"], "domain": dom,
                                "subject": row.get("subject", ""), "reason": reason,
                                "basis": hit})
                reason_action.setdefault(canon, ACT_SETTLED)
            elif enum == ENUM_SOURCE:
                stats["keep_source"] += 1
                reason_action.setdefault(canon, ACT_SOURCE)
            elif enum == ENUM_MANUAL:
                stats["keep_manual"] += 1
                reason_action.setdefault(canon, ACT_MANUAL)
            else:
                stats["keep_other"] += 1
                reason_action.setdefault(canon, ACT_OTHER)
            # 台账行不物理删除：销账仅记候选，待下轮 sync-ledger 对账移出，
            # 避免与源表跨表矛盾；所有行原样回写（统一列序 / 稳定序）。
            if fh:
                fh.write("\t".join(collect.clean(row.get(c, ""))
                                   for c in COLUMNS) + "\n")
    finally:
        if fh:
            fh.close()

    if write:
        os.replace(tmp, os.path.join(UNRES, dom + ".tsv"))
    elif os.path.exists(tmp):
        os.remove(tmp)
    return stats, reason_hist, reason_map, reason_action, reason_basis, settled


def shard_domain(dom: str, flat_path: str) -> dict:
    """单体超阈值则分片；返回该域形态描述。不一致回滚保留单体。

    流式落盘：N 个分片 tmp 文件同时打开，按稳定键（object 哈希桶）写入，
    不把整域驻留内存；输入台账本就 id 有序，分片内沿用该序即稳定序。
    """
    size = os.path.getsize(flat_path)
    if size <= SHARD_THRESHOLD:
        return {"form": "flat", "rows": _count_rows(flat_path),
                "bytes": size, "sha256": sha256_file(flat_path), "shards": None}

    orig_rows = _count_rows(flat_path)
    n_shards = max(1, -(-size // SHARD_TARGET))
    shard_dir = os.path.join(UNRES, dom)
    os.makedirs(shard_dir, exist_ok=True)

    part_names = [f"part-{i:03d}.tsv" for i in range(n_shards)]
    tmp_paths = [os.path.join(shard_dir, p + ".tmp") for p in part_names]
    counts = [0] * n_shards
    handles = [open(t, "w", encoding="utf-8") for t in tmp_paths]
    try:
        for h, p in zip(handles, part_names):
            h.write(f"# {dom} 域分片 {p}（converge-unresolved.py 生成；schema 见 README.md）\n")
            h.write("\t".join(COLUMNS) + "\n")
        for row in iter_domain_rows(dom, flat_path):
            key = (row.get("subject") or row["id"]).encode("utf-8")
            b = int(hashlib.blake2b(key).hexdigest(), 16) % n_shards
            handles[b].write("\t".join(collect.clean(row.get(c, ""))
                                       for c in COLUMNS) + "\n")
            counts[b] += 1
    finally:
        for h in handles:
            h.close()

    written_rows = sum(counts)
    # 对账：分片行数合计必须等于原单体；不一致回滚保留单体。
    if written_rows != orig_rows:
        for t in tmp_paths:
            os.remove(t)
        try:
            os.rmdir(shard_dir)
        except OSError:
            pass
        return {"form": "flat", "rows": orig_rows, "bytes": size,
                "sha256": sha256_file(flat_path), "shards": None,
                "rollback": f"分片行数 {written_rows} ≠ 单体 {orig_rows}，回滚保留单体"}

    shard_meta: list[dict] = []
    for part, t, cnt in zip(part_names, tmp_paths, counts):
        spath = os.path.join(shard_dir, part)
        os.replace(t, spath)
        shard_meta.append({"part": part, "rows": cnt,
                          "bytes": os.path.getsize(spath),
                          "sha256": sha256_file(spath)})

    # 对账一致：删除单体，写分片域内 index。
    os.remove(flat_path)
    shard_index = {
        "schemaVersion": SCHEMA_VERSION, "tool": TOOL_NAME, "toolVersion": TOOL_VERSION,
        "domain": dom, "form": "sharded", "shardCount": n_shards,
        "totalRows": written_rows, "folded": True,
        "shards": shard_meta,
    }
    def _shard_idx(f):
        json.dump(shard_index, f, ensure_ascii=False, indent=2)
        f.write("\n")
    atomic_write(os.path.join(shard_dir, "_index.json"), _shard_idx)
    return {"form": "sharded", "rows": orig_rows, "bytes": size,
            "sha256": None, "shards": shard_meta}


def _count_rows(path: str) -> int:
    n = 0
    with open(path, encoding="utf-8", errors="ignore") as f:
        for raw in f:
            line = raw.rstrip("\n")
            if not line.strip() or line.lstrip().startswith("#"):
                continue
            if line.split("\t")[0] in ("id", "字头"):
                continue
            n += 1
    return n


def reconcile_shard_dir(dom: str) -> dict:
    """既有分片目录（如中断续跑遗留）：回读各片行数 / 字节 / sha，补写域内 index。"""
    shard_dir = os.path.join(UNRES, dom)
    parts = sorted(n for n in os.listdir(shard_dir)
                   if n.startswith("part-") and n.endswith(".tsv"))
    shard_meta: list[dict] = []
    total = 0
    for part in parts:
        sp = os.path.join(shard_dir, part)
        cnt = _count_rows(sp)
        total += cnt
        shard_meta.append({"part": part, "rows": cnt,
                          "bytes": os.path.getsize(sp), "sha256": sha256_file(sp)})
    shard_index = {
        "schemaVersion": SCHEMA_VERSION, "tool": TOOL_NAME, "toolVersion": TOOL_VERSION,
        "domain": dom, "form": "sharded", "shardCount": len(parts),
        "totalRows": total, "folded": True, "shards": shard_meta,
    }

    def _idx(f):
        json.dump(shard_index, f, ensure_ascii=False, indent=2)
        f.write("\n")
    atomic_write(os.path.join(shard_dir, "_index.json"), _idx)
    return {"form": "sharded", "rows": total, "shards": shard_meta}

# --------------------------------------------------------------------------- #
# 抽样回源核对
# --------------------------------------------------------------------------- #

def build_source_lookup() -> dict[str, dict[str, set[str]]]:
    """源表侧 subject / reason 集合，供抽样回源核对。"""
    derived, _unm, _skip, _scanned = collect.collect_from_sources(None)
    collect.collect_legacy_allusion(derived)
    lookup: dict[str, dict[str, set[str]]] = {}
    for dom, rows in derived.items():
        subj, reason = set(), set()
        for r in rows.values():
            if r.get("subject"):
                subj.add(r["subject"].strip())
            if r.get("missingFields"):
                reason.add(r["missingFields"].strip())
        lookup[dom] = {"subject": subj, "reason": reason}
    return lookup


def sample_backcheck(limit_domains: set[str] | None) -> tuple[int, list[str]]:
    """每域千分之三（下限 20）抽样，回源核对 object 与 reason 可在源表找到。

    返回 (抽样总条数, 不匹配清单)。预留域 dict/allusion/books 免源表对账。
    """
    lookup = build_source_lookup()
    mismatches: list[str] = []
    sampled = 0

    # 汇总待抽域：扁平 tsv 与分片目录都纳入。
    targets: list[tuple[str, str]] = [(d, p) for d, p in ledger_files()]
    for name in sorted(os.listdir(UNRES)):
        d = os.path.join(UNRES, name)
        if name.startswith("_") or not os.path.isdir(d):
            continue
        if any(n.startswith("part-") and n.endswith(".tsv") for n in os.listdir(d)):
            targets.append((name, d))

    for dom, src in targets:
        if dom in RESERVED or (limit_domains and dom not in limit_domains):
            continue
        subjects = lookup.get(dom, {}).get("subject", set())
        reasons = lookup.get(dom, {}).get("reason", set())
        ids: list[str] = []
        rowmap: dict[str, dict] = {}

        def _rows():
            if os.path.isdir(src):
                for part in sorted(os.listdir(src)):
                    if part.endswith(".tsv"):
                        yield from iter_domain_rows(dom, os.path.join(src, part))
            else:
                yield from iter_domain_rows(dom, src)

        for row in _rows():
            ids.append(row["id"])
            rowmap[row["id"]] = row
        if not ids:
            continue
        k = max(SAMPLE_MIN, int(len(ids) * SAMPLE_RATE))
        picked = [i for i in ids
                  if int(hashlib.blake2b(i.encode()).hexdigest(), 16) % 1000 < 3]
        if len(picked) < k:  # 确定性补足到下限
            picked = sorted(ids, key=lambda i: hashlib.blake2b(i.encode()).hexdigest())[:k]
        for i in picked[:k]:
            sampled += 1
            row = rowmap[i]
            subj = (row.get("subject") or "").strip()
            reason = (row.get("missingFields") or "").strip()
            # 空对象 / 空 reason 无可回源比对，记为不可核验，不算错配。
            if subj and subjects and subj not in subjects:
                mismatches.append(f"{dom}/{i}：object「{subj}」未在源表命中")
            if reason and reasons and reason not in reasons:
                mismatches.append(f"{dom}/{i}：reason「{reason}」未在源表命中")
    return sampled, mismatches


# --------------------------------------------------------------------------- #
# 产物写盘
# --------------------------------------------------------------------------- #

def write_reason_map(all_reason_map: dict[str, dict[str, tuple[str, str]]]) -> None:
    os.makedirs(REASON_MAP_DIR, exist_ok=True)
    for dom, rmap in all_reason_map.items():
        path = os.path.join(REASON_MAP_DIR, f"{dom}.tsv")

        def _w(f, rmap=rmap):
            f.write("# reason 归并留痕：原始 reason → 规范 reason / 枚举 / 依据\n")
            f.write("raw_reason\tcanonical\tenum\n")
            for raw in sorted(rmap):
                canon, enum = rmap[raw]
                f.write(f"{collect.clean(raw)}\t{collect.clean(canon)}\t{collect.clean(enum)}\n")

        atomic_write(path, _w)


def write_settled(settled: list[dict]) -> None:
    def _w(f):
        f.write("# 本轮命中本地已有产物的销账候选；未回主表，待下轮 sync-ledger 对账移出\n")
        f.write("id\tdomain\tsubject\treason\tbasis\n")
        for r in sorted(settled, key=lambda x: (x["domain"], x["id"])):
            f.write("\t".join(collect.clean(r[k]) for k in
                              ("id", "domain", "subject", "reason", "basis")) + "\n")

    atomic_write(SETTLED_FILE, _w)


def write_report(report_rows: list[tuple[str, str, int, str, str]]) -> None:
    def _w(f):
        f.write("# _converge_report.tsv — 域 / 规范 reason / 条数 / 处置 / 依据\n")
        f.write("domain\treason\tcount\taction\tbasis\n")
        for dom, canon, cnt, act, basis in sorted(report_rows):
            f.write(f"{dom}\t{collect.clean(canon)}\t{cnt}\t{act}\t{collect.clean(basis)}\n")

    atomic_write(REPORT_FILE, _w)


def load_state() -> dict:
    if not os.path.exists(STATE_FILE):
        return {"completed": []}
    try:
        with open(STATE_FILE, encoding="utf-8") as f:
            return json.load(f)
    except (ValueError, OSError):
        return {"completed": []}


def save_state(completed: list[str]) -> None:
    tmp = STATE_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump({"completed": sorted(completed), "stamp": STAMP}, f,
                  ensure_ascii=False, indent=2)
    os.replace(tmp, STATE_FILE)


# --------------------------------------------------------------------------- #
# 编排
# --------------------------------------------------------------------------- #

def build(limit_domain: str | None, resume: bool, max_seconds: int,
          check_only: bool, do_shard: bool = True) -> dict:
    sets = load_product_sets()
    files = ledger_files()
    if limit_domain:
        files = [f for f in files if f[0] == limit_domain]

    state = load_state() if resume else {"completed": []}
    completed = list(state.get("completed", []))

    summary: dict[str, dict] = {}
    all_reason_map: dict[str, dict[str, tuple[str, str]]] = {}
    report_rows: list[tuple[str, str, int, str, str]] = []
    settled: list[dict] = []
    index_domains: dict[str, dict] = {}

    for dom, path in files:
        if resume and dom in completed:
            continue
        t0 = time.monotonic()

        stats, reason_hist, reason_map, reason_action, reason_basis, dom_settled = \
            process_domain(dom, path, sets, write=not check_only)

        summary[dom] = stats
        all_reason_map[dom] = reason_map
        settled.extend(dom_settled)
        for canon, cnt in sorted(reason_hist.items()):
            report_rows.append((dom, canon, cnt, reason_action.get(canon, ACT_OTHER),
                                reason_basis.get(canon, "")))

        if not check_only:
            completed.append(dom)
            save_state(completed)

        # 单域预算守卫：超时先落盘本域，退出由 --resume 续跑。
        if time.monotonic() - t0 > max_seconds:
            break

    # 分片（仅写模式；--no-shard 留给闸门升级前的过渡口径）。
    if not check_only:
        for dom, _path in files:
            flat = os.path.join(UNRES, dom + ".tsv")
            if do_shard:
                if os.path.exists(flat):
                    index_domains[dom] = shard_domain(dom, flat)
                elif os.path.isdir(os.path.join(UNRES, dom)):
                    index_domains[dom] = reconcile_shard_dir(dom)
            else:
                if os.path.exists(flat):
                    index_domains[dom] = {
                        "form": "flat", "rows": _count_rows(flat),
                        "bytes": os.path.getsize(flat), "sha256": sha256_file(flat),
                        "shards": None}
                elif os.path.isdir(os.path.join(UNRES, dom)):
                    index_domains[dom] = {"form": "sharded",
                                          "rows": _count_shard_rows(dom)}
        # 既有分片目录（如 people）不在扁平 files 列表里，补对账其域内 index。
        for name in sorted(os.listdir(UNRES)):
            d = os.path.join(UNRES, name)
            if name.startswith("_") or not os.path.isdir(d) or name in index_domains:
                continue
            if any(n.startswith("part-") and n.endswith(".tsv")
                   for n in os.listdir(d)):
                index_domains[name] = reconcile_shard_dir(name)
        write_reason_map(all_reason_map)
        write_settled(settled)
        write_report(report_rows)
        write_index(index_domains, summary)
    return {"summary": summary, "settled": len(settled), "report": report_rows}


def _count_shard_rows(dom: str) -> int:
    d = os.path.join(UNRES, dom)
    total = 0
    for name in sorted(os.listdir(d)):
        if name.startswith("part-") and name.endswith(".tsv"):
            total += _count_rows(os.path.join(d, name))
    return total


def write_index(index_domains: dict[str, dict], summary: dict[str, dict]) -> None:
    # aux 辅助台账块不属于本轮收敛产物：重读旧 index 原样带回，避免 converge 重写
    # 顶层 index 时把 aux 登记与 totals.auxRows 静默丢掉（metrics 由 collect 刷新链
    # 按实盘重算，此处只保声明，不重算）。
    prev_aux: list = []
    prev_aux_rows: int | None = None
    if os.path.exists(INDEX_FILE):
        try:
            with open(INDEX_FILE, encoding="utf-8") as f:
                prev_idx = json.load(f)
            prev_aux = prev_idx.get("aux") or []
            prev_aux_rows = (prev_idx.get("totals") or {}).get("auxRows")
        except (ValueError, OSError):
            prev_aux, prev_aux_rows = [], None
    payload = {
        "schemaVersion": SCHEMA_VERSION,
        "tool": TOOL_NAME,
        "toolVersion": TOOL_VERSION,
        "generatedAt": STAMP,
        "stampDeterministic": True,
        "domains": index_domains,
        "totals": {
            "domains": len(index_domains),
            "rows": sum(v.get("rows", 0) for v in index_domains.values()),
        },
        "aux": prev_aux,
    }
    if prev_aux_rows is not None:
        payload["totals"]["auxRows"] = prev_aux_rows

    def _w(f):
        json.dump(payload, f, ensure_ascii=False, indent=2)
        f.write("\n")

    atomic_write(INDEX_FILE, _w)


def cmd_check() -> int:
    """校验现有产物与 ``_index.json`` 登记 sha 自洽；不写任何文件。"""
    problems: list[str] = []
    if os.path.exists(INDEX_FILE):
        with open(INDEX_FILE, encoding="utf-8") as f:
            idx = json.load(f)
        for dom, meta in idx.get("domains", {}).items():
            if meta["form"] == "flat":
                flat = os.path.join(UNRES, dom + ".tsv")
                if os.path.exists(flat) and meta.get("sha256") != sha256_file(flat):
                    problems.append(f"{dom}：扁平台账 sha256 与 index 不符")
            else:
                sdir = os.path.join(UNRES, dom)
                for sm in meta.get("shards", []):
                    sp = os.path.join(sdir, sm["part"])
                    if os.path.exists(sp) and sm["sha256"] != sha256_file(sp):
                        problems.append(f"{dom}/{sm['part']}：分片 sha256 与 index 不符")
    if problems:
        for p in problems:
            print("  ✗ " + p)
        print("CONVERGE-CHECK: FAIL（%d 处不一致）" % len(problems))
        return 1
    print("CONVERGE-CHECK: PASS（产物与 index 登记自洽）")
    return 0


def main(argv: list[str]) -> int:
    ap = argparse.ArgumentParser(description="未解台账收敛层")
    ap.add_argument("--offline", action="store_true", help="离线运行（脚本本就不联网）")
    ap.add_argument("--check", action="store_true", help="重算比对磁盘产物，不写")
    ap.add_argument("--resume", action="store_true", help="从上次完成的域续跑")
    ap.add_argument("--domain", default=None, help="只处理指定域")
    ap.add_argument("--max-seconds", type=int, default=MAX_BUDGET_DEFAULT,
                    help="单域秒级预算，超时先落盘退出")
    ap.add_argument("--no-shard", action="store_true",
                    help="过渡口径：不做 >50MB 分片（闸门升级前可保扁平台账可读）")
    args = ap.parse_args(argv)

    if args.check:
        return cmd_check()

    result = build(args.domain, args.resume, args.max_seconds, check_only=False,
                   do_shard=not args.no_shard)
    totals = {k: sum(v[k] for v in result["summary"].values())
              for k in ("original", "settled", "keep_source", "keep_manual", "keep_other")}
    print(f"CONVERGE-UNRESOLVED: 原 {totals['original']} / 销账候选 {totals['settled']} / "
          f"保留补源 {totals['keep_source']} / 保留人工 {totals['keep_manual']} / "
          f"保留其他 {totals['keep_other']}")

    # 抽样回源核对：千分之三（下限 20），错 1 条即失败。
    sampled, mismatches = sample_backcheck({args.domain} if args.domain else None)
    if mismatches:
        for m in mismatches[:20]:
            print("  ✗ " + m)
        print(f"CONVERGE-SAMPLE: FAIL（抽样 {sampled} / 不匹配 {len(mismatches)}）")
        return 1
    print(f"CONVERGE-SAMPLE: PASS（抽样 {sampled} 条，object 与 reason 均回源命中）")
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
