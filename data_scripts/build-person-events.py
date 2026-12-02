#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · D-03 R1 人物逐章出场抽取（纯标准库、幂等、不联网、不编译）。

为什么:
  阅读页人名气泡需要「此人本章出场位置」的可回源数据（落文-原文-04:187
  分页阶段逐字扫描正文；:212 段内字符偏移映射到页号行号）。本脚本从
  书库原文按「第X回」切章，逐段扫描人名词表，产出 person_events.json，
  每条命中可凭 chapter/paragraph/charOffset 回查到同一字面。

适用三档:
  python3 data_scripts/build-person-events.py            等价 --update，重算产物
  python3 data_scripts/build-person-events.py --update  重算 JSON 与未解清单
  python3 data_scripts/build-person-events.py --check  只校验，不写盘；末行打印汇总
  python3 data_scripts/build-person-events.py --book 罗贯中·三国演义
                                                        只处理指定书名片段（R2 预留）

输入（只读）:
  app/src/main/assets/people/person_l1.txt     L1 手校人物（id,本名,aliases,...）
  app/src/main/assets/person_core.txt          核心档案（id,canonical,...,zi,hao,fief）
  app/src/main/assets/person_alias.txt         别名表（别名,归属,类型,国,起年,止年）
  data_scripts/_cache/sanguo-roster.tsv       三国补录 roster（每行带 source，可空）

产物:
  app/src/main/assets/people/person_events.json
      条目契约: book, chapter, paragraph, charOffset, personId, surface,
                aliasOf, source, hits（同人同章合并为一条，hits 记命中次数）
  app/src/main/assets/people/person_events_unresolved.tsv
      切不进任何章的文本行（书名题首、章外残句等），不许默默跳过。

口径与红线:
  - 章号由中文数字归一为整数；R1 三国应连续 1..120。
  - 别名词表中「谥称/爵称」是泛称（如文公、桓公），在三国语料里非唯一
    人名字面，误命中风险高，本轮不参与出场匹配，仅留档可查。
  - 单字别名最小长度 2；命中先长后短，跨字面不重叠。
  - personId 只能落在 l1 / core / roster 三处之一；落不进注册表的别名不登记。
  - 脚本纯标准库；同一输入两次跑出字节一致（无时间戳、无随机序）。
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

L1 = PEOPLE / "person_l1.txt"
CORE = ASSETS / "person_core.txt"
ALIAS = ASSETS / "person_alias.txt"
ROSTER = ROOT / "data_scripts" / "_cache" / "sanguo-roster.tsv"
OUT_JSON = PEOPLE / "person_events.json"
OUT_UNRESOLVED = PEOPLE / "person_events_unresolved.tsv"

# 章回标题: 第X回，X 为中文数字或阿拉伯数字
HEAD_RE = re.compile(r"^\s*第\s*([一二三四五六七八九十百零〇0-9]+)\s*回")
# 别名最小长度: 单字别名（如 员、围、旅）在文言里多为常用字，误命中面太大
MIN_ALIAS_LEN = 2
# 别名类型白名单: 只把能指向具体人的别名纳入匹配
ALIAS_KEEP_TYPES = {"字", "号", "本名", "省称", "小名", "俗称"}
# 泛称类别名本轮不匹配（非唯一指代，三国正文里易撞常用词）
ALIAS_SKIP_TYPES = {"谥称", "爵称"}

# 已知与常用词撞形的二字字面，宁可不收（运行后据误命中样本继续补）。
# 为什么单列: 词表命中是纯字符串匹配，遇常用词必然误判；显式停用比
# 靠上下文规则兜底更稳，也便于 R2 按书复用。每条均经原文上下文核对:
# 山谷=河谷地形 / 千里=日行千里 / 公孙=姓氏碎片(公孙瓚) / 退之=退下他
# 之 / 孺子=黄口孺子 / 太白=金星 / 东原=东面原野 / 半山=半山腰 /
# 阳明=妖贼称号 / 容若=容貌像 / 子瞻=其子名瞻 / 子厚=父子厚恩 /
# 明远=高明远见 / 道玄=道访孔明 / 叔大=皇叔大名 / 若思=若念及 /
# 聘之=聘他 / 通古=不通古今 / 自如=挥洒自如 / 子仪=董旻段误切 /
# 子先=儿子先尝 / 子长=这孩子长成 / 子上=天子上马 / 子真=许褚段误切 /
# 子明=天子明诏 / 重八=重八十斤 / 子休=二子休得无礼(夏侯楙字另见 roster)
STOPWORDS: set[str] = {
    "山谷", "千里", "公孙", "退之", "孺子", "太白", "东原", "半山",
    "阳明", "容若", "子瞻", "子厚", "明远", "道玄", "叔大", "若思",
    "聘之", "通古", "自如", "子仪", "子先", "子长", "子上", "子真",
    "子明", "重八", "子休", "元章", "子建", "张衡",
}

CN_DIGIT = {"零": 0, "〇": 0, "一": 1, "二": 2, "三": 3, "四": 4, "五": 5,
            "六": 6, "七": 7, "八": 8, "九": 9}


def cn_to_int(token: str) -> int:
    """中文数字转整数，覆盖 一..一百二十（三国回目上限）。"""
    if token.isdigit():
        return int(token)
    total, section, digit = 0, 0, 0
    for ch in token:
        if ch == "十":
            section += (digit or 1) * 10
            digit = 0
        elif ch == "百":
            section += digit * 100
            digit = 0
        elif ch in CN_DIGIT:
            digit = CN_DIGIT[ch]
    return total + section + digit


def split_tsv(line: str) -> list[str]:
    return [c.strip() for c in line.rstrip("\n").split("\t")]


def read_rows(path: Path) -> list[list[str]]:
    if not path.exists():
        return []
    rows: list[list[str]] = []
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        rows.append(split_tsv(line))
    return rows


def split_aliases(text: str) -> list[str]:
    """别名列按顿号/逗号/斜杠/空白切开，去空保序。"""
    if not text:
        return []
    parts = re.split(r"[、,，/／\s]+", text)
    return [p for p in (x.strip() for x in parts) if p]


def load_registry():
    """读 l1 / core / roster 三张表，返回 registry 与 terms。

    registry: personId -> {canonical, source, confidence}
    terms:    命中字面 -> {pid, aliasOf, kind}
    """
    registry: dict[str, dict[str, str]] = {}
    terms: dict[str, dict[str, object]] = {}
    canonical_to_pid: dict[str, str] = {}

    def add_term(surface: str, pid: str, alias_of: str | None, kind: str) -> None:
        surface = surface.strip()
        if not surface or surface in STOPWORDS:
            return
        if alias_of is not None and len(surface) < MIN_ALIAS_LEN:
            return
        # 同一字面挂多人属歧义，本轮不猜，保留先注册者并跳过后者
        if surface in terms:
            return
        terms[surface] = {"pid": pid, "aliasOf": alias_of, "kind": kind}

    # 1) L1: id 本名 aliases 生 卒 身份 国别 source confidence
    for row in read_rows(L1):
        if len(row) < 2:
            continue
        pid, canon = row[0], row[1]
        registry[pid] = {
            "canonical": canon,
            "source": row[7] if len(row) > 7 else "",
            "confidence": row[8] if len(row) > 8 else "",
        }
        canonical_to_pid.setdefault(canon, pid)
        add_term(canon, pid, None, "canonical")
        for alias in split_aliases(row[2] if len(row) > 2 else ""):
            add_term(alias, pid, pid, "alias")

    # 2) core: id canonical dynasty birth death identity feat state source
    #    confidence proofread zi hao fief
    for row in read_rows(CORE):
        if len(row) < 2:
            continue
        pid, canon = row[0], row[1]
        registry[pid] = {
            "canonical": canon,
            "source": row[8] if len(row) > 8 else "",
            "confidence": row[9] if len(row) > 9 else "",
        }
        canonical_to_pid.setdefault(canon, pid)
        add_term(canon, pid, None, "canonical")
        for col in (11, 12, 13):  # 字 / 号 / 封邑
            for alias in split_aliases(row[col] if len(row) > col else ""):
                add_term(alias, pid, pid, "alias")

    # 3) roster 补录（三国专属）: person_id canonical aliases source confidence
    for row in read_rows(ROSTER):
        if len(row) < 2:
            continue
        pid, canon = row[0], row[1]
        registry[pid] = {
            "canonical": canon,
            "source": row[3] if len(row) > 3 else "",
            "confidence": row[4] if len(row) > 4 else "high",
        }
        canonical_to_pid.setdefault(canon, pid)
        add_term(canon, pid, None, "canonical")
        for alias in split_aliases(row[2] if len(row) > 2 else ""):
            add_term(alias, pid, pid, "alias")

    # 4) person_alias.txt: 别名 归属 类型 国 起年 止年
    for row in read_rows(ALIAS):
        if len(row) < 2:
            continue
        alias, owner = row[0], row[1]
        atype = row[2] if len(row) > 2 else ""
        if alias.startswith("@"):  # 爵称占位符，非人名字面
            continue
        if atype in ALIAS_SKIP_TYPES:
            continue
        if atype and atype not in ALIAS_KEEP_TYPES:
            continue
        owner_pid = canonical_to_pid.get(owner)
        if owner_pid is None:
            # 归属落不进注册表，不猜指向，跳过
            continue
        add_term(alias, owner_pid, owner_pid, "alias")

    return registry, terms


def split_chapters(lines: list[str]):
    """按回目切章；返回 chapters 与章外未解行 (行号, 摘录)。

    章号口径: 以阅读顺序位置为准（1..N），不用回目里的数字。
    为什么: 现场原文 101–109 回回目编号传抄讹脱（误作「一百十一…一百
    十九」，与后文 111–119 重号），回目数字不可靠；阅读顺序才是阅读页
    翻页依据。原回目文本留在 title，解析出的 headingNum 仅作诊断对照。
    """
    chapters: list[dict[str, object]] = []
    orphans: list[tuple[int, str]] = []
    heading_warnings: list[tuple[int, str]] = []
    current: dict[str, object] | None = None
    for idx, line in enumerate(lines):
        m = HEAD_RE.match(line)
        if m:
            num = len(chapters) + 1
            current = {"num": num, "headingNum": cn_to_int(m.group(1)),
                       "title": line.strip(), "paras": []}
            chapters.append(current)
        elif line.strip():
            if current is None:
                orphans.append((idx + 1, line.strip()))
            else:
                current["paras"].append(line.strip())
    # 回目数字与位置序不符的，落诊断清单，不静默放过
    for chap in chapters:
        if chap["headingNum"] != chap["num"]:
            heading_warnings.append(
                (chap["num"],
                 f"回目编号讹脱: 位置 {chap['num']} 回 / "
                 f"原文作「{chap['title']}」"))
    return chapters, orphans, heading_warnings


def scan_book(book_file: Path, registry: dict, terms: dict):
    """扫一本书，返回 (events 列表, 章数, 未解行列表)。"""
    text = book_file.read_text(encoding="utf-8")
    lines = text.splitlines()
    chapters, orphans, heading_warnings = split_chapters(lines)

    max_len = max((len(s) for s in terms), default=0)
    # 长度从长到短，命中先长后短
    lengths = sorted({l for l in range(2, max_len + 1)}, reverse=True)

    # key=(pid, chapter) -> 合并条目；首见偏移落位，hits 累计
    merged: dict[tuple[str, int], dict[str, object]] = {}
    for chap in chapters:
        num = chap["num"]
        paras = chap["paras"]  # type: ignore[assignment]
        for p_idx, para in enumerate(paras):
            i, n = 0, len(para)
            while i < n:
                hit_len = 0
                hit = None
                for l in lengths:
                    surface = para[i:i + l]
                    if surface in terms:
                        hit_len, hit = l, terms[surface]
                        break
                if hit is None:
                    i += 1
                    continue
                pid = hit["pid"]  # type: ignore[index]
                key = (pid, num)
                if key not in merged:
                    merged[key] = {
                        "book": book_file.stem,
                        "chapter": num,
                        "paragraph": p_idx,
                        "charOffset": i,
                        "personId": pid,
                        "surface": para[i:i + hit_len],
                        "aliasOf": hit["aliasOf"],
                        "source": f"{book_file.stem} 第{num}回 原文命中",
                        "hits": 0,
                    }
                merged[key]["hits"] = int(merged[key]["hits"]) + 1
                i += hit_len

    events = sorted(merged.values(),
                    key=lambda e: (e["chapter"], e["personId"], e["paragraph"]))
    return events, len(chapters), orphans, heading_warnings


def build_update(book_filter: str | None) -> int:
    registry, terms = load_registry()
    book_files = sorted(
        p for p in BOOKS.glob("*.txt")
        if book_filter is None or book_filter in p.name
    )
    if not book_files:
        print(f"未找到匹配书目: {book_filter}", file=sys.stderr)
        return 2

    all_events: list[dict[str, object]] = []
    total_chaps = 0
    unresolved_rows: list[str] = ["# book\tline_no\treason\ttext_excerpt"]
    people_seen: set[str] = set()

    for book in book_files:
        events, nchap, orphans, warnings = scan_book(book, registry, terms)
        all_events.extend(events)
        total_chaps += nchap
        people_seen.update(e["personId"] for e in events)
        for line_no, excerpt in orphans:
            unresolved_rows.append(
                f"{book.name}\t{line_no}\t章外未解行\t{excerpt[:60]}"
            )
        for line_no, excerpt in warnings:
            unresolved_rows.append(
                f"{book.name}\t{line_no}\t回目讹脱\t{excerpt[:60]}"
            )

    payload = {
        "schema": "person_events/v1",
        "generated_by": "data_scripts/build-person-events.py",
        "books": [{
            "book": book_files[0].stem if len(book_files) == 1 else "multiple",
            "chapters": total_chaps,
            "people": len(people_seen),
            "events": all_events,
        }],
    }
    OUT_JSON.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )
    OUT_UNRESOLVED.write_text("\n".join(unresolved_rows) + "\n",
                              encoding="utf-8")

    print(f"更新完成: 书 {len(book_files)} / 章 {total_chaps} / "
          f"人 {len(people_seen)} / 事件 {len(all_events)} / "
          f"未解 {len(unresolved_rows) - 1}")
    return 0


def run_check(book_filter: str | None) -> int:
    registry, _ = load_registry()
    data = json.loads(OUT_JSON.read_text(encoding="utf-8"))
    events = [e for b in data["books"] for e in b["events"]]

    errors: list[str] = []
    chapters_seen: set[int] = set()
    people_seen: set[str] = set()

    # 重新打开原文，供偏移回查
    book_text: dict[str, list[str]] = {}
    for book in BOOKS.glob("*.txt"):
        book_text[book.stem] = book.read_text(encoding="utf-8").splitlines()

    for ev in events:
        pid = ev["personId"]
        if pid not in registry:
            errors.append(f"personId 不在注册表: {pid}")
        if not ev["surface"]:
            errors.append(f"空 surface: {ev}")
        chapters_seen.add(ev["chapter"])
        people_seen.add(pid)

        # 偏移回查: 章/段/偏移必须切回同一字面
        book_lines = book_text.get(ev["book"])
        if book_lines is None:
            errors.append(f"书找不到原文: {ev['book']}")
            continue
        chapters, _, _ = split_chapters(book_lines)
        chap_map = {c["num"]: c for c in chapters}
        chap = chap_map.get(ev["chapter"])
        if chap is None:
            errors.append(f"章号缺失: {ev['chapter']}")
            continue
        paras = chap["paras"]  # type: ignore[assignment]
        if ev["paragraph"] >= len(paras):
            errors.append(f"段号越界: {ev}")
            continue
        para = paras[ev["paragraph"]]
        got = para[ev["charOffset"]:ev["charOffset"] + len(ev["surface"])]
        if got != ev["surface"]:
            errors.append(f"偏移回查不符: {ev} 回查={got!r}")

    # 章号连续: R1 三国应为 1..120
    if chapters_seen:
        expect = set(range(1, max(chapters_seen) + 1))
        missing = expect - chapters_seen
        if missing:
            errors.append(f"章号缺号: {sorted(missing)[:10]}")

    unresolved = OUT_UNRESOLVED.read_text(encoding="utf-8").splitlines()
    unresolved_n = max(0, len([l for l in unresolved if l.strip()
                               and not l.startswith("#")]))

    if errors:
        for err in errors[:30]:
            print("校验失败: " + err, file=sys.stderr)
        print(f"PERSON-EVENTS: FAIL（错误 {len(errors)}）", file=sys.stderr)
        return 1

    print(f"PERSON-EVENTS: OK（书 {len(data['books'])} / 章 {len(chapters_seen)} "
          f"/ 人 {len(people_seen)} / 事件 {len(events)} / 未解 {unresolved_n}）")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser(description="D-03 人物逐章出场抽取")
    ap.add_argument("--update", action="store_true", help="重算产物")
    ap.add_argument("--check", action="store_true", help="只校验不写盘")
    ap.add_argument("--book", metavar="文件名", help="只处理指定书名片段")
    args = ap.parse_args()

    if args.check:
        return run_check(args.book)
    return build_update(args.book)


if __name__ == "__main__":
    sys.exit(main())
