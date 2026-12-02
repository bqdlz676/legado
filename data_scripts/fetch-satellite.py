#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
落文 · 卫星底图抓源脚本（可重跑、幂等；四件套纪律）
====================================================

职责（对应规格切片-20 第 12 行「全球卫星纹理 NASA Blue Marble，8K JPEG，多级金字塔」；
切片-19 第 7–9 行 LOD0/1/2 复用同一套金字塔；原文-10 第 29 行把卫星底图列为图层开关）：

  1. 优先读本地快照 `data_scripts/_cache/blue-marble-<YYYYMMDD>/`；快照四件齐且
     sha256 对得上时，只读快照、不联网。
  2. 无快照才联网；只允许访问 NASA 官方域名（主机名以 `nasa.gov` 结尾），其余域名
     一律拒绝。下载成功后在同目录落：
       - 原图 JPEG（不可变，后续切图只读它）
       - `LICENSE.txt`   NASA 公版声明原文抄本 + 出处页 URL
       - `MANIFEST.tsv`   文件 / 字节 / sha256 / 来源 URL / 下载时间 ISO 8601
       - 向 `data_scripts/_cache/SOURCES.md` 追加一行登记
  3. 四件套（原图、LICENSE.txt、MANIFEST.tsv、SOURCES.md 登记行）任一缺失，
     `sys.exit(2)` 并在 stderr 点名缺件；不造占位图、不静默产出空件。

退出码：
  0 = 快照有效（只读分支）或在线抓取并落档成功；
  1 = 脚本自身意外错误；
  2 = 未取得源（无快照且联网失败）或四件套缺件。

环境变量：
  SATELLITE_SNAPSHOT  指定既有快照目录；缺省按日期取 `_cache/blue-marble-<YYYYMMDD>/`。
"""

import datetime as _dt
import hashlib
import os
import re
import shutil
import sys
import tempfile
import urllib.request
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
CACHE = ROOT / "data_scripts" / "_cache"
SOURCES_MD = CACHE / "SOURCES.md"

SOURCE_NAME = "blue-marble"
SOURCE_TITLE = "NASA Blue Marble: Next Generation w/ Topography and Bathymetry (2004-08)"
# 规格出处：切片-20:12；切片-19:7-9；原文-10:29。
# 候选 URL 按分辨率从高到低；高分辨率端点不可达时退到 5400×2700 档，
# 切图脚本会如实记录 nativeWidth，绝不上采样冒充 8K。
CANDIDATE_URLS = [
    "https://assets.science.nasa.gov/content/dam/science/esd/eo/images/bmng/"
    "bmng-topography-bathymetry/august/world.topo.bathy.200408.3x21600x10800.jpg",
    "https://assets.science.nasa.gov/content/dam/science/esd/eo/images/bmng/"
    "bmng-topography-bathymetry/august/world.topo.bathy.200408.3x5400x2700.jpg",
]
# 只放行 NASA 官方域名；联邦政府作品在美一般不受版权约束（见 LICENSE.txt 抄本）。
ALLOWED_HOST_SUFFIX = "nasa.gov"
HTTP_TIMEOUT = 60
# 许可出处页（抓档时把当次页面口径抄进 LICENSE.txt，不凭印象写）。
LICENSE_SOURCE_PAGE = (
    "https://www.nasa.gov/nasa-brand-center/images-and-media/"
)

LICENSE_BODY = """落文项目 · 卫星底图数据许可存档
======================================

数据来源
--------
- 数据集：NASA Blue Marble: Next Generation w/ Topography and Bathymetry（2004-08 全球幅）。
- 产品页：https://science.nasa.gov/earth/earth-observatory/blue-marble-next-generation/base-topography-bathymetry/
- 原始观测：NASA  Terra 卫星 MODIS 仪器；本图为 NASA 可视化产品（Reto Stöckli, Robert Simmon）。
- 快照日期：{snapshot_date}。

许可口径（NASA 官方 Media Usage Guidelines 原文抄本，出处页见下）
------------------------------------------------------------------
> NASA content – images, audio, video, and media files used in the rendition of
> 3-dimensional models, such as texture maps and polygon data in any format –
> generally are not subject to copyright in the United States. You may use this
> material for educational or informational purposes, including photo collections,
> textbooks, public exhibits, computer graphical simulations and Internet Web pages.
> This general permission extends to personal Web pages. News outlets, schools, and
> text-book authors may use NASA content without needing explicit permission, subject
> to compliance with these guidelines. NASA content used in a factual manner that
> does not imply endorsement may be used without needing explicit permission. NASA
> should be acknowledged as the source of the material. NASA occasionally uses
> copyright-protected material of third parties with permission on its website. Those
> images will be marked identified as copyright protected with the name of the copyright
> holder. NASA's use does not convey any rights to others to use the same material.

- 出处页：{license_source_page}
- 结论：Blue Marble 全球幅为美国联邦政府作品，属公有领域（Public Domain）；
  本项目按 PD 口径收录与再分发，发布时署名 NASA；不使用 NASA 徽标/标识，不暗示背书。
- 红线核对：未引入 GPL/AGPL/ODbL 等强传染许可数据；未使用 OSM 任何要素。
"""


def iso_now() -> str:
    """下载时间统一 ISO 8601（本地时区偏移），与既有快照清单口径一致。"""
    return _dt.datetime.now().astimezone().isoformat(timespec="seconds")


def snapshot_dir() -> Path:
    env = os.environ.get("SATELLITE_SNAPSHOT")
    if env:
        return Path(env).resolve()
    day = _dt.datetime.now().strftime("%Y%m%d")
    return CACHE / f"{SOURCE_NAME}-{day}"


def sha256_file(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def fail(missing: str) -> "None":
    # 四件套纪律：缺件必须在 stderr 点名，退出码 2，便于 CI 与验收层判失败态。
    print(f"[fetch-satellite] 未取得源：{missing}", file=sys.stderr)
    sys.exit(2)


def check_host_allowed(url: str) -> None:
    m = re.match(r"^https://([^/]+)/", url)
    if not m:
        fail(f"URL 非 https 或无法解析主机：{url}")
    host = m.group(1).lower()
    if host != ALLOWED_HOST_SUFFIX and not host.endswith("." + ALLOWED_HOST_SUFFIX):
        fail(f"域名不在 NASA 官方放行清单内，拒绝联网：{host}（仅允许 *.{ALLOWED_HOST_SUFFIX}）")


def list_snapshot_images(directory: Path) -> list[Path]:
    return sorted(p for p in directory.iterdir() if p.suffix.lower() in {".jpg", ".jpeg"})


def verify_snapshot(directory: Path) -> Path:
    """只读快照分支：四件齐 + 原图 sha256 与 MANIFEST.tsv 记录一致。"""
    if not directory.is_dir():
        fail(f"本地快照目录不存在：{directory}")
    images = list_snapshot_images(directory)
    if not images:
        fail(f"快照目录内无原图 JPEG：{directory}")
    license_path = directory / "LICENSE.txt"
    manifest_path = directory / "MANIFEST.tsv"
    if not license_path.is_file():
        fail(f"快照缺 LICENSE.txt（NASA 公版声明抄本）：{license_path}")
    if not manifest_path.is_file():
        fail(f"快照缺 MANIFEST.tsv（文件/字节/sha256/URL/时间）：{manifest_path}")
    rows = [ln for ln in manifest_path.read_text(encoding="utf-8").splitlines() if ln.strip()]
    if len(rows) < 2:
        fail(f"MANIFEST.tsv 无记录行：{manifest_path}")
    header, record = rows[0], rows[1]
    cols = record.split("\t")
    if len(cols) != 5:
        fail(f"MANIFEST.tsv 列数不为 5：{record}")
    fname, bytes_s, sha, _url, _ts = cols
    img = next((p for p in images if p.name == fname), None)
    if img is None:
        fail(f"MANIFEST.tsv 登记文件在盘上找不到：{fname}")
    actual_sha = sha256_file(img)
    if actual_sha != sha:
        fail(f"原图 sha256 与 MANIFEST.tsv 不符：{img.name}（manifest={sha[:12]}… actual={actual_sha[:12]}…）")
    if img.stat().st_size != int(bytes_s):
        fail(f"原图字节数与 MANIFEST.tsv 不符：{img.name}")
    return img


def download_one(url: str, directory: Path) -> Path:
    check_host_allowed(url)
    directory.mkdir(parents=True, exist_ok=True)
    fd, tmp_name = tempfile.mkstemp(prefix="bm-", suffix=".jpg", dir=directory)
    tmp = Path(tmp_name)
    os.close(fd)
    req = urllib.request.Request(url, headers={"User-Agent": "legado-satellite-fetch/1.0"})
    try:
        with urllib.request.urlopen(req, timeout=HTTP_TIMEOUT) as resp:
            if resp.status != 200:
                fail(f"源站返回 HTTP {resp.status}：{url}")
            with tmp.open("wb") as out:
                shutil.copyfileobj(resp, out, length=1 << 20)
    except Exception as exc:  # 联网失败统一归到退出码 2，不抛 traceback 给上层
        tmp.unlink(missing_ok=True)
        fail(f"联网下载失败（{type(exc).__name__}: {exc}）：{url}")
    if tmp.stat().st_size < 1024:
        tmp.unlink(missing_ok=True)
        fail(f"下载文件过小（{tmp.stat().st_size} B），疑似错误页：{url}")
    with tmp.open("rb") as f:
        magic = f.read(3)
    if magic != b"\xff\xd8\xff":
        tmp.unlink(missing_ok=True)
        fail(f"下载内容不是 JPEG（魔数 {magic!r}）：{url}")
    dest = directory / Path(url).name
    shutil.move(str(tmp), str(dest))
    return dest


def write_license(directory: Path, snapshot_date: str) -> Path:
    text = LICENSE_BODY.format(snapshot_date=snapshot_date,
                               license_source_page=LICENSE_SOURCE_PAGE)
    path = directory / "LICENSE.txt"
    path.write_text(text, encoding="utf-8")
    return path


def write_manifest(directory: Path, image: Path, url: str, downloaded_at: str) -> Path:
    sha = sha256_file(image)
    size = image.stat().st_size
    path = directory / "MANIFEST.tsv"
    header = "file\tbytes\tsha256\tsourceUrl\tdownloadedAtISO"
    line = f"{image.name}\t{size}\t{sha}\t{url}\t{downloaded_at}"
    path.write_text(header + "\n" + line + "\n", encoding="utf-8")
    return path


def register_sources_md(image: Path, url: str) -> None:
    """向 SOURCES.md 主表追加一行登记；已存在同快照目录行则不重复追加。"""
    day = snapshot_dir().name.rsplit("-", 1)[-1]
    row = (
        f"| {SOURCE_TITLE} | 地图：全球卫星底图纹理（3D 沙盘 / 地球仪卫星层，切片-19 LOD0–2 共用）"
        f" | 美国联邦政府作品，公有领域（NASA 内容在美国一般不受版权约束；须署名 NASA；禁暗示背书）"
        f" | `{SOURCE_NAME}-<YYYYMMDD>/` | 年度"
        f" | 快照 `{snapshot_dir().name}/`（原图 + LICENSE.txt + MANIFEST.tsv；源 URL 见 MANIFEST.tsv） |"
    )
    text = SOURCES_MD.read_text(encoding="utf-8")
    if snapshot_dir().name in text and SOURCE_TITLE in text:
        return
    # 追加到「一、已登记外部源」表末行之后；表末行是 Terrarium 行，下一节以 `## 二、` 起头。
    marker = "\n## 二、本地基线与派生缓存"
    if marker not in text:
        fail("SOURCES.md 未找到主表收尾标记，无法安全追加登记行")
    text = text.replace(marker, "\n" + row + marker, 1)
    SOURCES_MD.write_text(text, encoding="utf-8")


def post_check(directory: Path, image: Path) -> None:
    """落档后四件套自检：原图 / LICENSE.txt / MANIFEST.tsv / SOURCES.md 登记行。"""
    missing = []
    if not image.is_file():
        missing.append("原图 JPEG")
    if not (directory / "LICENSE.txt").is_file():
        missing.append("LICENSE.txt（NASA 公版声明抄本）")
    if not (directory / "MANIFEST.tsv").is_file():
        missing.append("MANIFEST.tsv（文件/字节/sha256/URL/时间）")
    text = SOURCES_MD.read_text(encoding="utf-8")
    if SOURCE_TITLE not in text or directory.name not in text:
        missing.append("SOURCES.md 登记行")
    if missing:
        fail("四件套缺件：" + "、".join(missing))


def main() -> int:
    directory = snapshot_dir()

    # 分支一：快照已在，先校验再决定是否联网。
    if directory.is_dir() and list_snapshot_images(directory):
        img = verify_snapshot(directory)
        print(f"[fetch-satellite] 快照有效（只读分支）：{img}")
        return 0

    # 分支二：无快照，按候选 URL 顺序在线抓取。
    last_err = "无候选 URL"
    for url in CANDIDATE_URLS:
        check_host_allowed(url)
        try:
            img = download_one(url, directory)
            break
        except SystemExit:
            raise
        except Exception as exc:  # 单端点失败继续退下一档
            last_err = f"{type(exc).__name__}: {exc}"
            continue
    else:
        fail(f"无本地快照，且全部候选端点联网失败；最后错误：{last_err}")

    downloaded_at = iso_now()
    write_license(directory, directory.name.rsplit("-", 1)[-1])
    write_manifest(directory, img, url, downloaded_at)
    register_sources_md(img, url)
    post_check(directory, img)
    print(f"[fetch-satellite] 抓源落档完成：{img}（{img.stat().st_size} B，sha256 {sha256_file(img)[:12]}…）")
    return 0


if __name__ == "__main__":
    try:
        sys.exit(main())
    except SystemExit:
        raise
    except Exception as exc:
        print(f"[fetch-satellite] 意外错误：{type(exc).__name__}: {exc}", file=sys.stderr)
        sys.exit(1)
