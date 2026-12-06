#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""古地名方位里程表抽取器（map/ancient/ 数据底座生成脚本）。

从三部地理总志（太平寰宇记 / 元和郡县图志 / 元丰九域志）抽取
「州县—方位—里程」记录，作为古地图层的数据底座。

收录句式（两类，规则见 docs/数据-古地名方位表-20261202.md）：
  A1 四至八到：方位 + 邻接单位 + 里程，如「东至利州四百里」。
  A2 县条目方位：县名 + 方位 +（至州）+ 里程，如「武连县西八十三里」
     或元丰括注「（州西六十二里）」。
  B  距/去里程：（方位）+ 去/距 + 目标 + 里程，如「东去理所七百余里」。

未收录（进 ancient_unresolved.tsv，记原因，不进主表）：
  - 古迹/山川定位句「在县北 X 里」；
  - 州境跨度「东西 X 里 / 南北 Y 里」；
  - 里程折算失败、地名/上级不明等候选。

回源锚：line 为原文物理行号（1 起，含空行）；每条主表记录的原文切片必须
能在该行原文中逐字找到，回源失败数必须为 0，否则脚本非零退出。

幂等：输入固定时输出排序确定、无时间戳，连跑两次字节不变。
纯标准库；只读原著，只写 map/ancient/ 与本脚本产物。
"""
from __future__ import annotations

import hashlib
import json
import os
import re
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets")
ANCIENT_DIR = os.path.join(ASSETS_DIR, "map", "ancient")
PLACES_TSV = os.path.join(ANCIENT_DIR, "ancient_places.tsv")
UNRESOLVED_TSV = os.path.join(ANCIENT_DIR, "ancient_unresolved.tsv")
INDEX_JSON = os.path.join(ANCIENT_DIR, "_index.json")

# 底本登记：code → 原著文件名（books/ 下，行号即回源锚）。
BOOKS = [
    ("taiping-huanyuji", "太平寰宇记.txt"),
    ("yuanhe-junxian-tuzhi", "元和郡县图志.txt"),
    ("yuanfeng-jiuyuzhi", "元丰九域志.txt"),
]

# ---------------------------------------------------------------------------
# 中文数字 → 里数（整数）。余/多/半 只保留在里程原文列，折算取整数部分。
# 覆盖：一十 / 一百五 / 二百十五 / 百五 / 三千二百一十 等常见省写。
# ---------------------------------------------------------------------------
_CN_DIGIT = {"零": 0, "〇": 0, "○": 0, "一": 1, "二": 2, "两": 2,
             "三": 3, "四": 4, "五": 5, "六": 6, "七": 7, "八": 8, "九": 9}
_CN_UNIT = {"十": 10, "百": 100, "千": 1000}


def cn_mileage(token: str) -> int | None:
    """把「二百三十」「一百五」「十」「百」折成整数里；不可解析返回 None。"""
    raw = token
    token = token.replace("〇", "零").replace("○", "零").rstrip("余多半")
    if not token:
        return None
    if token.isdigit():
        return int(token)
    total = 0
    cur = 0
    for ch in token:
        if ch in _CN_DIGIT:
            cur = _CN_DIGIT[ch]
        elif ch in _CN_UNIT:
            if cur == 0:
                cur = 1
            total += cur * _CN_UNIT[ch]
            cur = 0
        else:
            return None
    total += cur
    return total if total > 0 else None


# 里程中文数字片段（保留 余/多/半 修饰）。
_NUM = r"[〇零一二三四五六七八九十百千两\d]+(?:余|多|半)?"
_DIR = r"东南|西南|东北|西北|东|西|南|北"

# A1：方位至邻接单位里程。target 至多 10 字，遇标点/括注即止。
RE_A1 = re.compile(
    r"(?P<dir>%s)至(?P<target>[^　，。；;（）()]{0,10}?)(?P<num>%s)\s*里"
    % (_DIR, _NUM))
# A2a：县名行首 + 方位 +（至州/至府）+ 里程（太平、和县条目）。
RE_A2_COUNTY = re.compile(
    r"^(?P<place>[\u4e00-\u9fff-﫿]{2,6}?县)[，,]?[^，。；]{0,8}?"
    r"(?P<dir>%s)(?P<zh>至州|至府|至府)?(?P<num>%s)\s*里" % (_DIR, _NUM))
# A2b：元丰括注「（州西六十二里……）」，主体取当前县名。
RE_A2_PAREN = re.compile(
    r"州(?P<dir>%s)(?P<num>%s)\s*里" % (_DIR, _NUM))
# B：（方位）去/距 目标 里程。
RE_B = re.compile(
    r"(?P<dir>%s)?(?P<verb>去|距)(?P<target>[^　，。；,;（）()]{0,8}?)"
    r"(?P<num>%s)\s*里" % (_DIR, _NUM))
# 未收录：古迹/山川定位句「在县北 X 里」。
RE_EXCLUDED_SITE = re.compile(r"在县(?:东|西|南|北|东南|西南|东北|西北)%s\s*里" % _NUM)
# 未收录：州境东西/南北跨度。
RE_EXCLUDED_EXTENT = re.compile(r"东西%s\s*里|南北%s\s*里" % (_NUM, _NUM))

# 政区类型后缀。
_TYPE_SUFFIX = ("府", "州", "军", "监", "郡", "县", "镇")

# 标题栈伪县名：章节套语/废故表述，不是真实县条目。
_COUNTY_STOP = {"元领县", "领县", "废县", "故县", "县", "属县", "倚郭县"}
# 县名后允许接续的首字（排除「在/故」领起的古迹定位句）。
_COUNTY_NEXT = set("旧今本汉魏晋隋唐宋后周秦乡，,　东西南北")
# 州级名 token 抽取：优先州/府，其次军/监/郡。
_REGION_TOKEN = re.compile(r"[\u4e00-\u9fff-﫿]{2,4}?(州|府|军|监|郡)")
_PUA = re.compile(r"[\ue000-\uf8ff]")


def place_type(name: str) -> str:
    for suf in _TYPE_SUFFIX:
        if name.endswith(suf):
            return suf
    return "未知"


_REGION_BAD_CHARS = set("年为改复废置唐后隋魏晋周秦汉")
_REGION_BAD_NAMES = {"都督府", "中都督府", "下都督府", "军事"}


def _region_from_tokens(s: str) -> str:
    """从一行里抽州级名：优先州/府 token，退回军/监/郡；跨标点由字符类阻断。
    排除史述虚字 token（「元年为上州」「唐兰州」这类带朝代/事由前缀的片段）。"""
    tokens = []
    for m in _REGION_TOKEN.finditer(s):
        name, suf = m.group(0), m.group(1)
        if name in _REGION_BAD_NAMES:
            continue
        # 州/府 token 若以朝代/事由虚字开头（唐兰州、元年为上州），判史述片段。
        if suf in ("州", "府") and (name[0] in _REGION_BAD_CHARS
                                     or any(x in name for x in "年为改复废")):
            continue
        tokens.append((name, suf))
    for pref in ("州", "府"):
        for name, suf in tokens:
            if suf == pref:
                return name
    return tokens[0][0] if tokens else ""


def clean_target(tok: str) -> str:
    """清理邻接单位 token：去Leading 虚字、截尾虚字；空则留空。"""
    tok = tok.strip("　 \t取至以")
    return tok[:10]


class BookParser:
    """单行扫描 + 标题栈推断上级政区；标题只做 best-effort，推断不到留空。"""

    def __init__(self, code: str, fname: str):
        self.code = code
        self.fname = fname
        self.region = ""   # 当前州/府/军/郡/监标题
        self.county = ""   # 当前县名
        self.county_slot = False  # 当前主体是否落在县级槽位（元丰县名无后缀）

    # -- 标题栈 -----------------------------------------------------------
    def _set_county(self, name: str) -> None:
        if name in _COUNTY_STOP:
            return
        if re.fullmatch(r"[一二三四五六七八九十百千两0-9]+", name[:-1]):
            return
        self.county = name
        self.county_slot = True

    def detect_headings(self, line: str) -> None:
        s = line.strip("　 \t")
        if not s:
            return
        if self.code == "yuanhe-junxian-tuzhi":
            m = re.match(r"^【(.+?)】", s)
            if m:
                self.region = m.group(1)
                self.county = ""
                self.county_slot = False
                return
            m = re.match(r"^([\u4e00-\u9fff]{2,8}县)[，,]", s)
            if m:
                self._set_county(m.group(1))
                return
            m = re.match(r"^([\u4e00-\u9fff]{2,4}州)[^\u4e00-\u9fff]", s)
            if m:
                self.region = m.group(1)
                self.county = ""
                self.county_slot = False
            return
        if self.code == "yuanfeng-jiuyuzhi":
            # 州级标题：行首为等级/四京前缀，或带节度；史述段落（以年/事
            # 领起）里顺带出现的州名不进标题栈。
            rank = r"^(东京|西京|南京|北京|上|中|下|紧|望|赤|畿|次赤|次畿)"
            if ("节度" in s or re.search(r"郡[，。]", s)) and re.match(rank, s):
                name = _region_from_tokens(s)
                if name:
                    self.region = name
                    self.county = ""
                    self.county_slot = False
                return
            # 县级：「上，普宁。（……）」取末个逗号后、句号前的名字。
            m = re.search(r"，([\u4e00-\u9fff]{2,8})。（", s)
            if m:
                self._set_county(m.group(1))
            return
        # 太平寰宇记：县条目行首为县名；州/府/军/郡/监标题行。
        m = re.match(r"^([\u4e00-\u9fff-﫿]{2,6}?县)", s)
        if m:
            self._set_county(m.group(1))
            return
        # 叙事行以「X年/旧/本/汉/魏/晋/隋/唐/后」领起，不判州标题。
        if re.match(r"^[一二三四五六七八九十百千两0-9]+年", s):
            return
        # 州标题必须在行首锚定，且带今理/禹贡/古/郡等标题标记；
        # 四至八到行内的邻接州名（东至宋州）不许反向填进标题栈。
        m = (re.match(r"^([\u4e00-\u9fff-﫿]{2,3}?(州|府))", s)
             or re.match(r"^([\u4e00-\u9fff-﫿]{2,4}?(军|监|郡))", s))
        if m and not re.match(r"^[一二三四五六七八九十百]", m.group(1)) and \
                re.search(r"今理|禹贡|古|郡", s[:20]):
            self.region = m.group(1)
            self.county = ""
            self.county_slot = False

    # -- 逐条匹配 ---------------------------------------------------------
    def parse_line(self, lineno: int, line: str):
        """返回 (records, unresolved)；record 为字典，unresolved 为字典列表。"""
        records, unresolved = [], []
        self.detect_headings(line)

        def base(place: str, parent: str, direction: str, scheme: str,
                 num: str, target: str, snippet: str, county_slot: bool = False):
            miles = cn_mileage(num)
            if miles is None:
                unresolved.append({
                    "book": self.code, "line": lineno, "place": place,
                    "reason": "里程折算失败", "原文": snippet.strip()[:40]})
                return
            if not place:
                unresolved.append({
                    "book": self.code, "line": lineno, "place": "",
                    "reason": "地名不明", "原文": snippet.strip()[:40]})
                return
            target = clean_target(target)
            # 上级栈若抓到史述残片（隋改属泽州），不落上级，避免脏聚合。
            if any(x in parent for x in "改属废"):
                parent = ""
            is_county = county_slot and place == self.county
            ptype = "县" if is_county else place_type(place)
            # 置信度：上级已知且邻接单位为正式政区=high；主体已知=medium；
            # 主体或上级缺失、目标泛指（理所/界/故城/县/岸）=low。
            # 上级名含私用区缺字时降一档，残缺字不撑 high。
            generic = {"理所", "县", "界", "故城", "岸", "州", "府", ""}
            pua = bool(_PUA.search(parent or "")) or bool(_PUA.search(place))
            if parent and target not in generic and ptype != "未知" and not pua:
                conf = "high"
            elif place:
                conf = "medium" if parent and not pua else "low"
            else:
                conf = "low"
            if scheme == "B" and target in generic:
                conf = "low"
            records.append({
                "book": self.code, "line": lineno, "place": place,
                "上级": parent, "类型": ptype, "方位": direction,
                "句式": scheme, "里程原文": num + "里", "里程里": miles,
                "邻接": target, "原文": snippet.strip()[:60],
                "source": self.fname, "confidence": conf,
            })

        # A1 四至八到
        for m in RE_A1.finditer(line):
            place = self.county or self.region
            parent = self.region if self.county else ""
            base(place, parent, m.group("dir"), "A1",
                 m.group("num"), m.group("target"), m.group(0),
                 county_slot=self.county_slot)
        # A2a 县条目方位（行首）；县名后接「在/故」属古迹定位句，跳过。
        stripped = line.strip("　 \t")
        m = RE_A2_COUNTY.match(stripped)
        next_ch = stripped[len(m.group("place")):len(m.group("place")) + 1] if m else ""
        if m and next_ch not in ("在", "故"):
            base(m.group("place"), self.region, m.group("dir"), "A2",
                 m.group("num"), m.group("zh") or "", m.group(0),
                 county_slot=True)
        else:
            # A2b 元丰括注，主体取当前县
            for m in RE_A2_PAREN.finditer(line):
                base(self.county, self.region, m.group("dir"), "A2",
                     m.group("num"), "州", m.group(0),
                     county_slot=self.county_slot)
        # B 距/去
        for m in RE_B.finditer(line):
            place = self.county or self.region
            parent = self.region if self.county else ""
            base(place, parent, m.group("dir") or "—", "B",
                 m.group("num"), m.group("target"), m.group(0),
                 county_slot=self.county_slot)

        # 未收录候选登记（仅可辨识句式，避免裸「里」泛滥）
        if RE_EXCLUDED_SITE.search(line):
            unresolved.append({"book": self.code, "line": lineno,
                               "place": self.county or self.region,
                               "reason": "句式未收录：古迹山川定位句（在县北X里）",
                               "原文": line.strip()[:40]})
        elif RE_EXCLUDED_EXTENT.search(line):
            unresolved.append({"book": self.code, "line": lineno,
                               "place": self.region,
                               "reason": "句式未收录：州境东西/南北跨度",
                               "原文": line.strip()[:40]})
        return records, unresolved


def sha256_file(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 16), b""):
            h.update(chunk)
    return h.hexdigest()


SIBLING_FILES: dict[str, str] = {
    "ancient_alias.tsv": "古地名别名映射（古籍别名→标准地名，build-ancient-alias）",
    "ancient_alias_unresolved.tsv": "别名未收敛候选（build-ancient-alias）",
    "terrain_places.tsv": "山川地形条目（build-ancient-terrain）",
    "terrain_unresolved.tsv": "地形未收录候选（build-ancient-terrain）",
    "village_places.tsv": "地方志 / 地理杂记村镇条目（build-village-places-20261203）",
    "village_unresolved.tsv": "村镇未收录候选（build-village-places-20261203）",
    "world_capitals.tsv": "世界古都城邑（geonames / GNS 快照 + 古籍锚点，build-world-capitals）",
    "ancient_coords.tsv": "古地名坐标（nga-gns / geonames 快照，build-ancient-coords）",
    "ancient_coords_unresolved.tsv": "坐标未匹配候选（build-ancient-coords）",
}

# 本脚本自产两件的来源标注。
SELF_FILES: dict[str, str] = {
    "ancient_places.tsv": "太平寰宇记 / 元和郡县图志 / 元丰九域志",
    "ancient_unresolved.tsv": "抽取未收录候选（原因见 reason 列）",
}


def _data_rows(path: str) -> int:
    """统计数据行：首行以 ``#`` 起记为表头并扣除；空行不计。"""
    with open(path, encoding="utf-8") as f:
        lines = f.read().splitlines()
    if lines and lines[0].startswith("#"):
        lines = lines[1:]
    return sum(1 for ln in lines if ln.strip())


def refresh_index() -> int:
    """仅重算 map/ancient/ 下全部已登记 TSV 的索引元数据，不重建主表。

    读取现有 _index.json，保留 layer/schema/books/totals 等主表归属元数据，
    只按磁盘现算 files 段的 rows/bytes/sha256/source，覆盖十一件 TSV。
    """
    if not os.path.exists(INDEX_JSON):
        raise SystemExit("缺少现有 _index.json，拒绝裸建索引")
    with open(INDEX_JSON, encoding="utf-8") as f:
        index = json.load(f)

    labels = dict(SELF_FILES)
    labels.update(SIBLING_FILES)

    files: dict[str, dict] = {}
    for fname, source in labels.items():
        p = os.path.join(ANCIENT_DIR, fname)
        if not os.path.exists(p):
            raise SystemExit(f"索引登记件缺失：{fname}")
        files[fname] = {
            "file": fname,
            "rows": _data_rows(p),
            "bytes": os.path.getsize(p),
            "sha256": sha256_file(p),
            "source": source,
        }

    index["files"] = files
    with open(INDEX_JSON, "w", encoding="utf-8", newline="\n") as f:
        json.dump(index, f, ensure_ascii=False, indent=2)
        f.write("\n")

    print("ANCIENT-INDEX: 聚合 %d 件 TSV（仅刷新索引，未重建主表）" % len(files))
    for fname, entry_meta in files.items():
        print("  %s: %d 行 / %d B" % (fname, entry_meta["rows"], entry_meta["bytes"]))
    return 0



def cmd_check() -> int:
    """只读校验磁盘主表/未解账：回源子串逐字命中；不重写任何产物。"""
    source_text: dict[str, list[str]] = {}
    for code, fname in BOOKS:
        with open(os.path.join(ASSETS_DIR, "books", fname), encoding="utf-8") as f:
            source_text[code] = f.read().splitlines()
    problems = 0
    n = 0
    with open(PLACES_TSV, encoding="utf-8") as f:
        next(f)
        for line in f:
            if not line.strip():
                continue
            cols = line.rstrip("\n").split("\t")
            if len(cols) < 13:
                problems += 1
                continue
            n += 1
            book, line_no, excerpt = cols[2], cols[3], cols[12]
            if line_no.isdigit() and int(line_no) - 1 < len(source_text.get(book, [])):
                if excerpt and excerpt not in source_text[book][int(line_no) - 1]:
                    problems += 1
    u = 0
    with open(UNRESOLVED_TSV, encoding="utf-8") as f:
        next(f)
        for line in f:
            if line.strip():
                u += 1
    print("ANCIENT-PLACES: CHECK %s（主表 %d / 未解 %d / 违规 %d）"
          % ("PASS" if problems == 0 else "FAIL", n, u, problems))
    return 0 if problems == 0 else 1


def main(argv: list[str]) -> int:
    if "--check" in argv:
        return cmd_check()
    os.makedirs(ANCIENT_DIR, exist_ok=True)
    all_records, all_unresolved = [], []
    by_book: dict[str, int] = {}
    source_text: dict[str, list[str]] = {}

    for code, fname in BOOKS:
        path = os.path.join(ASSETS_DIR, "books", fname)
        with open(path, encoding="utf-8") as f:
            lines = f.read().splitlines()
        source_text[code] = lines
        parser = BookParser(code, fname)
        count = 0
        for lineno, line in enumerate(lines, 1):
            recs, unres = parser.parse_line(lineno, line)
            all_records.extend(recs)
            all_unresolved.extend(unres)
            count += len(recs)
        by_book[code] = count

    # 回源校验：原文切片必须逐字出现在锚行；失败数必须 0。
    anchor_fail = 0
    for r in all_records:
        if r["原文"] not in source_text[r["book"]][r["line"] - 1]:
            anchor_fail += 1
    if anchor_fail:
        print("ANCIENT: 回源失败 %d 条，中止" % anchor_fail)
        return 1

    # 确定性排序：书序 → 行号 → 句式 → 原文；id 按序分配，重跑不变。
    book_order = {c: i for i, (c, _) in enumerate(BOOKS)}
    all_records.sort(key=lambda r: (book_order[r["book"]], r["line"],
                                    r["句式"], r["原文"]))
    for i, r in enumerate(all_records, 1):
        r["id"] = "ancient-%05d" % i
        r["canonical_key"] = "%s|%s|%s" % (
            r["place"], r["上级"] or "-", r["book"])

    # -- 主表落盘 ---------------------------------------------------------
    cols = ["id", "canonical_key", "book", "line", "place", "上级", "类型",
            "方位", "句式", "里程原文", "里程里", "邻接", "原文", "source",
            "confidence"]
    header = "# " + "\t".join(cols)
    with open(PLACES_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write(header + "\n")
        for r in all_records:
            f.write("\t".join(str(r[c]) for c in cols) + "\n")

    # -- 未解表落盘 -------------------------------------------------------
    all_unresolved.sort(key=lambda u: (book_order[u["book"]], u["line"],
                                       u["reason"], u["原文"]))
    u_cols = ["book", "line", "place", "reason", "原文"]
    with open(UNRESOLVED_TSV, "w", encoding="utf-8", newline="\n") as f:
        f.write("# " + "\t".join(u_cols) + "\n")
        for u in all_unresolved:
            f.write("\t".join(str(u.get(c, "")) for c in u_cols) + "\n")

    # -- 索引落盘（rows/bytes/sha256 与实测一致；无时间戳，保证幂等） ------
    def entry(tsv_path: str, rows: int, source: str) -> dict:
        return {"file": os.path.basename(tsv_path), "rows": rows,
                "bytes": os.path.getsize(tsv_path),
                "sha256": sha256_file(tsv_path), "source": source}

    files = {
        "ancient_places.tsv": entry(PLACES_TSV, len(all_records),
                                    "太平寰宇记 / 元和郡县图志 / 元丰九域志"),
        "ancient_unresolved.tsv": entry(UNRESOLVED_TSV, len(all_unresolved),
                                         "抽取未收录候选（原因见 reason 列）"),
    }
    index = {
        "layer": "ancient",
        "schemaVersion": 1,
        "note": "非 place_entity v1 冻结表：本段新建 map/ancient/ 自定 schema，"
                "承载地理总志中的州县方位里程记录；同名多地按 book+line 保留，"
                "不按地名合并，canonical_key 供消费侧聚合。",
        "schema": {
            "id": "图层内稳定主键 ancient-#####，按 书/行/句式/原文 排序后顺序编号",
            "canonical_key": "place|上级|book，消费侧聚合用；不等于唯一地名",
            "book": "底本 code：taiping-huanyuji / yuanhe-junxian-tuzhi / "
                    "yuanfeng-jiuyuzhi",
            "line": "原著物理行号（1 起，含空行），回源锚",
            "place": "本条里程所定位的政区主体（州/府/军/监/郡/县/镇）",
            "上级": "标题栈推断的上一级政区；推断不到留空，confidence 降档",
            "类型": "州 | 府 | 军 | 监 | 郡 | 县 | 镇 | 未知",
            "方位": "东 | 西 | 南 | 北 | 东南 | 西南 | 东北 | 西北 | —（距去类无方位）",
            "句式": "A1 四至八到 | A2 县条目方位 | B 距/去里程",
            "里程原文": "原文中文数字 + 里（保留 余/多/半 修饰）",
            "里程里": "中文数字折算整数里；余/多 取整数部分",
            "邻接": "A1/B 句中方位或去距后的目标单位；可空",
            "原文": "命中切片（≤60 字），必须逐字回源到 line",
            "source": "原著文件名",
            "confidence": "high | medium | low（判据见抽取器 base()）",
        },
        "books": {code: {"file": fname, "rows": by_book[code]}
                  for code, fname in BOOKS},
        "files": files,
        "totals": {
            "rows": len(all_records),
            "unresolved": len(all_unresolved),
            "sourceAnchorFailures": anchor_fail,
            "byBook": by_book,
        },
    }
    with open(INDEX_JSON, "w", encoding="utf-8", newline="\n") as f:
        json.dump(index, f, ensure_ascii=False, indent=2)
        f.write("\n")

    print("ANCIENT: 主表 %d 条 / 未解 %d 条 / 回源失败 %d"
          % (len(all_records), len(all_unresolved), anchor_fail))
    for code, _ in BOOKS:
        print("  %s: %d" % (code, by_book[code]))
    return 0


if __name__ == "__main__":
    if "--refresh-index" in sys.argv[1:]:
        sys.exit(refresh_index())
    sys.exit(main(sys.argv[1:]))
