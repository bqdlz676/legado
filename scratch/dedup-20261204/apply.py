#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""2026-12-04 退役/活动重合处置落盘（一次性；口径见 analyze.py 与交付报告）。

动作：
1. C2 半截代谢：从退役分片删除对应行（活动台账保留）；删除行 id/domain/note 前 60
   字写入 scratch 附录清单，不整段搬原文。
2. C1 可安全移除：从活动台账移除 9 条已回填销账 allusion 行；退役留痕保留。
3. 残留重合（C1 闸口受限 + C3 证据竞争）两边都留，登记进 _index.json conflicts 块。
4. 生成 allusion 丢锚点清单 _allusion_lost_tail_ids.tsv；刷新 index 实盘指标。

不手改 index 数字：rows/bytes/sha256 一律由 _refresh_index_flat_entries 按实盘重算。
"""
from __future__ import annotations
import os, re, json, hashlib, importlib.util, collections

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
U = os.path.join(REPO, "app", "src", "main", "assets", "_unresolved")
RD = os.path.join(U, "_retired")
SCRATCH = os.path.join(REPO, "scratch", "dedup-20261204")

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


RE_REASON = re.compile(r"reason=([^;]*)")


def verdict(note: str) -> str:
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


def main():
    active = load_active()
    retired = cu.load_retired()
    inter = sorted(set(active) & set(retired))

    derived, _u, _s, _sc = cu.collect_from_sources(None)
    cu.collect_legacy_allusion(derived)

    al = {}
    with open(os.path.join(REPO, "app", "src", "main", "assets",
                           "allusion.txt"), encoding="utf-8", errors="ignore") as f:
        for raw in f:
            p = raw.rstrip("\n").split("\t")
            if len(p) >= 4:
                al[p[0].strip()] = p[3].strip()

    c2, c1_removable, conflicts, lost_tail = [], [], [], []
    blocked = collections.Counter()

    for i in inter:
        dom = active[i]["domain"]
        ac = active[i]["cols"]
        rc = retired[i]
        active_note = ac[10] if len(ac) > 10 else ""
        ret_note = rc.get("note", "")
        v = verdict(ret_note)
        anchored = "回扫候选：" in active_note

        if not v:
            # C2 半截代谢：无退役依据，note 仅旧活动行留存。
            c2.append(i)
            continue

        if anchored:
            conflicts.append({
                "id": i, "domain": dom, "kind": "ambiguous",
                "reason": "活动行 note 仍带回扫候选锚点，退役行判 " + v +
                          "，两边证据竞争，机器不硬认，交人工判。"})
            continue

        # 无锚点、退役依据明确
        still_daikao = (dom == "allusion" and
                        al.get(i.split("allusion-legacy-")[-1]) == "待考")
        in_derived = i in derived.get(dom, {})
        if not in_derived and not still_daikao:
            c1_removable.append(i)
        else:
            blocker = "bare-daikao-gate" if still_daikao else "cross-table-gate"
            blocked[blocker] += 1
            why = {
                "source_exhausted": "退役依据 source_exhausted:* 明确；但 allusion.txt "
                    "对应主题仍标待考，裸待考闸要求台账保留 subject 登记，物理移除会判红；"
                    "待 allusion.txt 状态落地后再销账。",
                "resolved_center": "退役依据 RESOLVED-CENTER @证据行 明确；但源表 "
                    "battle_unresolved.tsv 仍列该 id，跨表矛盾闸会判「源表有登记，台账缺行」；"
                    "待源表同步销账后再移出活动台账。",
            }.get(v, f"退役依据 {v} 明确，但移除被既有闸口/源表对账阻塞（{blocker}）。")
            conflicts.append({"id": i, "domain": dom, "kind": "gate-blocked",
                               "reason": why})

        # allusion 丢锚点清单：重合且活动行无回扫候选
        if dom == "allusion" and not anchored:
            lost_tail.append(i)

    print(f"intersection {len(inter)} | C2 purge {len(c2)} | "
          f"C1 removable {len(c1_removable)} | conflicts {len(conflicts)} | "
          f"lost-tail {len(lost_tail)} | blocked {dict(blocked)}")

    # ---- 1. C2 退役行删除（附录清单落 scratch，不进包）----
    appendix = os.path.join(SCRATCH, "purged-retired-appendix.tsv")
    with open(appendix, "w", encoding="utf-8") as f:
        f.write("id\tdomain\tnote_head60\n")
        for i in c2:
            note = retired[i].get("note", "")
            f.write(f"{i}\t{active[i]['domain']}\t{note[:60]}\n")
    for i in c2:
        del retired[i]
    cu.write_retired(retired)

    # ---- 2. C1 可移除：活动台账删行（退役留痕保留）----
    allusion_path = os.path.join(U, "allusion.tsv")
    if c1_removable:
        drop = set(c1_removable)
        kept = []
        with open(allusion_path, encoding="utf-8") as f:
            for raw in f:
                ident = raw.split("\t", 1)[0]
                if ident in drop and not raw.lstrip().startswith("#"):
                    continue
                kept.append(raw)
        tmp = allusion_path + ".tmp"
        with open(tmp, "w", encoding="utf-8") as f:
            f.writelines(kept)
        os.replace(tmp, allusion_path)

    # ---- 3. allusion 丢锚点清单 ----
    lost_path = os.path.join(U, "_allusion_lost_tail_ids.tsv")
    lost_reason = ("早期 sync 重写 note 时「回扫候选：」锚点尾巴已丢；当前活动行无 "
                   "书:行锚可回，本轮只登记不恢复。")
    with open(lost_path, "w", encoding="utf-8") as f:
        f.write("# allusion 早期已丢回扫锚点 id 清单（只判定不恢复；role="
                "allusion-lost-note-tail）\n")
        f.write("id\tlostReason\n")
        for i in sorted(lost_tail):
            f.write(f"{i}\t{lost_reason}\n")

    # ---- 4. 刷新 index 实盘指标（不手改数字）----
    cu._refresh_index_flat_entries()

    # ---- 5. conflicts 块登记 ----
    with open(cu.INDEX_FILE, encoding="utf-8") as f:
        idx = json.load(f)
    idx["conflicts"] = {
        "schemaVersion": 1,
        "note": "active/retired 重合本轮未机器择一的登记；kind=ambiguous 两边证据竞争，"
                "kind=gate-blocked 退役权威但移除被既有闸口/源表对账阻塞。交下一轮人工判。",
        "entries": conflicts,
    }
    tmp = cu.INDEX_FILE + ".tmp"
    with open(tmp, "w", encoding="utf-8") as f:
        json.dump(idx, f, ensure_ascii=False, indent=2)
        f.write("\n")
    os.replace(tmp, cu.INDEX_FILE)

    # 落盘统计供报告核对
    stats = {
        "intersection": len(inter),
        "c2_purged": len(c2),
        "c1_removable": len(c1_removable),
        "conflicts": len(conflicts),
        "ambiguous": sum(1 for c in conflicts if c["kind"] == "ambiguous"),
        "gate_blocked": sum(1 for c in conflicts if c["kind"] == "gate-blocked"),
        "lost_tail": len(lost_tail),
        "blocked": dict(blocked),
    }
    json.dump(stats, open(os.path.join(SCRATCH, "apply-stats.json"), "w"),
              ensure_ascii=False, indent=1)
    print(json.dumps(stats, ensure_ascii=False))


if __name__ == "__main__":
    main()
