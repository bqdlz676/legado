#!/usr/bin/env python3
"""has_source=false 条目三分类 dry-run 审计（2026-12-07）。

只读盘点：读取 ``app/src/main/assets/data_manifest.json`` 中 ``has_source=false``
条目，按路径 / 生成器归入三类，**不写回 manifest、不改任何产品数据**：

- ``derived``   内部派生 / 编译缓存：站内 books 扫描派生索引台账、本地汇编、二进制
                编译缓存；可由清单规则白名单补标 ``internal-*`` 来源口径，或属解析
                器二进制豁免，不计外部缺源缺口。
- ``supplement`` 可补源：legacy 导入 / 可核快照背书，补 ``source`` 标记后可转
                ``has_source=true``（须走 ``data-manifest.py --update`` 合法收口，
                不手改 manifest）。
- ``review``    待核：books 正文红线件 / 归属骑线未定件，本轮不动，留主控核定。

用法::

    python3 data_scripts/audit-has-source-false-20261207.py            # dry-run 表
    python3 data_scripts/audit-has-source-false-20261207.py --json    # 机读 JSON

落地口径（本轮不执行）：分类定稿后，把 ``derived`` 内部派生件补进
``data-manifest.py`` 的 ``RULE_SOURCE_PATH``（internal-books-derived /
internal-compiled），再跑 ``data-manifest.py --update`` 重建清单；二进制豁免件
保持 false 并在台账注明。禁止手改 ``data_manifest.json``。
"""
import json
import os
import sys

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MANIFEST = os.path.join(REPO_ROOT, "app", "src", "main", "assets", "data_manifest.json")

# ③ 待核：books 正文红线件（本轮不碰）+ 骑线源表。
BOOK_PREFIX = "books/"
REVIEW_PATHS = {"allusion.txt"}

# ① 派生免源：站内 books 扫描派生的名物未解台账。
ENTITY_UNRESOLVED = {
    "entity/cauldron_unresolved.tsv",
    "entity/horse_unresolved.tsv",
    "entity/landscape_unresolved.tsv",
    "entity/prescription_unresolved.tsv",
    "entity/sword_unresolved.tsv",
    "entity/taoist_temple_unresolved.tsv",
    "entity/temple_unresolved.tsv",
    "entity/tower_unresolved.tsv",
    "entity/zither_unresolved.tsv",
}
# ① 派生免源：典故 / 兵书 / 词 / 典章 索引层与人物注疏。
DERIVED_PATHS = {
    "lexicon/allusion/allusion_external_source.tsv",
    "lexicon/allusion/allusion_polysemy.tsv",
    "lexicon/allusion/allusion_prefix_audit.tsv",
    "lexicon/allusion/by_confidence.tsv",
    "lexicon/allusion/by_head2.tsv",
    "lexicon/allusion/by_head2_stats.tsv",
    "lexicon/allusion/by_term.tsv",
    "lexicon/allusion/lemma_allusion.tsv",
    "lexicon/bingshu/entries.tsv",
    "lexicon/ci/by_first_char.tsv",
    "lexicon/ci/by_pinyin.tsv",
    "lexicon/dianzhang/entries.tsv",
    "people/person_bio.tsv",
}
# ① 派生免源：本地地名汇编 + 二进制编译字典（解析器豁免或 internal-compiled）。
GEO_DERIVED = {"place.txt", "place_geo.json", "world_place.txt", "world_place_en.txt"}
BINARY_EXEMPT = {"ci_pinyin.bin", "en_dict.bin", "zh_ci.bin"}

# ② 可补源：legacy 迁入表，核快照后可标 legacy / snapshot。
SUPPLEMENT_PATHS = {"dict/char_dict_cn_short.tsv"}


def classify(entry: dict) -> tuple[str, str, str]:
    """返回 (分类, 建议来源口径, 备注)。"""
    p = entry["path"]
    base = os.path.basename(p)
    if p.startswith(BOOK_PREFIX) or p in REVIEW_PATHS:
        return "review", "—", "books 正文红线 / 骑线源表，本轮不动"
    if p in SUPPLEMENT_PATHS:
        return "supplement", "legacy/snapshot", "legacy 导入，核 _cache 快照后补 source 标记"
    if p in ENTITY_UNRESOLVED or p in DERIVED_PATHS:
        return "derived", "internal-books-derived", "站内 books 扫描派生索引 / 台账"
    if p in GEO_DERIVED:
        return "derived", "internal-compiled", "本地地名汇编派生"
    if base in BINARY_EXEMPT:
        return "derived", "binary-exempt", "二进制编译缓存，解析器按豁免不计外部缺源"
    return "review", "—", "未命中规则，需人工定性"


def main() -> int:
    with open(MANIFEST, encoding="utf-8") as f:
        manifest = json.load(f)
    entries = manifest["entries"].values() if isinstance(manifest["entries"], dict) else manifest["entries"]
    false = [e for e in entries if not e.get("has_source")]

    rows = []
    for e in false:
        cls, label, note = classify(e)
        rows.append({
            "path": e["path"],
            "domain": e["domain"],
            "generator": e["generator"],
            "rows": e["rows"],
            "class": cls,
            "proposed_source": label,
            "note": note,
        })

    from collections import Counter
    cnt = Counter(r["class"] for r in rows)
    total = len(entries)
    true_now = total - len(false)

    if "--json" in sys.argv:
        print(json.dumps({"total": total, "false": len(false),
                          "by_class": dict(cnt), "rows": rows}, ensure_ascii=False, indent=1))
        return 0

    print(f"manifest 总件: {total}  has_source=false: {len(false)}  "
          f"现状覆盖率: {true_now / total * 100:.3f}%")
    print(f"分类: derived={cnt['derived']}  supplement={cnt['supplement']}  review={cnt['review']}\n")
    for r in sorted(rows, key=lambda x: (x["class"], x["path"])):
        print(f"[{r['class']:10}] {r['path']:48} {r['domain']:8} {r['proposed_source']}")

    # 落地后投影（合法 --update 收口后）：supplement + derived 内部派生可转 true；
    # binary-exempt 保持 false 属豁免；review 保持 false 待核。
    derived_white = sum(1 for r in rows if r["class"] == "derived" and r["proposed_source"] != "binary-exempt")
    supplement = cnt["supplement"]
    closeable = derived_white + supplement
    print(f"\n投影: 可闭环转 true {closeable} 件（派生白名单 {derived_white} + 补源 {supplement}）；")
    print(f"  落地后覆盖率 ≈ {(true_now + closeable) / total * 100:.3f}%；")
    print(f"  残留 false {len(false) - closeable} 件（二进制豁免 3 + 待核 7）。")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
