#!/usr/bin/env python3
"""沙盘骨架 JSON 校验器（N-011 真实读取的禁编译兜底）。

为什么存在：本仓禁本地 Kotlin 编译，读取器 SandboxSkeleton.kt 只能在云端 CI 验证；
这份脚本用与读取器**同一套**字段规则在本地把四份 JSON 真读一遍，跑通即证明数据形态可被读取器吃下。
适用条件：schemaVersion=1 的 assets/sandbox/*.json；不替代 CI 单测，只做数据面把关。
退出码：0 全通过；1 有硬错误。
"""
import json
import os
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..",
                    "app", "src", "main", "assets", "sandbox")
BOOKS = ["honglou", "sanguo", "xiyou", "shuihu"]

# 约束条目数下限：四部合计 ≥32 地点 / ≥24 人物 / ≥16 事件（规格 §十四 第 3 条）
FLOOR = {"places": 32, "persons": 24, "events": 16}

# type 白名单：既有八类 + v2 新增两类（garden/water），未列者按 other 计并告警
TYPE_WHITELIST = {"temple", "daoist", "tower", "palace", "pavilion",
                  "bridge", "tomb", "academy", "garden", "water", "other"}

PLACE_REQ = ["id", "name", "type", "x", "y"]
PERSON_REQ = ["id", "name", "role", "sourceChapter"]
EVENT_REQ = ["id", "name", "placeIds", "personIds", "order"]

errors = []
totals = {"places": 0, "persons": 0, "events": 0}
unknown_type = 0

for book in BOOKS:
    path = os.path.join(ROOT, book + ".json")
    if not os.path.exists(path):
        errors.append("%s: 文件缺失" % book)
        continue
    with open(path, encoding="utf-8") as f:
        data = json.load(f)

    # 顶层缺键 → 读取器返回 null 并回落 SeedSandbox；这里直接判硬错误
    for k in ("schemaVersion", "bookKey", "bookTitle", "places", "persons", "events"):
        if k not in data:
            errors.append("%s: 缺顶层键 %s" % (book, k))
    if data.get("bookKey") != book:
        errors.append("%s: bookKey 与文件名不符（%s）" % (book, data.get("bookKey")))

    pid = {p.get("id") for p in data.get("places", [])}
    per = {p.get("id") for p in data.get("persons", [])}
    ids = set()

    for kind, req in (("places", PLACE_REQ), ("persons", PERSON_REQ), ("events", EVENT_REQ)):
        items = data.get(kind, [])
        totals[kind] += len(items)
        for it in items:
            iid = it.get("id")
            if not iid:
                errors.append("%s/%s: 某条缺 id" % (book, kind))
                continue
            if iid in ids:
                errors.append("%s/%s: id 重复 %s" % (book, kind, iid))
            ids.add(iid)
            for k in req:
                if k not in it:
                    errors.append("%s/%s/%s: 缺必填 %s" % (book, kind, iid, k))

    for p in data.get("places", []):
        t = p.get("type")
        if t not in TYPE_WHITELIST:
            unknown_type += 1
            errors.append("%s/places/%s: type 不在白名单 %s" % (book, p.get("id"), t))
        par = p.get("parentId")
        if par is not None and par not in pid:
            errors.append("%s/places/%s: parentId 悬空 %s" % (book, p.get("id"), par))
        # patchRef 必须指向真实文件：引用了却不存在，SyntheticTerrainElevation 会静默退回平面，
        # 界面上看不出错，所以必须在数据面拦住
        pat = p.get("patchRef")
        if pat is not None and not os.path.exists(os.path.join(ROOT, "patches", pat)):
            errors.append("%s/places/%s: patchRef 文件不存在 patches/%s" % (book, p.get("id"), pat))
        # geometry 可选；给了就必须是 polygon/polyline 且至少 2 个二维点（否则读取器会按 null 丢形状）
        geo = p.get("geometry")
        if geo is not None:
            if geo.get("kind") not in ("polygon", "polyline"):
                errors.append("%s/places/%s: geometry.kind 非法 %s" % (book, p.get("id"), geo.get("kind")))
            pts = geo.get("pts") or []
            if len(pts) < 2 or any(len(q) != 2 for q in pts):
                errors.append("%s/places/%s: geometry.pts 形状非法（%d 点）" % (book, p.get("id"), len(pts)))

    for p in data.get("persons", []):
        home = p.get("homePlaceId")
        if home is not None and home not in pid:
            errors.append("%s/persons/%s: homePlaceId 悬空 %s" % (book, p.get("id"), home))

    for e in data.get("events", []):
        for q in e.get("placeIds") or []:
            if q not in pid:
                errors.append("%s/events/%s: placeIds 悬空 %s" % (book, e.get("id"), q))
        for q in e.get("personIds") or []:
            if q not in per:
                errors.append("%s/events/%s: personIds 悬空 %s" % (book, e.get("id"), q))

    print("%-8s places=%2d persons=%2d events=%2d  synth=%s"
          % (book, len(data.get("places", [])), len(data.get("persons", [])),
             len(data.get("events", [])), data.get("identity", {}).get("synthetic")))

print("合计 places=%d persons=%d events=%d type未知=%d"
      % (totals["places"], totals["persons"], totals["events"], unknown_type))

for kind, floor in FLOOR.items():
    if totals[kind] < floor:
        errors.append("合计 %s=%d 低于下限 %d" % (kind, totals[kind], floor))

if errors:
    print("FAIL %d 条：" % len(errors))
    for e in errors:
        print("  -", e)
    sys.exit(1)
print("PASS 四份骨架全部通过字段规则与引用完整性校验")
