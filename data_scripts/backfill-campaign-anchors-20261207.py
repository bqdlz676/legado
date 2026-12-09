#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""战役域回源行号锚补登（2026-12-07 单）。

背景：154 场已入表战役中，27 场 CN 条目出处仅到「书名·篇目」（无行号/引文）。
本轮在仓内公版正史语料逐条窄探针复核（地名 token + 战事动词 + 对方/主将名同现），
人工裁定 12 场可核到真实战记事行；其余 15 场候选为纪年条目/传记开篇/地理志误配，
或本地无底本（西史、清实录、满文老档、建炎以来系年要录等），不强行落锚。

门禁口径（与 ``build-campaigns.py`` 一致）：
- 书文件存在；行号 1..len(lines)；引文为该行逐字子串。
- 取不到的坐标/兵力不补；不据印象补月日；不拿邻县冒充基准点。

落地范围（红线）：
- 只写本脚本与战役证据表 ``map/campaigns/_recovered-anchors-20261207.tsv``；
- 不改 committed 战役 JSON、不改 books 正文、不改 data_manifest.json；
- 不联网、纯标准库、幂等；不执行 git add/commit/push。
- 行号锚随证据表登记，待下次 R 级重建由 sources 升级；本轮坐标无变更。

用法：
    python3 backfill-campaign-anchors-20261207.py           # dry-run，只校验不写
    python3 backfill-campaign-anchors-20261207.py --apply  # 幂等落证据表
"""
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
BOOKS_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "books")
CAMPAIGN_DIR = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "map", "campaigns")
TRAIL_FILE = os.path.join(CAMPAIGN_DIR, "_recovered-anchors-20261207.tsv")

BOOK_FILE = {
    "史记": "史记.txt", "汉书": "汉书.txt", "后汉书": "后汉书.txt",
    "三国志": "三国志.txt", "晋书": "晋书.txt", "宋书": "宋书.txt",
    "南齐书": "南齐书.txt", "梁书": "梁书.txt", "陈书": "陈书.txt",
    "北齐书": "北齐书.txt", "周书": "周书.txt", "魏书": "魏书.txt",
    "南史": "南史.txt", "北史": "北史.txt", "隋书": "隋书.txt",
    "旧唐书": "旧唐书.txt", "新唐书": "新唐书.txt",
    "旧五代史": "旧五代史.txt", "新五代史": "新五代史.txt",
    "宋史": "宋史.txt", "辽史": "辽史.txt", "金史": "金史.txt",
    "元史": "元史.txt", "明史": "明史.txt", "清史稿": "清史稿.txt",
    "资治通鉴": "资治通鉴.txt", "左传": "春秋左传.txt",
    "战国策": "战国策.txt", "国语": "国语.txt",
}

# slug, 标题, 平史书名, 篇目, 行号, 引文, 今地（取自既有 centerName）
ANCHORS = [
    ("hanzhong", "定军山之战", "三国志", "蜀书·黄忠传", 1789, "定军山势作营",
     "定军山（今陕西勉县南）"),
    ("canhepi", "参合陂之战", "魏书", "太祖纪", 289, "至参合陂",
     "参合陂（今内蒙古凉城东北岱海一带）"),
    ("julu", "巨鹿之战", "史记", "项羽本纪", 561, "围钜鹿",
     "巨鹿（今河北平乡一带）"),
    ("kunyang", "昆阳之战", "后汉书", "光武帝纪上", 145, "徇昆阳",
     "昆阳（今河南叶县）"),
    ("ningyuan", "宁远之战", "明史", "袁崇焕传", 19829, "二十三日抵宁远",
     "宁远（今辽宁兴城）"),
    ("suyang", "睢阳保卫战", "资治通鉴", "唐纪三十五", 22301, "趣睢阳",
     "睢阳（今河南商丘南）"),
    ("yancheng", "郾城大捷", "宋史", "岳飞传", 86467, "逼郾城",
     "郾城（今河南漯河郾城区）"),
    ("yanling", "鄢陵之战", "左传", "成公十六年", 2075, "晋、楚遇于鄢陵",
     "鄢陵（今河南鄢陵西北）"),
    ("yashan", "崖山海战", "宋史", "瀛国公纪", 7341, "张弘范兵至崖山",
     "崖门（今广东江门新会崖山海面）"),
    ("yique", "伊阙之战", "史记", "白起王翦列传", 472, "攻韩、魏於伊阙",
     "伊阙（今河南洛阳南龙门）"),
    ("zhuxianzhen", "朱仙镇之战", "宋史", "岳飞传", 86473, "飞进军朱仙镇",
     "朱仙镇（今河南开封南）"),
    ("handan", "邯郸之战", "史记", "平原君虞卿列传", 480, "攻赵邯郸",
     "邯郸（今河北邯郸）"),
]

COORD_STATUS = ("已入表且 center 已落；本轮补回源行号/引文入证据表，待下次 R 级重建"
                "随 sources 升级；坐标无变更")
NEXT_SOURCES = ("wikisource-zh|https://zh.wikisource.org/|pending;"
                "other-edition|-|别本/校字复核")
HEADER = ["# slug", "subject", "book", "chapter", "line", "quote", "excerpt",
          "modernPlace", "coordStatus", "nextSources"]

_cache: dict[str, list[str]] = {}


def _lines(book: str) -> list[str] | None:
    fn = BOOK_FILE.get(book)
    if not fn:
        return None
    path = os.path.join(BOOKS_DIR, fn)
    if not os.path.exists(path):
        return None
    if fn not in _cache:
        with open(path, encoding="utf-8") as fh:
            _cache[fn] = fh.read().splitlines()
    return _cache[fn]


def _excerpt(line: str, quote: str) -> str:
    t = line.strip("　 \t")
    i = t.find(quote)
    if i < 0:
        return t[:60]
    lo = max(0, i - 12)
    hi = min(len(t), i + len(quote) + 36)
    return t[lo:hi]


def validate() -> list[dict]:
    rows: list[dict] = []
    for slug, subject, book, chapter, line, quote, place in ANCHORS:
        ls = _lines(book)
        if ls is None:
            rows.append({"slug": slug, "ok": False, "why": f"语料文件缺失 {book}"})
            continue
        if not (1 <= line <= len(ls)):
            rows.append({"slug": slug, "ok": False,
                         "why": f"行号越界 {line}（共 {len(ls)} 行）"})
            continue
        text = ls[line - 1]
        if quote not in text:
            rows.append({"slug": slug, "ok": False,
                         "why": "引文非该行逐字子串"})
            continue
        rows.append({"slug": slug, "ok": True, "subject": subject, "book": book,
                     "chapter": chapter, "line": line, "quote": quote,
                     "place": place, "excerpt": _excerpt(text, quote)})
    return rows


def main() -> int:
    apply = "--apply" in sys.argv
    rows = validate()
    bad = [r for r in rows if not r["ok"]]
    for r in rows:
        if r["ok"]:
            print(f"PASS {r['slug']:12s} {r['book']}·{r['chapter']} "
                  f"L{r['line']} 「{r['quote']}」")
        else:
            print(f"FAIL {r['slug']:12s} {r['why']}")
    print(f"\n可落锚 {len(rows) - len(bad)} / {len(rows)}；校验失败 {len(bad)}")

    if bad:
        print("存在校验失败，拒绝落表。", file=sys.stderr)
        return 1
    if not apply:
        print("dry-run：未写任何产物。加 --apply 幂等落证据表。")
        return 0

    lines = ["\t".join(HEADER)]
    for r in rows:
        lines.append("\t".join([
            r["slug"], r["subject"], r["book"], r["chapter"], str(r["line"]),
            r["quote"], r["excerpt"], r["place"], COORD_STATUS, NEXT_SOURCES]))
    with open(TRAIL_FILE, "w", encoding="utf-8") as fh:
        fh.write("\n".join(lines) + "\n")
    print(f"已写证据表：{os.path.relpath(TRAIL_FILE, REPO_ROOT)}（{len(rows)} 行）")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
