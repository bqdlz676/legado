#!/usr/bin/env python3
"""数据资产清单与机械核对脚本（D-00 地基，纯标准库，只读数据产物）。

职责（对应 `docs/派单队列.md` 第 1287 行「清单」条）：
- ``--update``：扫描 ``app/src/main/assets/`` 下纳入登记口径的业务数据产物，
  逐件记 ``path / domain / rows / bytes / sha256 / generator / legacy_flat``，
  汇总 ``schemaVersion / generated_at / 按域 confidence 分布``，写进
  ``assets/data_manifest.json``。时间戳只写进清单，不进任何数据行（第 1285 行「幂等」条）。
- ``--check``：把磁盘实况与清单逐文件比对，输出末行门禁行；不一致 exit 1。

纳入口径（只登记业务数据产物；阅读器壳资源不登记）：
- GEO    根目录地名/实体/今地表（place* / world_place*）。
- PERSON person* 基础表与三件硬化派生表（person_confidence/conflicts/dup_groups.tsv）。
- DICT   char_* / ci_* / en_dict.bin / zh_ci.bin / ci_pinyin.bin / st.txt / ts.txt。
- ALLUSION allusion.txt。
- ASTRO  astro/*.csv。
- ANOMALY anomaly/*.tsv（异象史源表，外部补源，与内置 REGISTRY 兜底并存）。
- ERA    era.json。
- BOOK   books/*.txt。
地图战役/势力 js、web/relation/textmate/defaultData/fonts/bg 等壳资源不在本清单口径，
其缺口登记在 `docs/数据-可更新机制-20261202.md` 第三节。

口径说明：
- 行数只计非空行；``#`` 起头的表头/注释行不计入行数，但用于解析 confidence/source 列。
- 二进制（.bin）行数记 ``null``，字节数与 sha256 照算。
- ``generator`` 由内置映射表反查；映射表未覆盖者标 ``legacy:no-generator``，绝不猜测。
- ``snapshot``：生成脚本读取的外部来源快照目录（相对 ``data_scripts/_cache/``，
  ``<源>-<YYYYMMDD>/`` 规范）；纯本地派生/内置常量自算的产物记 None。
- ``legacy_flat``：文件尚未落到契约目标分层目录（dict/ people/ map/ 等）即标 true；
  W311 迁移落位后由刷新链按新路径自动跟随，本字段无需手改。
"""
import datetime
import hashlib
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
MANIFEST_PATH = os.path.join(ASSETS_DIR, "data_manifest.json")

SCHEMA_VERSION = 1

# ---- 纳入登记口径：basename 匹配（W311 分层迁移后路径变化仍可跟随）------------
GEO_FILES = {
    "place.txt", "place_entity.txt", "place_name.txt", "place_geo.json",
    "world_place.txt", "world_place_en.txt",
}
PERSON_FILES = {
    "person.txt", "person_core.txt", "person_alias.txt", "person_dup.txt",
    "person_l1.txt", "person_terms.txt", "princes.txt",
    "person_confidence.tsv", "person_conflicts.tsv", "person_dup_groups.tsv",
}
# 人物域派生表前缀（迁移过渡态新增的映射/未解析表，纳入登记但归属待对应脚本定稿）。
PERSON_PREFIXES = ("person_l1_",)
DICT_FILES = {
    "char_dict.txt", "char_pinyin.txt", "char_shuowen.txt", "char_usage.txt",
    "ci_prefix.txt", "en_dict.bin", "zh_ci.bin", "ci_pinyin.bin",
    "st.txt", "ts.txt",
}
ALLUSION_FILES = {"allusion.txt"}
ERA_FILES = {"era.json"}

BINARY_EXTS = {".bin", ".png", ".jpg", ".jpeg", ".gif", ".webp", ".ttf", ".otf", ".woff"}
# 备份 / 说明文档 / 派生索引不登记为数据产物。
SKIP_EXTS = {".md", ".bak", ".sqlite", ".sqlite3", ".sha256"}

DOMAIN_LABEL = {
    "GEO": "地理", "PERSON": "人物", "DICT": "词典", "ALLUSION": "典故",
    "ASTRO": "天文", "ANOMALY": "异象", "ERA": "纪年", "BOOK": "书籍", "ENTITY": "名物",
    "CALENDAR": "历法", "READING": "阅读资产", "LEXICON": "典故词条",
}

# ---- generator 映射表：basename -> 生成脚本（相对 data_scripts/）--------------
# 按 basename 归属，分层迁移后路径变化不丢归属；未在表内者标 legacy:no-generator，不反查、不猜。
GENERATOR_MAP = {}
for _f in GEO_FILES:
    GENERATOR_MAP[_f] = "build_geo.py"
for _f in ("person.txt", "person_core.txt", "person_alias.txt", "person_dup.txt",
           "person_l1.txt", "person_terms.txt", "princes.txt"):
    GENERATOR_MAP[_f] = "build_people.py"
for _f in ("person_confidence.tsv", "person_conflicts.tsv", "person_dup_groups.tsv"):
    GENERATOR_MAP[_f] = "harden-people.py"
for _f in DICT_FILES:
    GENERATOR_MAP[_f] = "build_dict.py"
# astro：按当前产物的最终覆写脚本归属（fetch_tycho 初代全量写出，
# star_names / asterism_members 由后续派生脚本覆写，故归后者）。
for _f in ("stars.csv", "constellation_lines.csv", "asterisms.csv", "field_allocations.csv"):
    GENERATOR_MAP[_f] = "astro_fetch_tycho.py"
GENERATOR_MAP["star_names.csv"] = "astro_build_names.py"
for _f in ("trees.tsv", "trees_unresolved.tsv"):
    GENERATOR_MAP[_f] = "build-artifacts-trees.py"
# D-08 扩类五表（器用/建筑/天文/饮食/药名）及其未解表，同由扩类构建器落盘。
for _f in ("implement.tsv", "implement_unresolved.tsv",
           "architecture.tsv", "architecture_unresolved.tsv",
           "astro_object.tsv", "astro_object_unresolved.tsv",
           "food.tsv", "food_unresolved.tsv",
           "medicine.tsv", "medicine_unresolved.tsv"):
    GENERATOR_MAP[_f] = "build-entity-expansion.py"
for _f in ("asterism_members.csv", "asterism_members_unresolved.tsv",
           "asterism_members_conflicts.tsv", "asterism_members_name_drift.tsv"):
    GENERATOR_MAP[_f] = "build_asterism_members.py"

# 路径优先映射：同 basename 在分层目录与根目录归属不同脚本时，按相对路径精确指定。
PATH_GENERATOR = {
    "people/person_l1.txt": "build-person-l1.py",
    "people/person_l1_map.tsv": "build-person-l1.py",
    "people/person_l1_unresolved.tsv": "build-person-l1.py",
    "people/person_l1_alignment.tsv": "align-person-l1.py",
    "people/person_l1_legacy_supplement.tsv": "align-person-l1.py",
    "anomaly/sources.tsv": "build-anomaly-sources.py",
    # 2026-12-02 数据域归 A 时从 B 线接管：三表由 B 产、A 落盘登记，脚本随数据一起入库。
    # 为什么必须登记：不登记则清单看不见，等于三张无人校验的表进包。
    "people/person_l1_index.tsv": "build_person_index.py",
    "people/person_id_merge.tsv": "build_person_index.py",
    "people/person_alias_conflicts.tsv": "build_person_index.py",
    "map/water/huanghe/huanghe_vertices.tsv": "build-water-huanghe.py",
    "map/water/paleo_lakes/yunmeng_vertices.tsv": "build-water-paleo.py",
    "dict/char_means.tsv": "build-char-means.py",
    "map/modern/_index.json": "build-place-modern.py",
    "map/modern/modern_unresolved.tsv": "build-place-modern.py",
    "map/water/_index.json": "build-water-layers.py",
    # ---- 2026-12-03 波次新表：按产物落盘路径精确归属（脚本随数据入库，可回源重跑）----
    # 词典：英文字库解码落地 / 字头扩容追加档 / 旧库迁入派生表 / 典故抽取待办。
    "dict/en_dict.tsv": "build-en-dict.py",
    "dict/char_dict_cn.tsv": "build-char-cn-expand-20261202.py",
    "dict/char_dict_gap.tsv": "build-char-cn-expand-20261202.py",
    "dict/allusion_full.tsv": "import-legacy-luowen.py",
    "dict/allusion_delta.tsv": "import-legacy-luowen.py",
    "dict/char_dict_cn_short.tsv": "import-legacy-luowen.py",
    # 典故词条层：交叉派生正向/反向表与索引统计表。
    "lexicon/allusion/allusion_lemma.tsv": "build-allusion-lemma.py",
    "lexicon/allusion/lemma_allusion.tsv": "build-allusion-lemma.py",
    "lexicon/allusion/allusion_stats.tsv": "build-allusion-index.py",
    "lexicon/allusion/by_confidence.tsv": "build-allusion-index.py",
    "lexicon/allusion/by_head2.tsv": "build-allusion-index.py",
    "lexicon/allusion/by_head2_stats.tsv": "build-allusion-index.py",
    "lexicon/allusion/by_source.tsv": "build-allusion-index.py",
    "lexicon/allusion/by_term.tsv": "build-allusion-index.py",
    "lexicon/bingshu/entries.tsv": "build-bingshu-index.py",
    "lexicon/ci/by_first_char.tsv": "probe-zh-ci.py",
    "lexicon/ci/by_pinyin.tsv": "probe-zh-ci.py",
    "lexicon/dianzhang/entries.tsv": "build-dianzhang-index.py",
    "lexicon/dianzhang/_unresolved.tsv": "build-dianzhang-index.py",
    "lexicon/leishu/entries.tsv": "build-leishu-index.py",
    "lexicon/leishu/_unresolved.tsv": "build-leishu-index.py",
    # 古地名层：别名 / 山川 / 村落 / 都会 / 经纬度落位。
    "map/ancient/ancient_alias.tsv": "build-ancient-alias.py",
    "map/ancient/ancient_alias_unresolved.tsv": "build-ancient-alias.py",
    "map/ancient/terrain_places.tsv": "build-ancient-terrain.py",
    "map/ancient/terrain_unresolved.tsv": "build-ancient-terrain.py",
    "map/ancient/village_places.tsv": "build-village-places-20261203.py",
    "map/ancient/village_unresolved.tsv": "build-village-places-20261203.py",
    "map/ancient/world_capitals.tsv": "build-world-capitals.py",
    "map/ancient/ancient_coords.tsv": "build-ancient-coords.py",
    "map/ancient/ancient_coords_unresolved.tsv": "build-ancient-coords.py",
    # 现代地名层：政区同名归并 / 世界地名二层分片。
    "map/modern/cn_adm.tsv": "build-cn-adm-modern.py",
    "map/modern/cn_adm_unresolved.tsv": "build-cn-adm-modern.py",
    "map/modern/cn_same_name.tsv": "build-cn-adm-modern.py",
    "map/modern/cn_same_name_unresolved.tsv": "build-cn-adm-modern.py",
    "map/modern/world_places_merged.tsv": "build-world-layer2.py",
    "map/modern/world_shards/_index.tsv": "build-world-layer2.py",
    "map/modern/world_shards/_pending.tsv": "build-world-layer2.py",
    # 水系派生：岸线 / 湖盆 / 未解。
    "map/water/coastline_cn.tsv": "build-water-polygon.py",
    "map/water/lake_polygon.tsv": "build-water-polygon.py",
    "map/water/water_unresolved.tsv": "build-water-polygon.py",
    # 人物层：事件扩量 / 职官 / 交游关系。
    "people/person_events.json": "build-person-events-expand.py",
    "people/person_events_unresolved.tsv": "build-person-events-expand.py",
    "people/person_office.tsv": "build-person-office.py",
    "people/office_holders.tsv": "build-person-office.py",
    "people/person_office_unresolved.tsv": "build-person-office.py",
    "people/person_relation.tsv": "build-person-relation.py",
    "people/person_relation_dup.tsv": "build-person-relation.py",
    "people/person_relation_unresolved.tsv": "build-person-relation.py",
    # 名物层：度量衡 / 货币 / 方剂 / 制度六域 / 器用七域。
    "entity/measure.tsv": "build-measure-table.py",
    "entity/currency.tsv": "build-currency-table.py",
    "entity/prescription.tsv": "build-prescription.py",
    "entity/prescription_unresolved.tsv": "build-prescription.py",
    "entity/costume.tsv": "build-institution-entities.py",
    "entity/costume_unresolved.tsv": "build-institution-entities.py",
    "entity/military_system.tsv": "build-institution-entities.py",
    "entity/military_system_unresolved.tsv": "build-institution-entities.py",
    "entity/rites.tsv": "build-institution-entities.py",
    "entity/rites_unresolved.tsv": "build-institution-entities.py",
    "entity/selection.tsv": "build-institution-entities.py",
    "entity/selection_unresolved.tsv": "build-institution-entities.py",
    "entity/statute.tsv": "build-institution-entities.py",
    "entity/statute_unresolved.tsv": "build-institution-entities.py",
    "entity/office.tsv": "build-institution-entities.py",
    "entity/office_unresolved.tsv": "build-institution-entities.py",
    "entity/sword.tsv": "build-artifact-seven.py",
    "entity/sword_unresolved.tsv": "build-artifact-seven.py",
    "entity/horse.tsv": "build-artifact-seven.py",
    "entity/horse_unresolved.tsv": "build-artifact-seven.py",
    "entity/temple.tsv": "build-artifact-seven.py",
    "entity/temple_unresolved.tsv": "build-artifact-seven.py",
    "entity/taoist_temple.tsv": "build-artifact-seven.py",
    "entity/taoist_temple_unresolved.tsv": "build-artifact-seven.py",
    "entity/tower.tsv": "build-artifact-seven.py",
    "entity/tower_unresolved.tsv": "build-artifact-seven.py",
    "entity/zither.tsv": "build-artifact-seven.py",
    "entity/zither_unresolved.tsv": "build-artifact-seven.py",
    "entity/cauldron.tsv": "build-artifact-seven.py",
    "entity/cauldron_unresolved.tsv": "build-artifact-seven.py",
    "entity/landscape.tsv": "build-landscape-gorge-20261203.py",
    "entity/landscape_unresolved.tsv": "build-landscape-gorge-20261203.py",
    "entity/shijing_notes.tsv": "import-legacy-luowen.py",
    "people/person_alias_src.tsv": "build-person-alias-expand.py",
    "people/person_alias_unresolved.tsv": "build-person-alias-expand.py",
}

# 目录前缀 → 生成脚本（分片文件名随代码变化，按目录归属反查）。
DIR_GENERATOR = {
    # 世界地名分片与全量行政层级由 fetch-world-geonames.py 抓、verify 脚本校验；
    # 为什么归抓取脚本：分片是原始 dump 的切片产物，没有二次生成逻辑。
    "map/modern/world_shards/": "fetch-world-geonames.py",
    "map/water/huanghe/": "build-water-huanghe.py",
    "map/water/paleo_lakes/": "build-water-paleo.py",
    "map/modern/": "build-place-modern.py",
    "map/water/": "build-water-layers.py",
    "map/ancient/": "build-ancient-places.py",
    "books/": "build-books.py",
    # 2026-12-03 波次新域：目录前缀归属（分片/派生表随目录反查）。
    "calendar/": "build-calendar-tables.py",
    "reading/": "build-reading-assets.py",
    "map/world/": "build-world-places.py",
    "lexicon/allusion/": "build-allusion-lemma.py",
}

# 旧项目快照迁入的语料：源头是 `Luowen/app/src/main/assets/books/` 与
# `backup/落文-旧项目-归档-20261124.zip`，唯一能重跑的生成脚本是导入器本身，
# 故不走 books/ 目录默认的 build-books.py。为什么单列：build-books.py 只认
# 公版来源登记表，重跑会把这些书当无源条目剔除；适用条件：仅这六部由导入器落盘，
# 新增旧项目语料必须在同一处登记。

# 无生成脚本的历史遗留产物：不反查、不猜，统一标此字面量，清单报告单列。
UNMAPPED = "legacy:no-generator"

# 生成脚本 → 来源快照目录（相对 data_scripts/_cache/，<源>-<YYYYMMDD>/ 规范）。
# 纯本地派生/内置常量自算的产物不读外部快照，记 None；键缺省即 None，不编目录名。
SNAPSHOT_BY_GENERATOR = {
    "build-ancient-coords.py": ["coords-geonames-cn-20261202", "coords-nga-gns-20261202"],
    "build-world-places.py": ["geonames-20261202"],
    "build-char-cn-expand-20261202.py": ["dict-20261202"],
}

for _legacy_book in ("全唐诗.txt", "全宋词.txt", "国语.txt", "战国策.txt",
                     "淮南子.txt", "列子.txt"):
    PATH_GENERATOR["books/" + _legacy_book] = "import-legacy-luowen.py"


def classify(rel_path: str) -> str:
    """把一件纳入口径的资产归入数据域；不在口径内返回空串。"""
    base = os.path.basename(rel_path)
    parts = rel_path.split(os.sep)
    head = parts[0]
    if head == "astro":
        return "ASTRO"
    if head == "entity":
        return "ENTITY"
    if head == "books":
        return "BOOK"
    if head == "calendar":
        return "CALENDAR"
    if head == "reading":
        return "READING"
    if head == "lexicon":
        return "LEXICON"
    if head == "anomaly":
        return "ANOMALY"
    if base in GEO_FILES:
        return "GEO"
    # 分层现代/历史地名层（D-04 两段式：modern 代码主键 / historical 契约 id 主键）；
    # map/water 为 R1 现代河流/湖中线底图层（自定 schema，见其 _index.json）。
    if len(parts) >= 2 and "/".join(parts[:2]) in ("map/modern", "map/historical", "map/water", "map/ancient", "map/world"):
        return "GEO"
    if base in PERSON_FILES or base.startswith(PERSON_PREFIXES):
        return "PERSON"
    if head == "people":
        return "PERSON"
    if base in DICT_FILES:
        return "DICT"
    if head == "dict":
        return "DICT"
    if base in ALLUSION_FILES:
        return "ALLUSION"
    if base in ERA_FILES:
        return "ERA"
    return ""


def _sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


def _split_line(line: str):
    """按表头常见分隔符切列：优先制表符，其次逗号，再退到空白。"""
    if "\t" in line:
        return line.split("\t")
    if "," in line:
        return line.split(",")
    return line.split()


def _parse_confidence(lines):
    """从文本行里解析 confidence 分布。

    返回 ``(confidence_dict, has_source, confidence_col, source_col)``；
    表头找不到 confidence 列时 confidence_dict 为 None。
    """
    header_idx = None
    header_cols = []
    for i, line in enumerate(lines):
        stripped = line.strip()
        if not stripped.startswith("#"):
            continue
        cols = [c.strip().lstrip("#").strip() for c in _split_line(stripped)]
        joined = " ".join(cols)
        if "confidence" in joined or "置信" in joined:
            header_idx, header_cols = i, cols
            break
    if header_idx is None:
        return None, False, None, None

    conf_col = next((j for j, c in enumerate(header_cols)
                     if c in ("confidence", "置信", "置信度")), None)
    src_col = next((j for j, c in enumerate(header_cols)
                    if c in ("source", "source_ref", "来源")), None)
    if conf_col is None:
        return None, src_col is not None, None, src_col

    dist = {}
    for line in lines[header_idx + 1:]:
        stripped = line.strip()
        if not stripped or stripped.startswith("#"):
            continue
        cols = _split_line(stripped)
        if conf_col >= len(cols):
            continue
        value = cols[conf_col].strip() or "(空)"
        dist[value] = dist.get(value, 0) + 1
    return dist, src_col is not None, conf_col, src_col


def _generator_for(rel_path: str) -> str:
    """按 路径精确 → 文件名 → 目录前缀 三级反查生成脚本；都不中返回遗留标记。"""
    return (PATH_GENERATOR.get(rel_path)
            or GENERATOR_MAP.get(os.path.basename(rel_path))
            or next((g for d, g in DIR_GENERATOR.items()
                     if rel_path.startswith(d)), UNMAPPED))


def measure(path: str, rel_path: str) -> dict:
    """读单件资产出指标；只读不写。"""
    ext = os.path.splitext(rel_path)[1].lower()
    binary = ext in BINARY_EXTS
    generator = _generator_for(rel_path)
    entry = {
        "path": rel_path,
        "domain": classify(rel_path),
        "rows": None,
        "bytes": os.path.getsize(path),
        "sha256": _sha256_file(path),
        "generator": generator,
        # 来源快照目录（相对 data_scripts/_cache/）；纯本地派生/自算产物记 None，不编目录名。
        "snapshot": SNAPSHOT_BY_GENERATOR.get(generator),
        "legacy_flat": not rel_path.startswith(("dict/", "people/", "map/")),
        "has_source": False,
        "confidence": None,
    }
    if binary:
        return entry

    try:
        with open(path, encoding="utf-8", errors="ignore") as f:
            text = f.read()
    except OSError:
        entry["confidence"] = None
        return entry

    lines = text.splitlines()
    entry["rows"] = len([ln for ln in lines if ln.strip()])
    dist, has_source, _, _ = _parse_confidence(lines)
    entry["has_source"] = has_source
    entry["confidence"] = dist
    return entry


def iter_assets():
    """遍历纳入口径的文件，产出 (full_path, rel_path)。"""
    if not os.path.isdir(ASSETS_DIR):
        return
    for base_dir, _dirs, names in os.walk(ASSETS_DIR):
        names.sort()
        for name in names:
            if name.startswith(".") or name.startswith("_") or name == "data_manifest.json":
                continue
            # 备份 / 说明文档 / 派生索引不登记为数据产物。
            if os.path.splitext(name)[1].lower() in SKIP_EXTS:
                continue
            full = os.path.join(base_dir, name)
            rel = os.path.relpath(full, ASSETS_DIR)
            if classify(rel):
                yield full, rel


def scan_entries():
    entries = []
    for full, rel in iter_assets():
        entries.append(measure(full, rel))
    entries.sort(key=lambda e: e["path"])
    return entries


def summarize(entries):
    """按域汇总文件数 / 行数 / 字节数 / confidence 分布。"""
    domains = {}
    for e in entries:
        bucket = domains.setdefault(e["domain"], {
            "label": DOMAIN_LABEL[e["domain"]], "files": 0, "rows": 0, "bytes": 0,
            "confidence": {},
        })
        bucket["files"] += 1
        bucket["rows"] += e["rows"] or 0
        bucket["bytes"] += e["bytes"]
        if e["confidence"]:
            for k, v in e["confidence"].items():
                bucket["confidence"][k] = bucket["confidence"].get(k, 0) + v
    return dict(sorted(domains.items()))


def cmd_update():
    entries = scan_entries()
    domains = summarize(entries)
    # 保留既有 lastFailure：中途失败痕迹不得被 --update 抹掉；清空只由刷新成功后的
    # clear_failure 负责（见 refresh-data.sh）。首跑无旧清单时记 None。
    prev_failure = None
    if os.path.exists(MANIFEST_PATH):
        try:
            with open(MANIFEST_PATH, encoding="utf-8") as f:
                prev_failure = json.load(f).get("lastFailure")
        except (ValueError, OSError):
            prev_failure = None
    manifest = {
        "schemaVersion": SCHEMA_VERSION,
        "generated_at": datetime.datetime.now().astimezone().isoformat(timespec="seconds"),
        "assetsDir": os.path.relpath(ASSETS_DIR, REPO_ROOT),
        "entryCount": len(entries),
        "domains": domains,
        "entries": entries,
        "lastFailure": prev_failure,
    }
    with open(MANIFEST_PATH, "w", encoding="utf-8") as f:
        json.dump(manifest, f, ensure_ascii=False, indent=2)
        f.write("\n")
    total_rows = sum(e["rows"] or 0 for e in entries)
    print("DATA-MANIFEST: UPDATE（文件 %d / 行 %d / 字节 %d）" % (
        len(entries), total_rows, sum(e["bytes"] for e in entries)))
    return 0


def _load_manifest():
    if not os.path.exists(MANIFEST_PATH):
        print("DATA-MANIFEST: MISSING（清单不存在，先跑 --update）")
        return None
    with open(MANIFEST_PATH, encoding="utf-8") as f:
        return json.load(f)


def cmd_check():
    manifest = _load_manifest()
    if manifest is None:
        return 1

    disk = {e["path"]: e for e in scan_entries()}
    registered = {e["path"]: e for e in manifest.get("entries", [])}

    # 取值自证（W322）：--check 是双侧对账，打印清单侧文件/表与磁盘侧遍历范围及命中
    # 件数；不打印取值对象，清单与磁盘读串了在屏幕上看不见。
    print("SRC  双侧取值：清单 %s 的 entries 表（path 列，%d 条）；磁盘实况 "
          "app/src/main/assets/ 递归遍历（%d 件）"
          % (os.path.relpath(MANIFEST_PATH, REPO_ROOT), len(registered), len(disk)))

    problems = []

    # 清单有、磁盘无：缺失文件。
    for rel, old in registered.items():
        if rel not in disk:
            problems.append("%s：清单登记但磁盘缺失" % rel)

    # 磁盘有、清单无：新增未登记。
    for rel, cur in disk.items():
        if rel not in registered:
            problems.append("%s：新增未登记（generator=%s）" % (rel, cur["generator"]))
            continue

        old = registered[rel]
        # 行数比对。
        if (cur["rows"] or 0) != (old.get("rows") or 0):
            problems.append("%s：行数变（清单 %s / 磁盘 %s）" % (
                rel, old.get("rows"), cur["rows"]))
        # 字节数比对。
        if cur["bytes"] != old.get("bytes"):
            problems.append("%s：字节数变（清单 %s / 磁盘 %s）" % (
                rel, old.get("bytes"), cur["bytes"]))
        # sha256 比对。
        if cur["sha256"] != old.get("sha256"):
            problems.append("%s：sha256 变（清单 %s… / 磁盘 %s…）" % (
                rel, (old.get("sha256") or "")[:12], cur["sha256"][:12]))
        # 生成脚本：映射表能反查到脚本，但清单漏记 generator。
        mapped = _generator_for(rel)
        if mapped and old.get("generator") != mapped:
            problems.append("%s：缺生成脚本（清单 %s / 应为 %s）" % (
                rel, old.get("generator"), mapped))
        # 未映射产物在清单里也必须标 legacy:no-generator，不留空。
        if not old.get("generator"):
            problems.append("%s：generator 字段为空" % rel)

    total_files = len(disk)
    total_rows = sum(e["rows"] or 0 for e in disk.values())
    bad = len(problems)

    for p in problems:
        print("  ✗ " + p)

    if bad:
        print("DATA-MANIFEST: MISMATCH（文件 %d / 行 %d / 不一致 %d）" % (
            total_files, total_rows, bad))
        return 1

    print("DATA-MANIFEST: OK（文件 %d / 行 %d / 不一致 0）" % (total_files, total_rows))
    return 0


def main(argv):
    if "--update" in argv:
        return cmd_update()
    if "--check" in argv:
        return cmd_check()
    print(__doc__.strip())
    print("\n用法：python3 data_scripts/data-manifest.py --update | --check")
    return 2


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
