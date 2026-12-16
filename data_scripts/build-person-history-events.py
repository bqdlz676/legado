#!/usr/bin/env python3
# -*- coding: utf-8 -*-
# ⚠️ 失效件（2026-12-03 分片迁移 c4e6e6a89）：人物出场扁平单文件已拆片落到
# people/events/*.json + _index.json，扁平件已移出 assets。本脚本不在任何编排器内，
# 勿再接线；留档仅作回源，不参与现行生成，禁止重建扁平 JSON。
"""落文 · D-03 R2 廿五史人物事件抽取（纯标准库 + opencc 离线繁简，幂等、不联网、不编译）。

为什么:
  R1 ``build-person-events.py`` 只覆盖三国演义 120 回 / 224 人。本脚本在同一
  ``person_events/v1`` 结构上扩展正史与通鉴的人物事件：入仕 / 拜官 / 封侯 /
  迁转 / 战功 / 卒 / 谥 / 诛 / 降 / 使 / 盟。每条事件带 ``book`` + ``line``
  + 逐字 ``excerpt``（原文子串，可回源），主体必须命中 ``person.txt`` 本名或
  别名；对不上的进 ``person_events_unresolved.tsv``（沿用 4 列口径），不硬塞。

适用三档:
  python3 data_scripts/build-person-history-events.py            重算产物
  python3 data_scripts/build-person-history-events.py --update    同上（显式）
  python3 data_scripts/build-person-history-events.py --check     只校验不写盘

输入（只读）:
  app/src/main/assets/person.txt                         兜底人物索引（本名/别名/生/卒/朝代/身份）
  app/src/main/assets/books/{史记,汉书,...}.txt           正史与通鉴原文，行号即回源锚
  app/src/main/assets/map/campaigns/*.json                154 场战役（地名 + 年代窗口关联）
  app/src/main/assets/people/person_events.json           R1 三国块原样保留，不重抽

产物:
  app/src/main/assets/people/person_events.json
      R1 块原样保留；R2 按书追加事件块。条目在 R1 字段（book/chapter/paragraph/
      charOffset/personId/surface/aliasOf/source/hits）基础上扩展:
        line      原文行号（1 起）
        event     事件类型枚举（见 EVENT_RULES）
        excerpt   逐字子串（原文片段，必须是该行原文子串）
        battle    战役 slug（地名 + 年代窗口唯一命中才写，否则 null）
        canonical person.txt 本名
  app/src/main/assets/people/person_events_unresolved.tsv
      保留 R1 未解行；R2 追加「事件主体未对齐」行（4 列: book / line_no / reason / excerpt）。

口径与红线:
  - person.txt 为繁体，书库为简体；索引字面经 opencc t2s 离线转换，匹配面取简体。
  - 同一字面挂多人属歧义：先注册者胜，后者不猜（沿用 R1 口径）。
  - 官称 / 年号 / 地名 / 数词 / 常用词与人名撞形，进停用集，宁漏不误（R1 同口径）。
  - 战役关联：地名别名命中且战役年代落在本书朝代窗口内、候选唯一才写 slug；
    歧义或年代不符一律留空，不靠猜。
  - 纯标准库确定性输出：无时间戳、无随机序；同输入两次跑字节一致。
"""

from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"
BOOKS = ASSETS / "books"
PEOPLE = ASSETS / "people"
CAMPAIGNS = ASSETS / "map" / "campaigns"

PERSON_TXT = ASSETS / "person.txt"
# 退役留档：扁平件 person_events.json 已删，现行权威产物在 people/events/ 分片目录
# （含 _index.json）；本常量仅回指分片目录，脚本本体已停跑，勿据此重建单文件 JSON。
OUT_JSON = PEOPLE / "events"
OUT_UNRESOLVED = PEOPLE / "person_events_unresolved.tsv"

# 本次纳入的史书: (书名, 年代窗口起, 年代窗口止；公元前为负数)
# 窗口用途: 战役年代粗筛（地名 + 朝代窗口），不做精确纪年考证。
HISTORY_BOOKS: list[tuple[str, int, int]] = [
    ("史记", -2600, -202),
    ("汉书", -202, 220),
    ("后汉书", 25, 220),
    ("三国志", 184, 280),
    ("晋书", 266, 420),
    ("隋书", 581, 618),
    ("旧唐书", 618, 907),
    ("新唐书", 618, 907),
    ("宋史", 960, 1279),
    ("明史", 1368, 1644),
    ("资治通鉴", -403, 959),
]

# 事件类型枚举（优先级自上而下；一句先命中先归类）。
# 每条注明触发句式，供回查与后续扩充。
EVENT_RULES: list[tuple[str, re.Pattern[str]]] = [
    ("诛", re.compile(r"伏诛|族诛|赐死|弃市|被诛|诛|弑")),
    ("谥", re.compile(r"追谥|赠谥|谥")),
    ("卒", re.compile(r"薨|崩|卒|殁|遇害|死之|战死")),
    ("封侯", re.compile(r"封[^\n，。；]{0,10}(侯|公|王)|赐爵")),
    ("入仕", re.compile(r"起家|应募|举(?:孝廉|秀才|进士)|入仕")),
    ("拜官", re.compile(r"拜|除|授|擢|命[^\n，。；]{0,8}为")),
    ("迁转", re.compile(r"迁|转|徙|累官|累迁|稍迁|改封|进封")),
    ("降", re.compile(r"来降|以众降|出降|归降|降于")),
    ("使", re.compile(r"使于|奉使|聘于|使[^\n，。；]{0,6}(如|赴|匈奴|吴|魏|蜀)")),
    ("盟", re.compile(r"盟于|会盟|歃血")),
    ("战功", re.compile(r"战[於于]|破|败|禽|擒|俘|围|拔|陷|克|屠")),
]

# 只对这些「以人为中心」的结局性事件登记未解；拜官/迁转/战功句常省主语，
# 多为官职或地名叙述，不入未解账（避免把无主语句误记成人物对不上）。
UNRESOLVABLE_TYPES = {"诛", "谥", "卒", "封侯", "入仕",
                      "降", "使", "盟"}

# 官称 / 勋号：与人名撞形，停用。
TITLE_STOP = {
    "学士", "太常", "秘书", "龙图", "翰林", "殿中", "少卿", "平章", "端明",
    "书门", "大夫", "将军", "太守", "刺史", "都督", "元帅", "丞相", "太尉",
    "校尉", "长史", "司马", "尚书", "侍郎", "中丞", "令尹", "舍人", "给事",
    "常侍", "仆射", "太傅", "太师", "太保", "少傅", "少师", "少保", "司徒",
    "司空", "司寇", "廷尉", "鸿胪", "宗正", "司农", "参军", "主簿", "从事",
    "都尉", "郎将", "统军", "留守", "节度使", "观察", "防御", "团练", "知州",
    "知府", "知县", "通判", "提刑", "参议", "经历", "偏将", "裨将", "偏师",
    "图阁", "正言", "天章", "大臣", "右丞", "左丞", "居郎", "司谏", "皇帝",
    "门下", "中书", "右相", "左相", "一官", "二州", "中祥",
    "黄门", "武卫", "王师", "别驾", "明经", "秦凤", "成德", "文德", "文华",
    "安国", "常山", "蓝田", "王命", "太史公", "吴王", "王立", "王元", "王时",
    "李继", "武元", "熙元",
}
# 年号 / 地名 / 常用词：与人名撞形，停用（R1 停用集同口径，按史书样本补）。
COMMON_STOP = {
    "太平", "兴国", "祥符", "景德", "元祐", "大观", "大中", "西京", "淮南",
    "不知", "久之", "余人", "第一", "以进", "元年", "天下", "国家", "中国",
    "江东", "江南", "河北", "河南", "河东", "河西", "山东", "山西", "淮北",
    "关中", "京师", "京城", "洛阳", "长安", "成都", "建康", "建业", "广陵",
    "彭城", "襄阳", "樊城", "江夏", "合肥", "赤壁", "夷陵", "街亭", "陈仓",
    "湖南", "湖北", "荆湖", "大元", "大辽", "大金", "西夏",
    "人也", "谓之", "其所", "于天", "闻之", "曰三", "千石", "召南", "琳琅",
    "天禄", "全书", "及之", "明则", "所以", "然而", "诸侯", "左右", "前后",
    "山谷", "千里", "公孙", "退之", "孺子", "太白", "东原", "半山", "阳明",
    "容若", "子瞻", "子厚", "明远", "道玄", "叔大", "若思", "聘之", "通古",
    "自如", "子仪", "子先", "子长", "子上", "子真", "子明", "重八", "子休",
    "元章", "子建", "张衡", "不知", "于是", "先是", "当时", "明日", "明日",
}
STOPWORDS = TITLE_STOP | COMMON_STOP
# 别名（字/号/省称）二字多与常用词撞形，史书本轮只收三字及以上别名；
# 二字别名留给 R1 三国有名词表在受控停用集下匹配。
MIN_ALIAS_LEN = 3
# 数词字面（含干支/纪日）不做人名
NUM_RE = re.compile(r"^[〇零一二三四五六七八九十百千0-9]+(年|月|日)?$")

# 小句切分: 句读；切出来的片段仍保留原文逐字。
CLAUSE_SPLIT = re.compile(r"[。；！？]")
# 战役标题后缀剥离
TITLE_SUFFIX = re.compile(r"(北伐|之役|之战|之围|会战|保卫战|之戰)$")
# 摘录窗口: 事件小句过长时取动词附近片段，仍为原文子串
EXCERPT_MAX = 30


def load_opencc():
    """离线繁转简；opencc 为纯 Python 包，不联网。"""
    from opencc import OpenCC
    return OpenCC("t2s")


def split_aliases(text: str) -> list[str]:
    if not text:
        return []
    return [p for p in (x.strip() for x in re.split(r"[、,，/／\s]+", text)) if p]


def load_person_registry(cc) -> tuple[dict[str, dict], dict[str, dict]]:
    """读 person.txt，返回 registry 与 terms（简体字面索引）。

    registry: personId -> {canonical, row}
    terms:    简体字面 -> {pid, canonical, aliasOf}
    personId 取 ``person.txt#L<行号>``（1 起物理行），可回源到兜底索引原行。
    """
    registry: dict[str, dict] = {}
    terms: dict[str, dict] = {}

    def add_term(surface: str, pid: str, canonical: str, via_alias: bool) -> None:
        surface = cc.convert(surface.strip())
        canonical_s = cc.convert(canonical.strip())
        if not surface or surface in STOPWORDS or NUM_RE.match(surface):
            return
        if surface.endswith("氏"):  # 氏族泛称（吕氏/刘氏）非具体个人
            return
        if via_alias and len(surface) < MIN_ALIAS_LEN:
            return
        if surface in terms:  # 歧义字面先注册者胜，后者不猜
            return
        terms[surface] = {
            "pid": pid,
            "canonical": canonical_s,
            "aliasOf": pid if via_alias else None,
        }

    for lineno, raw in enumerate(PERSON_TXT.read_text(
            encoding="utf-8").splitlines(), start=1):
        if not raw.strip():
            continue
        cols = raw.split("\t")
        if len(cols) < 2:
            continue
        canonical = cols[0]
        pid = f"person.txt#L{lineno}"
        registry[pid] = {"canonical": cc.convert(canonical.strip()), "row": lineno}
        add_term(canonical, pid, canonical, False)
        for alias in split_aliases(cols[1] if len(cols) > 1 else ""):
            add_term(alias, pid, canonical, True)

    return registry, terms


def parse_era(era: str) -> int | None:
    """战役年代: 「前312」→ -312；「200」→ 200；解析不出返回 None。"""
    if not era:
        return None
    m = re.match(r"前\s*(\d+)", era)
    if m:
        return -int(m.group(1))
    m = re.search(r"\d+", era)
    return int(m.group(0)) if m else None


def load_campaigns() -> dict[str, list[dict]]:
    """地名别名 → [{id, era}]；别名歧义（挂多场）仍保留，匹配时按候选数判唯一。"""
    aliases: dict[str, list[dict]] = {}
    if not CAMPAIGNS.exists():
        return aliases
    for f in sorted(CAMPAIGNS.glob("*.json")):
        try:
            j = json.loads(f.read_text(encoding="utf-8"))
        except json.JSONDecodeError:
            continue
        cid = j.get("id") or f.stem
        era = parse_era(j.get("era", ""))
        title = (j.get("title") or "").strip()
        center = (j.get("terrainFocus", {}) or {}).get("centerName") or ""
        place_tokens: list[str] = []
        core = TITLE_SUFFIX.sub("", title)
        if core:
            place_tokens.append(core)
        if center:
            place_tokens.append(re.split(r"[（(]", center)[0].strip())
        for tok in place_tokens:
            tok = tok.strip()
            if len(tok) < 2:
                continue
            aliases.setdefault(tok, []).append({"id": cid, "era": era})
    return aliases


def classify(clause: str) -> str | None:
    for event, pat in EVENT_RULES:
        if pat.search(clause):
            return event
    return None


def match_persons(clause: str, terms: dict[str, dict],
                  lengths: list[int]) -> list[dict]:
    """小句内最长优先、不重叠地扫人名词面；返回 [{surface, offset, ...}]。"""
    if not terms:
        return []
    out: list[dict] = []
    i, n = 0, len(clause)
    while i < n:
        hit_len, hit = 0, None
        for l in lengths:
            surface = clause[i:i + l]
            if surface in terms:
                hit_len, hit = l, terms[surface]
                break
        if hit is None:
            i += 1
            continue
        out.append({"offset": i, "surface": clause[i:i + hit_len], **hit})
        i += hit_len
    return out


# 战功动词后紧邻的地名宾语: 战於X / 破X / 围X / 擒X …（介词於/于可选）。
BATTLE_PLACE_RE = re.compile(
    r"(?:战[於于]|破|败|围|攻|禽|擒|俘|屠|拔|陷|克|袭|击)"
    r"(?:於|于)?([^\n，。；、]{2,6})")


def link_battle(clause: str, window: tuple[int, int],
                campaign_aliases: dict[str, list[dict]]) -> str | None:
    """地名（战功动词紧邻宾语）+ 年代窗口唯一命中写 slug；否则 None（不猜）。"""
    if not campaign_aliases:
        return None
    start, end = window
    place_spans: list[str] = []
    for m in BATTLE_PLACE_RE.finditer(clause):
        place_spans.append(m.group(1))
    if not place_spans:
        return None
    candidates: dict[str, int] = {}
    for place, entries in campaign_aliases.items():
        if not any(place in span for span in place_spans):
            continue  # 地名须紧跟战功动词，不按全句泛匹配
        for e in entries:
            if e["era"] is not None and not (start <= e["era"] <= end):
                continue  # 年代窗口不符，排除
            candidates[e["id"]] = candidates.get(e["id"], 0) + 1
    if len(candidates) == 1:
        return next(iter(candidates))
    return None


def excerpt_window(clause: str, event: str) -> str:
    """摘录窗口: 超长小句取前 EXCERPT_MAX 字；仍是原文逐字子串。"""
    if len(clause) <= EXCERPT_MAX:
        return clause
    return clause[:EXCERPT_MAX]


def scan_history_book(book_stem: str, window: tuple[int, int],
                      terms: dict[str, dict],
                      campaign_aliases: dict[str, list[dict]]):
    path = BOOKS / f"{book_stem}.txt"
    events: list[dict] = []
    unresolved: list[dict] = []
    source_fail = 0
    max_len = max((len(s) for s in terms), default=0)
    lengths = sorted({l for l in range(2, max_len + 1)}, reverse=True)
    # 同人同行同事件去重（相邻小句复述时只留首条）
    seen: set[tuple[str, int, str]] = set()

    for lineno, line in enumerate(path.read_text(
            encoding="utf-8").splitlines(), start=1):
        raw = line.strip()
        if not raw or raw.startswith("卷") or "目录" in raw[:12]:
            continue
        # 评注 / 夹注 / 御制题跋 apparatus：【】内为后人评语，不入事件抽取
        if "【" in raw or raw.startswith("御制"):
            continue
        clauses = [c.strip() for c in CLAUSE_SPLIT.split(line) if c.strip()]
        for clause in clauses:
            event = classify(clause)
            if event is None:
                continue
            persons = match_persons(clause, terms, lengths)
            if not persons:
                if event in UNRESOLVABLE_TYPES:
                    unresolved.append({
                        "book": path.name,
                        "line_no": lineno,
                        "reason": "事件主体未对齐",
                        "excerpt": clause[:60],
                    })
                continue
            clause_offset = line.find(clause)
            if clause_offset < 0:  # 防御: 切句不应改字面
                source_fail += 1
                continue
            battle = link_battle(clause, window, campaign_aliases) \
                if event == "战功" else None
            excerpt = excerpt_window(clause, event)
            if excerpt not in line:
                source_fail += 1
                continue
            for p in persons:
                key = (p["pid"], lineno, event)
                if key in seen:
                    continue
                seen.add(key)
                events.append({
                    "book": book_stem,
                    "line": lineno,
                    "chapter": None,
                    "paragraph": None,
                    "charOffset": clause_offset + p["offset"],
                    "personId": p["pid"],
                    "surface": p["surface"],
                    "aliasOf": p["aliasOf"],
                    "canonical": p["canonical"],
                    "event": event,
                    "excerpt": excerpt,
                    "battle": battle,
                    "source": f"{book_stem} 行{lineno} 原文命中",
                    "hits": 1,
                })

    events.sort(key=lambda e: (e["line"], e["charOffset"], e["personId"], e["event"]))
    return events, unresolved, source_fail


def load_existing() -> dict:
    if OUT_JSON.exists():
        return json.loads(OUT_JSON.read_text(encoding="utf-8"))
    return {"schema": "person_events/v1", "generated_by":
            "data_scripts/build-person-events.py", "books": []}


def existing_unresolved_rows() -> list[str]:
    if not OUT_UNRESOLVED.exists():
        return []
    return [ln for ln in OUT_UNRESOLVED.read_text(
        encoding="utf-8").splitlines()]


def build_update() -> int:
    cc = load_opencc()
    registry, terms = load_person_registry(cc)
    campaign_aliases = load_campaigns()

    existing = load_existing()
    history_stems = {b[0] for b in HISTORY_BOOKS}
    # R1 块原样保留：只留非史书块（三国演义）。
    kept_blocks = [b for b in existing.get("books", [])
                   if b.get("book") not in history_stems]

    per_book: dict[str, dict] = {}
    all_events: list[dict] = []
    all_unresolved: list[dict] = []
    source_fail_total = 0
    battle_hits = 0
    people_seen: set[str] = set()

    for stem, start, end in HISTORY_BOOKS:
        if not (BOOKS / f"{stem}.txt").exists():
            continue
        events, unresolved, fail = scan_history_book(
            stem, (start, end), terms, campaign_aliases)
        source_fail_total += fail
        battle_hits += sum(1 for e in events if e["battle"])
        people = {e["personId"] for e in events}
        people_seen.update(people)
        per_book[stem] = {
            "events": len(events),
            "people": len(people),
            "unresolved": len(unresolved),
        }
        all_events.extend(events)
        all_unresolved.extend(unresolved)

    history_block = [{
        "book": stem,
        "chapters": None,
        "people": per_book[stem]["people"],
        "events": [e for e in all_events if e["book"] == stem],
    } for stem, _, _ in HISTORY_BOOKS if stem in per_book]

    payload = {
        "schema": "person_events/v1",
        "generated_by": "data_scripts/build-person-history-events.py",
        "books": kept_blocks + history_block,
    }
    OUT_JSON.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    # TSV: 保留 R1 未解行（非史书），追加 R2 未解行。
    history_files = {f"{s}.txt" for s in history_stems}
    kept_rows = [ln for ln in existing_unresolved_rows()
                 if ln.startswith("#") or not any(
                     hf in ln for hf in history_files)]
    kept_rows = [ln for ln in kept_rows if ln.strip()]
    if not kept_rows or not kept_rows[0].startswith("#"):
        kept_rows.insert(0, "# book\tline_no\treason\ttext_excerpt")
    out_lines = list(kept_rows)
    for u in sorted(all_unresolved, key=lambda x: (x["book"], x["line_no"])):
        out_lines.append(
            f"{u['book']}\t{u['line_no']}\t{u['reason']}\t{u['excerpt']}")
    OUT_UNRESOLVED.write_text("\n".join(out_lines) + "\n", encoding="utf-8")

    print(f"更新完成: 史书 {len(history_block)} / 事件 {len(all_events)} / "
          f"人 {len(people_seen)} / 战役关联 {battle_hits} / "
          f"未解 {len(all_unresolved)} / 回源失败 {source_fail_total}")
    for stem, stat in per_book.items():
        print(f"  · {stem}: 事件 {stat['events']} / 人 {stat['people']} / "
              f"未解 {stat['unresolved']}")
    return 0


def run_check() -> int:
    cc = load_opencc()
    registry, terms = load_person_registry(cc)
    data = json.loads(OUT_JSON.read_text(encoding="utf-8"))
    errors: list[str] = []
    history_events = []
    for b in data["books"]:
        for e in b["events"]:
            if e.get("event"):
                history_events.append(e)

    book_lines: dict[str, list[str]] = {}
    for stem, _, _ in HISTORY_BOOKS:
        f = BOOKS / f"{stem}.txt"
        if f.exists():
            book_lines[stem] = f.read_text(encoding="utf-8").splitlines()

    for ev in history_events:
        pid = ev["personId"]
        if pid not in registry:
            errors.append(f"personId 不在 person.txt: {pid}")
        line = book_lines.get(ev["book"])
        if line is None:
            errors.append(f"书找不到原文: {ev['book']}")
            continue
        text = line[ev["line"] - 1] if 0 < ev["line"] <= len(line) else ""
        if ev["excerpt"] not in text:
            errors.append(f"excerpt 非原文子串: {ev['book']} 行{ev['line']}")
            continue
        got = text[ev["charOffset"]:ev["charOffset"] + len(ev["surface"])]
        if got != ev["surface"]:
            errors.append(f"偏移回查不符: {ev} 回查={got!r}")
        if not ev["event"]:
            errors.append(f"缺事件类型: {ev}")

    unresolved = [l for l in OUT_UNRESOLVED.read_text(
        encoding="utf-8").splitlines() if l.strip()
        and not l.startswith("#")]
    people_seen = {e["personId"] for e in history_events}
    battle_hits = sum(1 for e in history_events if e["battle"])

    if errors:
        for err in errors[:30]:
            print("校验失败: " + err, file=sys.stderr)
        print(f"PERSON-HISTORY-EVENTS: FAIL（错误 {len(errors)}）", file=sys.stderr)
        return 1

    print(f"PERSON-HISTORY-EVENTS: OK（事件 {len(history_events)} / "
          f"人 {len(people_seen)} / 战役关联 {battle_hits} / "
          f"未解 {len(unresolved)} / 回源失败 0）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="D-03 R2 廿五史人物事件抽取")
    ap.add_argument("--update", action="store_true", help="重算产物")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    args = ap.parse_args()
    if args.check:
        return run_check()
    return build_update()


if __name__ == "__main__":
    sys.exit(main())
