#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""落文 · 世界现代地名 GeoNames 逐国抓源（可重跑、幂等、单国失败不崩）。

为什么独立成脚本
  中国侧到村数据走国家统计局名录 + GeoNames CN 坐标快照（见 prep-place-coords.py）；
  世界侧（除 CN 既有 278 个分片外的全球国家）的行政层级与村级居民点，底料统一取
  GeoNames 公开转储。原始转储先落离线快照，装配脚本（build-world-geonames.py）只读
  快照、不联网；本脚本负责回源、校验与许可登记，便于复跑与许可审计。

数据源与许可
  - GeoNames gazetteer，CC BY 4.0（https://www.geonames.org/ ），二次分发须署名
    © GeoNames。许可口径抄本见快照 ``LICENSE``；转储说明 ``readme.txt`` 一并归档。
  - 只放行 ``download.geonames.org``；不碰 OSM/ODbL，不碰 alternateNames 全球大包。
  - 不拉 ``allCountries.zip`` 整包；按 ISO 国家码逐国取 ``<CC>.zip``，另取
    ``no-country.zip``（无国别要素，落片 ``WW-XX``）。

快照目录（``data_scripts/_cache/geonames-<YYYYMMDD>/``）
  - ``<CC>.zip``            每国原始转储（含 ``<CC>.txt`` + readme）；已在盘且 testzip
                            通过的不重下；中断残留 ``<CC>.zip.part`` 按 Range 续传。
  - ``countryInfo.txt``     国家码 / 英文名 / 首都 / 人口等元信息。
  - ``readme.txt``          GeoNames 转储格式与许可说明原文。
  - ``LICENSE``             CC BY 4.0 署名要求抄本（基于 readme.txt 口径）。
  - ``MANIFEST.tsv``        file / bytes / sha256 / sourceUrl / downloadedAtISO。
  - ``_failed.tsv``         三次重试仍失败的国家：cc / countryName / attempts /
                            lastError / recordedAtISO；不静默丢弃、不整单崩。

代理体量迂回
  本环境代理单响应体截断在约 1.25 MiB；大于该体量的国家 zip 按 HTTP Range 分
  1 MiB 片逐片取、本地拼回，拼回后 ``zipfile.testzip`` 校验；范围请求不被支持时
  退化为整包单次 GET（小国家直通过）。

用法（仓库根）
  python3 data_scripts/fetch-world-geonames.py                 # 逐国全量回源
  python3 data_scripts/fetch-world-geonames.py --only JP,FR    # 只取指定国家码
  python3 data_scripts/fetch-world-geonames.py --offline       # 不联网，只校验在盘快照
  python3 data_scripts/fetch-world-geonames.py --date 20261202

退出码：0 = 全部国家快照就位（失败国已记 _failed.tsv 不算硬失败）；
        1 = 脚本自身意外错误；2 = 元信息（countryInfo / readme）取不到或许可缺件。
"""

from __future__ import annotations

import argparse
import datetime as _dt
import hashlib
import os
import re
import sys
import time
import urllib.error
import urllib.request
import zipfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE_ROOT = ROOT / "data_scripts" / "_cache"

SOURCE_NAME = "geonames"
ALLOWED_HOST = "download.geonames.org"
BASE_URL = "https://download.geonames.org/export/dump/"
# 单片 1 MiB：低于代理截断线（实测约 1.25 MiB），Range 续传粒度；整包小于该片时一片取完。
CHUNK_BYTES = 1_000_000
RETRY_ATTEMPTS = 3
HTTP_TIMEOUT = 90
# 无国别要素的专用片代码（ISO 3166 留空段，沿用 GeoNames 自身命名 no-country）。
NO_COUNTRY_CC = "XX"
# 中国侧已由既有 ``shards/CN-*.tsv`` 278 片五级覆盖（统计局名录 + GeoNames CN 坐标
# 回填）；世界侧不重复落 WW-CN，避免同域双份维护与包体翻倍。其余国家全部逐国回源。
EXCLUDE_CC = {"CN"}

MANIFEST_HEADER = "file\tbytes\tsha256\tsourceUrl\tdownloadedAtISO"
FAILED_HEADER = "cc\tcountryName\tattempts\tlastError\trecordedAtISO"


def iso_now() -> str:
    """下载时间统一 ISO 8601（本地时区偏移），与既有快照清单口径一致。"""
    return _dt.datetime.now().astimezone().isoformat(timespec="seconds")


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def check_host_allowed(url: str) -> None:
    """只放行 download.geonames.org；其余主机直接拒绝，不发出请求。"""
    m = re.match(r"^https://([^/]+)/", url)
    if not m:
        raise ValueError(f"URL 非 https 或无法解析主机：{url}")
    host = m.group(1).lower()
    if host != ALLOWED_HOST:
        raise ValueError(f"域名不在 GeoNames 放行清单内，拒绝联网：{host}")


def http_request(url: str, range_spec: str | None = None) -> tuple[bytes, dict]:
    """单次 HTTP GET；带 Range 时返回 206 分片。代理断连抛 URLError 由上层重试。"""
    check_host_allowed(url)
    headers = {"User-Agent": "luowen-data-builder/1.0 (offline gazetteer snapshot)"}
    if range_spec:
        headers["Range"] = range_spec
    req = urllib.request.Request(url, headers=headers)
    with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
        body = resp.read()
        return body, dict(resp.headers)


def head_length(url: str) -> int | None:
    """取 Content-Length；HEAD 被代理吞掉时返回 None，由分片首包 Content-Range 补。"""
    try:
        check_host_allowed(url)
        req = urllib.request.Request(url, method="HEAD")
        with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
            cl = resp.headers.get("Content-Length")
            return int(cl) if cl else None
    except (urllib.error.URLError, ValueError, OSError):
        return None


def download_zip(cc: str, dest: Path) -> None:
    """下载一国 zip：在盘且校验通过则跳过；否则 Range 分片续传拼回并 testzip。

    抛异常由调用方按 RETRY_ATTEMPTS 重试；成功后 dest 为完整可解包 zip。
    """
    url = BASE_URL + f"{cc if cc != NO_COUNTRY_CC else 'no-country'}.zip"
    part = dest.with_suffix(dest.suffix + ".part")

    existing_ok = False
    if dest.is_file():
        try:
            with zipfile.ZipFile(dest) as zf:
                if zf.testzip() is None:
                    existing_ok = True
        except (zipfile.BadZipFile, OSError):
            existing_ok = False
    if existing_ok:
        return  # 已在盘且完整，不重下（幂等纪律）。

    total = head_length(url)
    have = part.stat().st_size if part.is_file() else 0
    if total is not None and have >= total:
        have = 0  # 残留已齐但未成包，重来一遍拼接。
        part.unlink(missing_ok=True)

    buf = part.open("ab") if have else part.open("wb")
    try:
        start = have
        while total is None or start < total:
            end = min(start + CHUNK_BYTES - 1, total - 1) if total else start + CHUNK_BYTES - 1
            body, headers = http_request(url, f"bytes={start}-{end}")
            if total is None:
                cr = headers.get("Content-Range") or ""
                m = re.search(r"/(\d+)$", cr)
                if m:
                    total = int(m.group(1))
            if not body:
                raise OSError(f"空分片 @{start}")
            buf.write(body)
            buf.flush()
            start += len(body)
            if total is not None and start >= total:
                break
        buf.close()
        part.replace(dest)
        with zipfile.ZipFile(dest) as zf:
            if zf.testzip() is not None:
                raise zipfile.BadZipFile("zip testzip 校验失败")
    except Exception:
        buf.close()
        raise


def parse_country_info(text: str) -> list[dict[str, str]]:
    """countryInfo.txt -> [{cc, name, capital, geonameId}]；注释行/空行跳过。"""
    out: list[dict[str, str]] = []
    for ln in text.splitlines():
        if not ln.strip() or ln.startswith("#"):
            continue
        f = ln.split("\t")
        if len(f) < 5:
            continue
        out.append({
            "cc": f[0].strip(),
            "name": f[4].strip(),
            "capital": f[5].strip() if len(f) > 5 else "",
            "geonameId": f[16].strip() if len(f) > 16 else "",
        })
    return out


def write_license(stage: Path, readme_text: str) -> None:
    """CC BY 4.0 署名要求抄本；readme.txt 原文附后，不凭印象写许可口径。"""
    body = f"""落文项目 · GeoNames 世界地名快照许可存档
==========================================

数据来源
--------
- 数据集：GeoNames 地理名称数据库（https://www.geonames.org/ ）。
- 转储端点：{BASE_URL}（按 ISO 国家码逐国 <CC>.zip；另 no-country.zip）。
- 快照日期：{stage.name.split('-')[-1]}。

许可口径
--------
- GeoNames 数据以 Creative Commons Attribution 4.0 License（CC BY 4.0）发布：
  https://creativecommons.org/licenses/by/4.0/
- 二次分发须保留署名 “© GeoNames”。本项目派生表 source 列登记 geonames，
  对外发布时随包附本许可与署名。
- 红线核对：未引入 OSM（ODbL）要素；未引入 NGA GNS 之外的强传染许可数据。

下列为快照时 readme.txt 中许可与格式说明原文：
----------------------------------------------
{readme_text.strip()}
"""
    (stage / "LICENSE").write_text(body, encoding="utf-8")


def main() -> int:
    ap = argparse.ArgumentParser(description="GeoNames 世界地名逐国回源快照")
    ap.add_argument("--date", help="快照目录日期 YYYYMMDD（默认今天 / LEGADO_DATA_DATE）")
    ap.add_argument("--only", help="逗号分隔 ISO 国家码，只取这些国家")
    ap.add_argument("--offline", action="store_true", help="不联网，仅校验在盘快照与清单")
    ap.add_argument("--limit", type=int, default=0, help="最多处理国家数（联调兜底，0=不限）")
    args = ap.parse_args()

    day = (args.date or os.environ.get("LEGADO_DATA_DATE")
           or _dt.datetime.now().strftime("%Y%m%d"))
    if not (day.isdigit() and len(day) == 8):
        print(f"[fetch-world] 日期非法 {day!r}，需 YYYYMMDD", file=sys.stderr)
        return 2
    stage = CACHE_ROOT / f"{SOURCE_NAME}-{day}"
    stage.mkdir(parents=True, exist_ok=True)

    only = {x.strip().upper() for x in args.only.split(",") if x.strip()} if args.only else None

    # 1) 元信息：countryInfo.txt + readme.txt（离线分支只读在盘件）。
    ci_path = stage / "countryInfo.txt"
    rm_path = stage / "readme.txt"
    if not args.offline:
        try:
            ci_body, _ = http_request(BASE_URL + "countryInfo.txt")
            ci_path.write_bytes(ci_body)
            rm_body, _ = http_request(BASE_URL + "readme.txt")
            rm_path.write_bytes(rm_body)
        except Exception as e:  # 元信息取不到属硬失败：无国家清单无法逐国回源。
            print(f"[fetch-world] 元信息回源失败：{e}", file=sys.stderr)
            return 2
    if not ci_path.is_file() or not rm_path.is_file():
        print("[fetch-world] 快照缺 countryInfo.txt / readme.txt，禁止空快照兜底",
              file=sys.stderr)
        return 2

    countries = parse_country_info(ci_path.read_text(encoding="utf-8"))
    # 无国别要素单列为 WW-XX；GeoNames 文件名为 no-country.zip。
    countries.append({"cc": NO_COUNTRY_CC, "name": "(no-country)", "capital": "", "geonameId": ""})
    countries = [c for c in countries if c["cc"] not in EXCLUDE_CC]
    if only:
        countries = [c for c in countries if c["cc"] in only]
    if args.limit > 0:
        countries = countries[:args.limit]

    readme_text = rm_path.read_text(encoding="utf-8", errors="replace")
    write_license(stage, readme_text)

    # 2) 逐国下载；失败重试三次后记 _failed.tsv，继续下一国。
    manifest_rows: list[list[str]] = []
    failed: list[dict[str, str]] = []
    done = skipped = 0

    for c in countries:
        cc = c["cc"]
        zip_name = f"{cc if cc != NO_COUNTRY_CC else 'no-country'}.zip"
        dest = stage / zip_name
        url = BASE_URL + zip_name
        last_err = ""
        for attempt in range(1, RETRY_ATTEMPTS + 1):
            try:
                if args.offline:
                    if not dest.is_file():
                        raise OSError("离线分支缺在盘 zip")
                    with zipfile.ZipFile(dest) as zf:
                        if zf.testzip() is not None:
                            raise zipfile.BadZipFile("zip 校验失败")
                else:
                    download_zip(cc, dest)
                break
            except Exception as e:  # 单国失败不崩：记录后重试/继续。
                last_err = f"{type(e).__name__}: {e}"
                if attempt < RETRY_ATTEMPTS:
                    time.sleep(2 * attempt)
        else:
            failed.append({
                "cc": cc, "countryName": c["name"], "attempts": str(RETRY_ATTEMPTS),
                "lastError": last_err.replace("\t", " "),
                "recordedAtISO": iso_now(),
            })
            print(f"[fetch-world] FAIL {cc} {c['name']}（{last_err}）", file=sys.stderr)
            continue

        if dest.is_file():
            manifest_rows.append([
                zip_name, str(dest.stat().st_size), sha256_file(dest), url, iso_now(),
            ])
            done += 1
        else:
            skipped += 1

    # 3) 清单与失败表落盘（幂等：整表重写，不追加脏行）。
    manifest = stage / "MANIFEST.tsv"
    with manifest.open("w", encoding="utf-8", newline="") as f:
        f.write(MANIFEST_HEADER + "\n")
        for row in sorted(manifest_rows):
            f.write("\t".join(row) + "\n")

    failed_path = stage / "_failed.tsv"
    with failed_path.open("w", encoding="utf-8", newline="") as f:
        f.write(FAILED_HEADER + "\n")
        for row in failed:
            f.write("\t".join([row["cc"], row["countryName"], row["attempts"],
                               row["lastError"], row["recordedAtISO"]]) + "\n")

    print(f"[fetch-world] 快照目录：{stage.relative_to(ROOT)}")
    print(f"[fetch-world] 就位 zip {done} 个；失败 {len(failed)} 个；跳过 {skipped} 个")
    if failed:
        print("[fetch-world] 失败国：" + ", ".join(r["cc"] for r in failed))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
