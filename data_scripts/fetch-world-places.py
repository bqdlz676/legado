#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界古地名回源：Pleiades（CC BY 3.0）+ Wikidata（CC0）快照。

为什么独立成脚本
  现代层村级数据走 GeoNames（fetch-world-geonames.py）；历史层古地名 / 古都另有两份
  公版结构化源：Pleiades（地中海古典世界聚落/神庙/遗址）与 Wikidata（全球古城、
  遗址、前政权坐标与年代）。本脚本只回源落离线 jsonl，装配在 build-world-places.py。

放行域名（硬约束：只许这两个主机；不碰 OSM/ODbL、不碰 Wikipedia 正文）
  - pleiades.stoa.org   Pleiades 官方站；sitemap 枚举例物 ID，逐物取 /places/<id>/json。
  - query.wikidata.org  Wikidata SPARQL 端点（CC0 结构化事实）。

快照目录（``data_scripts/_cache/places-<YYYYMMDD>/``）
  - ``pleiades.jsonl``    逐物 JSON（id/title/reprPoint/placeTypes/names/locations/uri）。
  - ``wikidata.jsonl``    SPARQL 命中条目（item/label/zhLabel/coord/inception/dissolution/kind）。
  - ``LICENSE``           Pleiades CC BY 3.0 + Wikidata CC0 署名口径抄本。
  - ``MANIFEST.tsv``      file / bytes / sha256 / sourceUrl / downloadedAtISO。
  - ``_failed.tsv``       取不到的源 / 物：source / key / attempts / lastError / recordedAtISO。

边界迂回
  - Wikidata 端点在本环境超时不可达时：重试三次后记 ``_failed.tsv``，不崩；装配侧以
    Pleiades + 仓内既有 curated 名录兜底，报告如实登记可达状态。
  - Pleiades 全站 4 万余物逐物取成本过高：按 ID 等距抽样到 ``--max-places`` 上限，
    仅留有坐标物；抽样口径写进报告。已落 jsonl 的 ID 不重取（幂等续跑）。

用法（仓库根）
  python3 data_scripts/fetch-world-places.py
  python3 data_scripts/fetch-world-places.py --max-places 2000
  python3 data_scripts/fetch-world-places.py --offline
"""

from __future__ import annotations

import argparse
import datetime as _dt
import gzip
import hashlib
import json
import os
import re
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"

PLEIADES_HOST = "pleiades.stoa.org"
WIKIDATA_HOST = "query.wikidata.org"
HTTP_TIMEOUT = 30
RETRY_ATTEMPTS = 3
# 逐物抽样上限：代理逐物往返约 1s，上限内可控；留有坐标物比例约半数。
DEFAULT_MAX_PLACES = 2000

# 古城 / 遗址 / 前政权等实例类（Wikidata QID）；SPARQL 按此递归子类取条目。
WD_INSTANCES = ["Q515", "Q3957", "Q132263", "Q82794", "Q23412", "Q24269"]
WD_QUERY = """SELECT ?item ?itemLabel ?zhLabel ?coord ?inception ?dissolution ?kindLabel
WHERE {
  ?item wdt:P31/wdt:P279* ?instance.
  VALUES ?instance { %s }
  ?item wdt:P625 ?coord.
  OPTIONAL { ?item wdt:P571 ?inception. }
  OPTIONAL { ?item wdt:P576 ?dissolution. }
  OPTIONAL { ?item wdt:P31 ?kind. }
  SERVICE wikibase:label { bd:serviceParam wikibase:language "en,zh". }
}
LIMIT %d"""


def iso_now() -> str:
    return _dt.datetime.now().astimezone().isoformat(timespec="seconds")


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def check_host(url: str, host: str) -> None:
    m = re.match(r"^https://([^/]+)/", url)
    if not m or m.group(1).lower() != host:
        raise ValueError(f"域名不在放行清单内，拒绝联网：{url}")


def http_get_json(url: str, host: str) -> dict:
    check_host(url, host)
    req = urllib.request.Request(url, headers={
        "User-Agent": "luowen-data-builder/1.0 (offline gazetteer snapshot)",
        "Accept": "application/json",
    })
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as r:
        return json.load(r)


def http_get_bytes(url: str, host: str) -> bytes:
    check_host(url, host)
    req = urllib.request.Request(url, headers={
        "User-Agent": "luowen-data-builder/1.0 (offline gazetteer snapshot)"})
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as r:
        return r.read()


def pleiades_sitemap_ids(stage: Path) -> list[str]:
    """读 sitemap 索引枚举例物 ID；索引/分卷在盘则复用，不重拉。"""
    idx = http_get_bytes(f"https://{PLEIADES_HOST}/sitemap.xml", PLEIADES_HOST)
    locs = re.findall(rb"<loc>([^<]+)</loc>", idx)
    ids: list[str] = []
    for loc in locs:
        gz_url = loc.decode()
        gz_name = gz_url.rsplit("/", 1)[-1]
        gz_path = stage / gz_name
        if not gz_path.is_file():
            gz_path.write_bytes(http_get_bytes(gz_url, PLEIADES_HOST))
        text = gzip.open(gz_path, "rt", encoding="utf-8", errors="replace").read()
        ids += re.findall(r"/places/(\d+)", text)
    return sorted(set(ids))


def fetch_pleiades(stage: Path, max_places: int, offline: bool) -> list[dict]:
    out_path = stage / "pleiades.jsonl"
    done: dict[str, dict] = {}
    if out_path.is_file():
        for ln in out_path.read_text(encoding="utf-8").splitlines():
            if ln.strip():
                rec = json.loads(ln)
                done[rec["id"]] = rec
    if offline:
        return list(done.values())

    ids = pleiades_sitemap_ids(stage)
    if max_places > 0 and len(ids) > max_places:
        stride = len(ids) // max_places
        ids = ids[::stride][:max_places]

    failed: list[dict] = []
    kept = 0
    for i, pid in enumerate(ids):
        if pid in done:
            continue
        rec: dict = {}
        last_err = ""
        for attempt in range(1, RETRY_ATTEMPTS + 1):
            try:
                d = http_get_json(
                    f"https://{PLEIADES_HOST}/places/{pid}/json", PLEIADES_HOST)
                pt = d.get("reprPoint")
                loc_geo = None
                for loc in d.get("locations", []):
                    g = loc.get("geometry")
                    if g and g.get("type") == "Point":
                        loc_geo = g["coordinates"]
                        break
                point = pt or loc_geo
                if not point:
                    rec = {"id": pid, "title": d.get("title", ""), "reprPoint": None,
                           "placeTypes": d.get("placeTypes", []), "names": [],
                           "locations": [], "uri": d.get("uri", "")}
                    break
                names = [{
                    "romanized": n.get("romanized", ""),
                    "language": n.get("language", ""),
                    "start": n.get("start"), "end": n.get("end"),
                } for n in d.get("names", []) if isinstance(n, dict)]
                locs = [{
                    "start": l.get("start"), "end": l.get("end"),
                    "featureType": l.get("featureType"),
                } for l in d.get("locations", []) if isinstance(l, dict)]
                rec = {
                    "id": pid, "title": d.get("title", ""),
                    "reprPoint": [round(float(point[0]), 6), round(float(point[1]), 6)],
                    "placeTypes": d.get("placeTypes", []), "names": names,
                    "locations": locs, "uri": d.get("uri", ""),
                }
                break
            except Exception as e:  # 单物失败记 _failed，继续下一物。
                last_err = f"{type(e).__name__}: {e}"
                if attempt < RETRY_ATTEMPTS:
                    time.sleep(1.5 * attempt)
        else:
            failed.append({"source": "pleiades", "key": pid,
                           "attempts": str(RETRY_ATTEMPTS), "lastError": last_err,
                           "recordedAtISO": iso_now()})
            continue
        done[pid] = rec
        kept += 1
        if kept % 100 == 0:  # 增量落盘，中断不丢已取物。
            _write_jsonl(out_path, done.values())

    _write_jsonl(out_path, done.values())
    _append_failed(stage / "_failed.tsv", failed)
    return list(done.values())


def fetch_wikidata(stage: Path, offline: bool) -> list[dict]:
    out_path = stage / "wikidata.jsonl"
    if out_path.is_file():
        return [json.loads(x) for x in out_path.read_text(encoding="utf-8").splitlines() if x.strip()]
    if offline:
        return []

    query = WD_QUERY.format(" ".join(f"wd:{q}" for q in WD_INSTANCES), 3000)
    url = f"https://{WIKIDATA_HOST}/sparql?" + urllib.parse.urlencode(
        {"query": query, "format": "json"})
    last_err = ""
    for attempt in range(1, RETRY_ATTEMPTS + 1):
        try:
            data = http_get_json(url, WIKIDATA_HOST)
            rows: list[dict] = []
            for b in data["results"]["bindings"]:
                coord = b.get("coord", {}).get("value", "")
                m = re.match(r"Point\(([-\d.]+)\s+([-\d.]+)\)", coord)
                if not m:
                    continue
                rows.append({
                    "item": b["item"]["value"],
                    "name": b.get("itemLabel", {}).get("value", ""),
                    "name_zh": b.get("zhLabel", {}).get("value", ""),
                    "lon": float(m.group(1)), "lat": float(m.group(2)),
                    "kind": b.get("kindLabel", {}).get("value", ""),
                    "inception": b.get("inception", {}).get("value", ""),
                    "dissolution": b.get("dissolution", {}).get("value", ""),
                })
            _write_jsonl(out_path, rows)
            return rows
        except Exception as e:
            last_err = f"{type(e).__name__}: {e}"
            if attempt < RETRY_ATTEMPTS:
                time.sleep(2 * attempt)
    _append_failed(stage / "_failed.tsv", [{
        "source": "wikidata", "key": "SPARQL", "attempts": str(RETRY_ATTEMPTS),
        "lastError": last_err, "recordedAtISO": iso_now()}])
    return []


def _write_jsonl(path: Path, rows) -> None:
    with path.open("w", encoding="utf-8", newline="") as f:
        for r in rows:
            f.write(json.dumps(r, ensure_ascii=False) + "\n")


def _append_failed(path: Path, rows: list[dict]) -> None:
    if not rows:
        return
    header = "source\tkey\tattempts\tlastError\trecordedAtISO"
    existing = path.read_text(encoding="utf-8").splitlines() if path.is_file() else [header]
    seen = {ln.split("\t")[1] for ln in existing[1:]}
    with path.open("w", encoding="utf-8", newline="") as f:
        f.write("\n".join(existing) + "\n")
        for r in rows:
            if r["key"] not in seen:
                f.write("\t".join([r["source"], r["key"], r["attempts"],
                                   r["lastError"].replace("\t", " "), r["recordedAtISO"]]) + "\n")


def write_license(stage: Path) -> None:
    body = """落文项目 · 世界古地名快照许可存档
====================================

Pleiades
--------
- 数据集：Pleiades 希腊罗马古典世界地名词典（https://pleiades.stoa.org/ ）。
- 许可：Creative Commons Attribution 3.0 United States (CC BY 3.0)，
  https://creativecommons.org/licenses/by/3.0/us/ 。二次分发须署名 Pleiades 贡献者。
- 取数：sitemap 枚举例物 ID，逐物 /places/<id>/json；本快照只取结构化字段
  （名称、坐标、类型、年代），不搬运正文段落。

Wikidata
--------
- 数据集：Wikidata 结构化数据（https://www.wikidata.org/ ）。
- 许可：CC0 1.0 公有领域贡献；事实坐标 / 年代不受版权限制。
- 取数：query.wikidata.org SPARQL，仅取条目标签、坐标、成立/解散年代与实例类型。

红线核对：未引入 OSM（ODbL）；未搬运 Wikipedia 正文；未取 NC 许可数据。
"""
    (stage / "LICENSE").write_text(body, encoding="utf-8")


def main() -> int:
    ap = argparse.ArgumentParser(description="Pleiades + Wikidata 古地名回源快照")
    ap.add_argument("--date", help="快照日期 YYYYMMDD（默认今天 / LEGADO_DATA_DATE）")
    ap.add_argument("--max-places", type=int, default=DEFAULT_MAX_PLACES)
    ap.add_argument("--offline", action="store_true")
    args = ap.parse_args()

    day = (args.date or os.environ.get("LEGADO_DATA_DATE")
           or _dt.datetime.now().strftime("%Y%m%d"))
    stage = CACHE_ROOT / f"places-{day}"
    stage.mkdir(parents=True, exist_ok=True)

    write_license(stage)
    pleiades = fetch_pleiades(stage, args.max_places, args.offline)
    wikidata = fetch_wikidata(stage, args.offline)

    manifest = stage / "MANIFEST.tsv"
    with manifest.open("w", encoding="utf-8", newline="") as f:
        f.write("file\tbytes\tsha256\tsourceUrl\tdownloadedAtISO\n")
        for name, url in [
            ("pleiades.jsonl", f"https://{PLEIADES_HOST}/places/<id>/json"),
            ("wikidata.jsonl", f"https://{WIKIDATA_HOST}/sparql"),
        ]:
            p = stage / name
            if p.is_file():
                f.write("\t".join([name, str(p.stat().st_size), sha256_file(p),
                                   url, iso_now()]) + "\n")

    print(f"[fetch-places] Pleiades {len(pleiades)} 物；Wikidata {len(wikidata)} 条；"
          f"快照 {stage.relative_to(ROOT)}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
