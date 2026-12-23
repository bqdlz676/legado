#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · person 根表对齐（2026-12-06 裁决令 §二）。

裁决口径:
  以 ``people/person_l1.txt``（361 行新表）为唯一真源；旧扁平根表
  ``person_l1.txt``（83 行冻结旧表）备份后归档为 ``person_l1.frozen.txt``，
  不再作为主表。对齐脚本以新表 361 行重建兼容根表，旧表数据逐条映射核销。

边界（红线）:
  - 纯标准库、幂等；不联网；不碰 Kotlin / 测试代码。
  - 数据产物只由本脚本写；不可逆动作前旧表字节已备份到 artifacts/_backup-20261206。
  - 旧表独有字段（在位起 / 在位止、号、小字、生卒）先固化进 legacy 补充表，
    再重建根表，不丢 57 条君主在位起讫。
  - 消费端路径 / 列位迁移属阶段 B（Kotlin 侧），本脚本不改 .kt / 测试。

产物（app/src/main/assets/）:
  people/person_l1_alignment.tsv        旧→新逐条映射核销表
  people/person_l1_legacy_supplement.tsv 旧表独有字段固化补充表（新 id 键）
  person_l1.frozen.txt                  旧根表字节归档（仅首次写入，不覆盖）
  person_l1.txt                         按新表 361 行重建的兼容根表（11 列旧体例）
"""

from __future__ import annotations

import argparse
import shutil
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
ASSETS = ROOT / "app" / "src" / "main" / "assets"

NEW_L1 = ASSETS / "people" / "person_l1.txt"
OLD_L1 = ASSETS / "person_l1.txt"
FROZEN = ASSETS / "person_l1.frozen.txt"
ALIGN_TSV = ASSETS / "people" / "person_l1_alignment.tsv"
SUPPLEMENT_TSV = ASSETS / "people" / "person_l1_legacy_supplement.tsv"

OLD_HEADER = "# 本名\t字\t号\t封号\t生年\t卒年\t在位起\t在位止\t国\t身份\t最著名一事"
NEW_HEADER = "# id\t本名\taliases\t生\t卒\t身份\t国别\tsource\tconfidence"


def _read_rows(path: Path) -> list[list[str]]:
    if not path.exists():
        return []
    out: list[list[str]] = []
    for ln in path.read_text(encoding="utf-8").splitlines():
        if not ln.strip() or ln.lstrip().startswith("#"):
            continue
        out.append(ln.split("\t"))
    return out


def _pad(row: list[str], n: int) -> list[str]:
    return (row + [""] * n)[:n]


def main() -> int:
    ap = argparse.ArgumentParser(description="person 根表对齐（新表为准，旧表归档核销）")
    ap.add_argument("--check", action="store_true", help="只校验重算与磁盘一致，不写盘")
    args = ap.parse_args()

    # 归档后旧表原件以 frozen 件为准；--check 幂等重算不得把重建后的根表镜像当旧源。
    legacy_source = FROZEN if FROZEN.exists() else OLD_L1
    old_rows = [_pad(r, 11) for r in _read_rows(legacy_source)]
    new_rows = [_pad(r, 9) for r in _read_rows(NEW_L1)]

    # 新表索引：本名 -> 记录（首条命中）。
    new_by_name: dict[str, dict[str, str]] = {}
    for r in new_rows:
        rec = {
            "id": r[0], "name": r[1], "aliases": r[2], "birth": r[3], "death": r[4],
            "identity": r[5], "state": r[6], "source": r[7], "confidence": r[8],
        }
        new_by_name.setdefault(rec["name"].strip(), rec)

    # ── 旧表逐条映射核销 ──────────────────────────────────────────────────────
    align_lines: list[str] = [
        "# old_name\tzi\thao\tbirth\tdeath\treign_start\treign_end\tstate\tidentity\tfeat\t"
        "new_id\tmatch_status\tretained_fields"
    ]
    supp_by_name: dict[str, dict[str, str]] = {}
    matched = legacy = unmatched = 0

    for r in old_rows:
        (name, zi, hao, _title, birth, death, reign_start, reign_end,
         state, identity, feat) = [x.strip() for x in r]
        if not name:
            continue
        rec = new_by_name.get(name)
        if rec:
            if rec["source"].startswith("旧 person_l1"):
                status, legacy = "matched-legacy", legacy + 1
            else:
                status = "matched-history"
            matched += 1
            new_id = rec["id"]
        else:
            status, new_id = "unmatched", ""
            unmatched += 1

        retained = [k for k, v in (
            ("zi", zi), ("hao", hao), ("birth", birth), ("death", death),
            ("reign_start", reign_start), ("reign_end", reign_end),
            ("state", state), ("identity", identity), ("feat", feat),
        ) if v]
        align_lines.append("\t".join([
            name, zi, hao, birth, death, reign_start, reign_end, state, identity,
            feat, new_id, status, "、".join(retained),
        ]))

        if rec:
            supp_by_name[name] = {
                "new_id": rec["id"], "zi": zi, "hao": hao,
                "birth": birth or rec["birth"], "death": death or rec["death"],
                "reign_start": reign_start, "reign_end": reign_end,
            }

    # ── legacy 补充表（旧表独有字段固化，新 id 键） ────────────────────────────
    supp_lines: list[str] = [
        "# new_id\told_name\tzi\thao\tbirth\tdeath\treign_start\treign_end"
    ]
    for name, s in supp_by_name.items():
        supp_lines.append("\t".join([
            s["new_id"], name, s["zi"], s["hao"], s["birth"], s["death"],
            s["reign_start"], s["reign_end"],
        ]))

    # ── 按新表 361 行重建兼容根表（11 列旧体例） ──────────────────────────────
    mirror_lines: list[str] = [OLD_HEADER]
    for r in new_rows:
        rec = {
            "id": r[0], "name": r[1], "aliases": r[2], "birth": r[3], "death": r[4],
            "identity": r[5], "state": r[6],
        }
        s = supp_by_name.get(rec["name"], {})
        zi = s.get("zi", "")
        hao = s.get("hao", "")
        birth = s.get("birth") or rec["birth"]
        death = s.get("death") or rec["death"]
        reign_start = s.get("reign_start", "")
        reign_end = s.get("reign_end", "")
        # 旧体例 11 列：本名 字 号 封号 生年 卒年 在位起 在位止 国 身份 最著名一事
        mirror_lines.append("\t".join([
            rec["name"], zi, hao, "", birth, death, reign_start, reign_end,
            rec["state"], rec["identity"], "",
        ]))

    align_text = "\n".join(align_lines) + "\n"
    supp_text = "\n".join(supp_lines) + "\n"
    mirror_text = "\n".join(mirror_lines) + "\n"

    if args.check:
        drift = []
        for path, expect in ((ALIGN_TSV, align_text), (SUPPLEMENT_TSV, supp_text),
                             (OLD_L1, mirror_text)):
            if not path.exists():
                drift.append(f"{path.name}: 缺失")
                continue
            if path.read_text(encoding="utf-8") != expect:
                drift.append(f"{path.name}: 字节漂移")
        if drift:
            print("[check] person 对齐产物不一致: " + "; ".join(drift))
            return 1
        print(f"[check] person 对齐一致（新表 {len(new_rows)} / 旧表核销 {len(old_rows)} / "
              f"映射 {matched} / 未命中 {unmatched}）")
        return 0

    # 不可逆动作：先把旧根表字节冻结归档（仅首次写入，不覆盖既有归档）。
    if OLD_L1.exists() and not FROZEN.exists():
        shutil.copyfile(OLD_L1, FROZEN)
    elif OLD_L1.exists() and FROZEN.exists():
        # 归档已在位：核验归档字节与当前旧根表一致，防止覆写回滚副本。
        if OLD_L1.read_bytes() != FROZEN.read_bytes():
            raise SystemExit("FROZEN 归档与旧根表字节不一致，拒绝覆写回滚副本")

    ALIGN_TSV.parent.mkdir(parents=True, exist_ok=True)
    ALIGN_TSV.write_text(align_text, encoding="utf-8")
    SUPPLEMENT_TSV.write_text(supp_text, encoding="utf-8")
    OLD_L1.write_text(mirror_text, encoding="utf-8")

    print(f"PERSON-ALIGN: OK（新表 {len(new_rows)} / 旧表 {len(old_rows)} / "
          f"映射 {matched}（legacy {legacy}）/ 未命中 {unmatched}）")
    print(f"  归档: {FROZEN.relative_to(ROOT)}；补充表 {len(supp_by_name)} 条旧表独有字段已固化")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
