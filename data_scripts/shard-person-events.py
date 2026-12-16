#!/usr/bin/env python3
# ⚠️ 一次性留档：扁平→分片迁移已于 2026-12-03（c4e6e6a89）跑完一轮，775 片 + 索引
# 落地；build() 为历史一次性动作，勿再接线。--check 仍按 people/events/ 分片与
# _index.json 做只读一致性校验，可继续使用。
"""人物出场单文件 → 按书分片（2026-12-03 GitHub 100 MB 硬限事故产物）。

为什么要有它：`people/person_events.json` 一轮扩到 23 万人物后长到 147.5 MiB，
GitHub pre-receive 直接拒收（单文件上限 100 MB），整批数据卡在本地推不上去。
拆片不是砍数据：按书切成小片 + 一张索引，总数与每条事件原样保留，运行时按书惰性加载，
反而比一次性读 147 MiB 更省内存。

用法：
  python3 data_scripts/shard-person-events.py            # 生成分片与索引
  python3 data_scripts/shard-person-events.py --check    # 只校验分片与索引一致
"""
import argparse
import hashlib
import json
import os
import re
import sys

ASSETS = os.path.join(os.path.dirname(os.path.dirname(os.path.abspath(__file__))),
                      "app", "src", "main", "assets")
# SRC 指向的扁平单文件已移出 assets；路径名保留仅用于 --check 探测扁平件残留。
# 现行权威产物：OUT_DIR 分片 + INDEX 索引；build() 勿再跑。
SRC = os.path.join(ASSETS, "people", "person_events.json")
OUT_DIR = os.path.join(ASSETS, "people", "events")
INDEX = os.path.join(OUT_DIR, "_index.json")


def slug(text: str) -> str:
    """书名列转文件名：保留中英数字，其余折成下划线，避免路径穿越。"""
    s = re.sub(r"[^\w\u4e00-\u9fff]+", "_", text).strip("_")
    return s[:60] or "book"


def sha256_of(path: str) -> str:
    h = hashlib.sha256()
    with open(path, "rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def build() -> int:
    with open(SRC, encoding="utf-8") as f:
        doc = json.load(f)
    schema = doc.get("schema", "person_events/v1")
    gen = doc.get("generated_by", "")
    os.makedirs(OUT_DIR, exist_ok=True)
    shards, seen = [], set()
    for i, blk in enumerate(doc.get("books", [])):
        book = blk.get("book", f"book-{i}")
        name = f"{i:03d}-{slug(book)}"
        while name in seen:            # 同名书（不同卷本）加序号，不许互相覆盖
            name += "_x"
        seen.add(name)
        path = os.path.join(OUT_DIR, name + ".json")
        payload = {"schema": schema, "generated_by": gen,
                   "book": book, "chapters": blk.get("chapters", 0),
                   "people": blk.get("people", 0), "events": blk.get("events", [])}
        with open(path, "w", encoding="utf-8") as f:
            json.dump(payload, f, ensure_ascii=False, separators=(",", ":"))
        shards.append({"file": name + ".json", "book": book,
                       "events": len(payload["events"]), "people": payload["people"],
                       "bytes": os.path.getsize(path), "sha256": sha256_of(path)})
    index = {"schema": schema, "generated_by": gen, "shard_count": len(shards),
             "total_events": sum(s["events"] for s in shards),
             "total_people": sum(s["people"] for s in shards),
             "shards": shards}
    with open(INDEX, "w", encoding="utf-8") as f:
        json.dump(index, f, ensure_ascii=False, indent=1)
    print(f"SHARD: 分片 {len(shards)} / 事件 {index['total_events']} / 人物 {index['total_people']}")
    return 0


def check() -> int:
    with open(INDEX, encoding="utf-8") as f:
        index = json.load(f)
    bad, events, people = [], 0, 0
    for s in index["shards"]:
        p = os.path.join(OUT_DIR, s["file"])
        if not os.path.exists(p):
            bad.append((s["file"], "缺文件"))
            continue
        if sha256_of(p) != s["sha256"]:
            bad.append((s["file"], "sha 不符"))
            continue
        with open(p, encoding="utf-8") as f:
            d = json.load(f)
        if len(d["events"]) != s["events"]:
            bad.append((s["file"], "事件数不符"))
        events += s["events"]
        people += s["people"]
    mono = os.path.exists(SRC)
    verdict = "PASS" if not bad and not mono else "FAIL"
    print(f"SHARD-CHECK: {verdict}（分片 {index['shard_count']} / 事件 {events} / 人物 {people} / 问题 {len(bad)}"
          f"{' / 单文件仍在' if mono else ''}）")
    for b in bad[:10]:
        print("  ", b)
    return 0 if verdict == "PASS" else 1


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--check", action="store_true")
    return check() if ap.parse_args().check else build()


if __name__ == "__main__":
    sys.exit(main())
