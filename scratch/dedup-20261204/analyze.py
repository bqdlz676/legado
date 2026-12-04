#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""2026-12-04 退役/活动重合判定分析（只读，不写台账）。

判定口径（与报告一致，可自证）：
- C1 权威退役：退役行带明确退役/销账依据 —— reason=source_exhausted:* /
  policy_settled:* / resolved:* / person_empty|person_is_office，或 note 明示
  `RESOLVED-CENTER @证据行` / `回源轮落表；依据`。
- C2 半截代谢：note 为空，或既无 reason= 也无 status= 也无落表/ resolved 标记，
  note 仅为旧活动行 note 的原样留存（自动补占位 / 书:行锚 / 自由文本）。
- C3 判不出：活动行 note 仍带「回扫候选：」锚点，退役行却判耗尽/销账，两边证据
  互相竞争，机器不硬认。
"""
from __future__ import annotations
import os, re, json, collections, importlib.util

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
U = os.path.join(REPO, "app", "src", "main", "assets", "_unresolved")
RD = os.path.join(U, "_retired")

spec = importlib.util.spec_from_file_location(
    "cu", os.path.join(REPO, "data_scripts", "collect-unresolved.py"))
cu = importlib.util.module_from_spec(spec)
spec.loader.exec_module(cu)


def read_flat(path):
    rows = {}
    for raw in open(path, encoding="utf-8", errors="ignore"):
        line = raw.rstrip("\n")
        if not line.strip() or line.lstrip().startswith("#"):
            continue
        p = line.split("\t")
        if p[0] in ("id", "字头"):
            continue
        rows[p[0]] = p
    return rows


def load_active():
    active = {}
    for name in sorted(os.listdir(U)):
        p = os.path.join(U, name)
        if name.endswith(".tsv") and not name.startswith("_"):
            for i, c in read_flat(p).items():
                active[i] = {"domain": name[:-4], "file": name, "cols": c}
        elif os.path.isdir(p) and not name.startswith("_"):
            for part in sorted(os.listdir(p)):
                if part.endswith(".tsv"):
                    for i, c in read_flat(os.path.join(p, part)).items():
                        active[i] = {"domain": name, "file": f"{name}/{part}", "cols": c}
    return active


def load_retired():
    ret = {}
    for name in sorted(os.listdir(RD)):
        if name.endswith(".tsv"):
            for i, c in read_flat(os.path.join(RD, name)).items():
                ret[i] = {"file": name, "cols": c}
    return ret


RE_REASON = re.compile(r"reason=([^;]*)")


def retired_verdict(note: str) -> str:
    """返回退役依据标签；空串=无依据。"""
    n = note.strip()
    m = RE_REASON.search(n)
    if m:
        r = m.group(1).strip()
        if r.startswith("source_exhausted:"):
            return "source_exhausted"
        if r.startswith("policy_settled:"):
            return "policy_settled"
        if r.startswith("resolved:"):
            return "resolved"
        if r in ("person_empty", "person_is_office"):
            return "person_denoise"
        return "unknown_reason:" + r
    if n.startswith("RESOLVED-CENTER @"):
        return "resolved_center"
    if "回源轮落表" in n:
        return "backfill_landed"
    return ""


def classify(active_note: str, ret_note: str) -> tuple[str, str]:
    verdict = retired_verdict(ret_note)
    if verdict:
        if "回扫候选：" in active_note:
            return "C3", f"active-anchor-vs-retired:{verdict}"
        return "C1", verdict
    # 无退役依据
    if re.search(r"status=([^;]*)", ret_note):
        return "C3", "status-only-no-reason"
    return "C2", "half-metabolized"


def main():
    active = load_active()
    ret = load_retired()
    inter = sorted(set(active) & set(ret))

    derived, _u, _s, _sc = cu.collect_from_sources(None)
    cu.collect_legacy_allusion(derived)

    al = {}
    with open(os.path.join(REPO, "app", "src", "main", "assets",
                           "allusion.txt"), encoding="utf-8", errors="ignore") as f:
        for raw in f:
            p = raw.rstrip("\n").split("\t")
            if len(p) >= 4:
                al[p[0].strip()] = p[3].strip()

    buckets = collections.defaultdict(list)
    per_domain = collections.Counter()
    samples = collections.defaultdict(list)
    for i in inter:
        dom = active[i]["domain"]
        ac = active[i]["cols"]
        rc = ret[i]["cols"]
        active_note = ac[10] if len(ac) > 10 else ""
        ret_note = rc[5] if len(rc) > 5 else ""
        cls, why = classify(active_note, ret_note)
        buckets[cls].append({"id": i, "domain": dom, "why": why,
                              "active_status": ac[9] if len(ac) > 9 else "",
                              "active_note": active_note, "ret_note": ret_note,
                              "ret_file": ret[i]["file"],
                              "in_derived": i in derived.get(dom, {})})
        per_domain[dom] += 1
        if len(samples[dom]) < 3:
            samples[dom].append({"id": i, "ret_note": ret_note[:120],
                                 "active_status": ac[9] if len(ac) > 9 else ""})

    # C1 可移除判定：不在 derived 源表，且 allusion.txt 对应主题不再是待考
    for b in buckets["C1"]:
        if b["domain"] == "allusion":
            subj = b["id"].split("allusion-legacy-")[-1]
            b["still_daikao"] = al.get(subj) == "待考"
        else:
            b["still_daikao"] = False
        b["removable"] = (not b["in_derived"]) and (not b["still_daikao"])

    out = {
        "active_total": len(active),
        "retired_total": len(ret),
        "overlap_total": len(inter),
        "per_domain": dict(per_domain.most_common()),
        "samples": {k: v for k, v in samples.items()},
        "buckets": {k: v for k, v in buckets.items()},
    }
    os.makedirs(os.path.join(REPO, "scratch", "dedup-20261204"), exist_ok=True)
    with open(os.path.join(REPO, "scratch", "dedup-20261204", "buckets.json"),
              "w", encoding="utf-8") as f:
        json.dump(out, f, ensure_ascii=False, indent=1)

    print("active", len(active), "retired", len(ret), "overlap", len(inter))
    print("per domain:", dict(per_domain.most_common()))
    for cls in ("C1", "C2", "C3"):
        rows = buckets[cls]
        print(cls, len(rows))
        if cls == "C1":
            rem = [r for r in rows if r["removable"]]
            blk = [r for r in rows if not r["removable"]]
            print("  removable", len(rem), "blocked", len(blk))
            print("  verdict:", collections.Counter(r["why"] for r in rows))
            print("  blocked by:", collections.Counter(
                "source-listed" if r["in_derived"] else
                ("bare-daikao" if r["still_daikao"] else "?") for r in blk))
        if cls == "C3":
            print("  why:", collections.Counter(r["why"] for r in rows))


if __name__ == "__main__":
    main()
