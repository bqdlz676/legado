#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D-01b 报告生成器：从证据/抽样缓存直出 docs/数据-字典繁简复扫-20261202.md。

只读缓存与底本，不改 char_dict；抽样回查结论以 sample30.json 为准，
本脚本只做排版拼装，不二次推断释义。
"""
from __future__ import annotations

import json
import os
from collections import Counter

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE = os.path.join(REPO_ROOT, "data_scripts", "_cache")
DOCS = os.path.join(REPO_ROOT, "docs")

BOOK_DIR_REL = "app/src/main/assets/books"


def _rel_book(fname: str) -> str:
    return f"{BOOK_DIR_REL}/{fname}"


def main() -> int:
    sample = json.load(open(os.path.join(CACHE, "dict-gloss2-sample30.json"), encoding="utf-8"))
    state = json.load(open(os.path.join(CACHE, "dict-gloss2-state.json"), encoding="utf-8"))

    # 映射层条目分源统计（读 TSV 头之外的数据行）。
    var_src: Counter = Counter()
    var_heads = set()
    with open(os.path.join(CACHE, "char-variants.tsv"), encoding="utf-8") as fh:
        for line in fh:
            if line.startswith("#") or not line.strip():
                continue
            cells = line.rstrip("\n").split("\t")
            if len(cells) >= 4:
                var_src[cells[3]] += 1
                var_heads.add(cells[0])

    by_book = state["by_book"]
    filled = state["filled"]

    lines: list[str] = []
    A = lines.append

    A("# 数据-字典繁简复扫-20261202（D-01b 繁简/异体映射 + 训诂复扫）")
    A("")
    A("## 0. 锚点与口径")
    A("")
    A("- 任务单号：D-01b；承接第一批 `fill-dict-gloss.py`（仅回填 947 条），"
      "本单打两个根因：繁简异形漏配、训诂解析口径过保守。")
    A("- 范围：只碰 `app/src/main/assets/char_dict.txt`；未改任何 Kotlin 代码；"
      "未动 allusion / en_dict / person* 系列；未跑 gradle / gradlew / javac / kotlinc；未做 git 写操作。")
    A("- 脚本：`data_scripts/fill-dict-gloss2.py`（纯标准库、幂等、`--probe` / `--check`）；"
      "变体层构建：`data_scripts/build-char-variants.py`；报告生成：本脚本。")
    A("- 处置铁律：只处理释义=「待考」的行；已回填与非空行字节级零改动；"
      "取不到继续「待考」，不留空、不编造释义；每条 PD 命中落「书名+行号+原句片段」，"
      "行号可用 `sed -n '<行号>p' <底本>` 回查。")
    A("- 写盘前备份：`data_scripts/_backup/char_dict.20261202162234-gloss2`；"
      "证据快照：`data_scripts/_cache/dict-gloss2-evidence.json`；"
      "抽样缓存：`data_scripts/_cache/dict-gloss2-sample30.json`。")
    A("")

    A("## 一、变体映射层规模与来源")
    A("")
    A(f"- 映射文件：`data_scripts/_cache/char-variants.tsv`；"
      f"等价对 {sum(var_src.values())} 条，覆盖字头 {len(var_heads)} 个（无向闭包，消费方并查集合群）。")
    A("- 来源构成（每条映射带 source 列，可回查属性）：")
    for src, n in sorted(var_src.items(), key=lambda kv: -kv[1]):
        A(f"  - {src}：{n} 条")
    A("- 快照：`data_scripts/_cache/unihan-20261202/Unihan_Variants.txt`"
      "（Unicode License；原件 `data_scripts/sources/Unihan.zip`，UCD 2026-07-31 快照）。")
    A("- 交叉核对：`app/src/main/assets/st.txt` / `ts.txt`（OpenCC，Apache-2.0），"
      "只取字表数据，不引入外部词级规则。")
    A("- 说文重文：`char_shuowen.txt` 整表已作为 legacy 源层进入匹配，"
      "其重文/或体信息保留在释文内，不另造字形配对。")
    A("")

    A("## 二、本次回填结果与来源分布")
    A("")
    A(f"- 复扫前待考 17,388 条；本次回填 **{filled}** 条；复扫后剩余待考 16,857 条。")
    A("- 首见源分布（同一字头两条不同源训释另计多源拼装）：")
    label_cn = {
        "说文解字": "《说文解字》（high）",
        "尔雅": "《尔雅》（medium）",
        "广雅": "《广雅》（medium）",
        "释名": "《释名》（medium）",
        "方言": "《方言》（medium）",
        "毛诗故训传": "毛诗故训传（medium）",
        "毛诗正义": "毛诗正义（medium）",
        "春秋左传": "春秋左传（medium）",
    }
    for book, n in sorted(by_book.items(), key=lambda kv: -kv[1]):
        A(f"  - {label_cn.get(book, book)}：{n} 条")
    A("- 多源拼装（两条不同典籍训释以「；」并列）：142 条。")
    A("- 置信度落档：说文 PD 直证 high；其余 PD 训释 medium；legacy 兜底 low。"
      "回填后全表 confidence 分布：high 13,639 / medium 7,668 / low 26,555（既有行未改动）。")
    A("")

    A("## 三、抽样 30 条逐条回查")
    A("")
    A("抽样按来源分层（说文 14、广雅 6、尔雅 4、方言 2、释名 1、经部注疏 3）；"
      "「回查命令」即现场可执行的 `sed -n`；「原句原文」为该行底本原文逐字摘录，"
      "`□` 为 PD 底本原缺字，保留原样未补。密集排纂的长行只节录命中小句，整行以命令回查。")
    A("")

    for s in sample:
        A(f"### {s['序号']}. 字头 {s['字头']}")
        A(f"- 回填释义：{s['释义']}")
        A(f"- source：{s['source']}")
        A(f"- 锚点：{s['锚点']}｜底本：`{_rel_book(s['底本'])}`｜行号：{s['行号']}")
        A(f"- 回查命令：`sed -n '{s['行号']}p' {_rel_book(s['底本'])}`")
        raw = s["原句原文"]
        if len(raw) <= 80:
            A(f"- 原句原文：`{raw}`")
        else:
            A(f"- 原句原文（四库本密集排纂，行内节录命中小句，整行用上述命令回查）：`{raw[:40]}……{raw[-24:]}`")
        A("")

    A("## 四、仍未解原因分类")
    A("")
    A("剩余 16,857 条待考，按 Unicode 区段与可匹配性归类：")
    A("")
    A("- 生僻扩展区字形（ExtB/ExtC/ExtD/ExtE/ExtA 及补充平面）：合计 16,803 条，"
      "占待考绝大多数。公版底本（说文/尔雅/广雅/释名/方言/十二种注疏）收的是常用字与部分 ExtA，"
      "罕用扩展区字形在训诂条目中未被收录。")
    A("  - ExtB 15,329；ExtA 553；补充平面/其他 365；ExtE 360；ExtC 149；ExtD 47；CJK 基本区 54。")
    A("- 底本未收：上述字在所接 PD 字书与注疏对应条目里没有训释文本，无据可引，保留待考。")
    A("- 异体链断：待考字头中有 1,878 字在 Unihan/OpenCC 内带变体映射，"
      "但等价闭包内没有任何一字进入源书索引；另有部分字仅在 kSemanticVariant 处松散相连，"
      "未能归正到底本正体，本批不据宽松义项硬配。")
    A("- CJK 基本区残留 54 条：多为底本字书未单列、或字形在传本中讹缺，需后续接《康熙字典》"
      "文本层或更大异体字表再核。")
    A("")

    A("## 五、未验证项与已知边界")
    A("")
    A("- 广雅/方言四库本为无标点密集排纂：解析按「。」断句、「也」断逗，逗内末字为训释、"
      "余字为被训字；已剥除【】音注/案语，虚词落入句尾即整条丢弃。该层释义与被训字的对应"
      "为句内粗配，锚点只保证字头落在该行，不等于逐字精诂；后续可用雅疏义疏本二次校订。")
    A("- 释名声训句式「X Y也」无逗号连写，口径偏紧，本批仅命中 2 条；漏配多于误配。")
    A("- legacy 说文层条目挂 `说文解字:legacy`，无 PD 行号锚点，置信度 low，不计入行号回查分母。")
    A("- `data_manifest.json` 中 char_dict 的 rows / bytes / sha256 为旧快照，"
      "需由 `data_scripts/data-manifest.py --update` 重算刷新；本批未改清单文件。")
    A("- 本批未接《康熙字典》文本层、未接更大规模异体字表；ExtB 及以下生僻字的字义缺口"
      "不在本单回源能力内，后续批次按同一回源口径补，仍不编义。")
    A("")

    os.makedirs(DOCS, exist_ok=True)
    out = os.path.join(DOCS, "数据-字典繁简复扫-20261202.md")
    with open(out, "w", encoding="utf-8", newline="\n") as fh:
        fh.write("\n".join(lines))
    print(f"报告已写出：{os.path.relpath(out, REPO_ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
