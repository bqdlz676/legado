#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""寺观楼阁地理公版底本快照抓取器（20261205 轮，纯标准库、幂等、不写 git）。

为什么:
  本轮攻 temple（佛寺/古刹）、taoist_temple（宫观）、tower（台/楼/阁）三类
  名物里「有专名无出处」的部分。需要地理/寺观公版底本回锚：洛阳伽蓝记、
  天台山记、舆地纪胜、方舆胜览、大明一统志、大清一统志。本器只做「拓底本」：
  可合规访问的公版全文快照落 ``data_scripts/_cache/<书>-20261205/``，每册写
  SOURCE.txt（源 URL / 抓取时间 / 逐文件 sha256 / 许可说明）；抓不到的底本
  如实登记到 ``_cache/_unreachable-geography-20261205.tsv``（源不可达 +
  URL + 下次条件），不在主表硬凑条目。

口径:
  可合规抓取源：Kanripo GitHub 组织（古籍本身公版，作者逝世逾版权期；
  数字化转录仅作研究核对，不二次分发）。ctext 站点 Cloudflare 验证页明示
  「web scraping 违反服务条款」，本轮不绕过、不抓取；zh.wikisource.org
  本轮连接不可达（000），同样登记为源不可达。

幂等:
  重跑只补缺：缓存目录内已有同名快照文件则不重抓；SOURCE.txt 按现盘文件
  重算 sha256 并覆写，时间戳复用首跑记录。连跑两次产物字节不变。

用法（仓库根）:
  python3 data_scripts/fetch-entity-geography-20261205.py
"""
from __future__ import annotations

import hashlib
import io
import os
import sys
import tarfile
import urllib.request
from datetime import datetime, timezone

REPO_ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_DIR = os.path.join(REPO_ROOT, "data_scripts", "_cache")

# 可抓取底本：目录名 / Kanripo 仓库 / 书名 / 归域 / 分支 / 源 URL。
REACHABLE_BOOKS = [
    {
        "dir": "洛陽伽藍記-20261205",
        "repo": "KR2k0090",
        "branch": "WYG",
        "title": "洛陽伽藍記",
        "category": "寺观",
        "url": "https://github.com/kanripo/KR2k0090",
    },
    {
        "dir": "方輿勝覽-20261205",
        "repo": "KR2k0007",
        "branch": "WYG",
        "title": "方輿勝覽",
        "category": "寺观楼阁",
        "url": "https://github.com/kanripo/KR2k0007",
    },
    {
        "dir": "明一統志-20261205",
        "repo": "KR2k0008",
        "branch": "WYG",
        "title": "明一統志",
        "category": "寺观楼阁",
        "url": "https://github.com/kanripo/KR2k0008",
    },
    {
        "dir": "大清一統志-20261205",
        "repo": "KR2k0009",
        "branch": "SBCK",
        "title": "大清一統志",
        "category": "寺观楼阁",
        "url": "https://github.com/kanripo/KR2k0009",
    },
]

# 本轮不可达底本：书名 / 归域 / 探测 URL / 下次条件。
UNREACHABLE_BOOKS = [
    {
        "title": "輿地紀勝",
        "category": "寺观楼阁",
        "probe_urls": (
            "Kanripo 目录 https://github.com/kanripo/KR-Catalog （无著录条目）; "
            "ctext https://ctext.org/ （Cloudflare 验证页，站点条款禁止抓取，未绕过）; "
            "zh.wikisource.org （本轮连接不可达 000）"
        ),
        "next_condition": "机构订阅 ctext JSON API 后取录；或入库本地四部丛刊/四库辑本；"
                          "或 Kanripo 转录发布对应仓库后按本器同口径拉取。",
    },
    {
        "title": "天台山記",
        "category": "寺观楼阁",
        "probe_urls": (
            "Kanripo 目录 https://github.com/kanripo/KR-Catalog （无著录条目）; "
            "ctext https://ctext.org/ （Cloudflare 验证页，站点条款禁止抓取，未绕过）; "
            "zh.wikisource.org （本轮连接不可达 000）"
        ),
        "next_condition": "机构订阅 ctext JSON API 后取录；或入库本地道藏/方志辑本；"
                          "或 Kanripo 转录发布后按本器同口径拉取。",
    },
]


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def fetch_tarball(repo: str, branch: str) -> bytes:
    url = f"https://codeload.github.com/kanripo/{repo}/tar.gz/refs/heads/{branch}"
    req = urllib.request.Request(url, headers={"User-Agent": "legado-research-cache/1.0"})
    with urllib.request.urlopen(req, timeout=30) as resp:
        return resp.read()


def snapshot_book(book: dict) -> tuple[bool, str]:
    """拉取一册底本到缓存目录。返回 (是否成功, 说明)。"""
    dest = os.path.join(CACHE_DIR, book["dir"])
    os.makedirs(dest, exist_ok=True)
    existing = [n for n in os.listdir(dest) if n.endswith(".txt")]
    if existing:
        return True, "快照已存在，未重抓（幂等补缺）"
    try:
        blob = fetch_tarball(book["repo"], book["branch"])
    except Exception as exc:  # 网络层失败如实登记，不抛断后续册
        return False, f"抓取异常：{type(exc).__name__}: {exc}"
    members: dict[str, bytes] = {}
    with tarfile.open(fileobj=io.BytesIO(blob), mode="r:gz") as tf:
        for member in tf.getmembers():
            if not member.isfile():
                continue
            base = os.path.basename(member.name)
            if base.endswith(".txt") or base == "Readme.org":
                fobj = tf.extractfile(member)
                if fobj is not None:
                    members[base] = fobj.read()
    if not members:
        return False, "压缩包内未检到正文 txt"
    for name, data in members.items():
        with open(os.path.join(dest, name), "wb") as f:
            f.write(data)
    return True, f"落盘 {len(members)} 个文件"


def _existing_fetched_at(dest: str) -> str:
    """重跑时复用首跑时间戳，保证 SOURCE.txt 字节幂等。"""
    prev = os.path.join(dest, "SOURCE.txt")
    if os.path.isfile(prev):
        for line in open(prev, encoding="utf-8"):
            if line.startswith("抓取时间（UTC）："):
                return line.split("：", 1)[1].strip()
    return datetime.now(timezone.utc).isoformat(timespec="seconds")


def write_source_txt(book: dict) -> None:
    """按现盘文件重算逐文件 sha256，写 SOURCE.txt。"""
    dest = os.path.join(CACHE_DIR, book["dir"])
    fetched_at = _existing_fetched_at(dest)
    # 排除 SOURCE.txt 自身：自指哈希会让每次写盘都变，破坏字节幂等。
    files = sorted(n for n in os.listdir(dest)
                   if n.endswith(".txt") and n != "SOURCE.txt")
    lines = [
        f"书名：{book['title']}",
        f"归域：{book['category']}名物",
        f"源仓库：{book['url']}",
        f"抓取时间（UTC）：{fetched_at}",
        "许可说明：所收古籍作者逝世逾版权期，文本属公有领域；Kanripo 数字化转录"
        "（含标点/校记）仅作本轮研究核对，不二次分发。仓库未随附独立 LICENSE 文件，"
        "转录层条款以 Kanripo 官网公开声明为准。",
        "底本版本：以各 txt 卷首 `#+PROPERTY: BASEEDITION` 标注为准"
        "（SBCK 四部丛刊 / WYG 四库全书本）。",
        "",
        "逐文件 sha256：",
    ]
    digest = hashlib.sha256()
    for name in files:
        path = os.path.join(dest, name)
        with open(path, "rb") as f:
            data = f.read()
        digest.update(name.encode("utf-8"))
        digest.update(data)
        lines.append(f"  {name}  sha256={sha256_bytes(data)}  bytes={len(data)}")
    lines.append("")
    lines.append(f"快照聚合 sha256（文件名+字节流顺序拼接）：{digest.hexdigest()}")
    with open(os.path.join(dest, "SOURCE.txt"), "w", encoding="utf-8") as f:
        f.write("\n".join(lines) + "\n")


def write_unreachable_manifest() -> str:
    path = os.path.join(CACHE_DIR, "_unreachable-geography-20261205.tsv")
    header = "title\tcategory\tstatus\tprobeUrls\tnextCondition"
    rows = [header]
    for b in UNREACHABLE_BOOKS:
        rows.append("\t".join([
            b["title"], b["category"], "源不可达",
            b["probe_urls"], b["next_condition"],
        ]))
    with open(path, "w", encoding="utf-8") as f:
        f.write("\n".join(rows) + "\n")
    return path


def main() -> int:
    os.makedirs(CACHE_DIR, exist_ok=True)
    ok, fail = 0, 0
    for book in REACHABLE_BOOKS:
        success, note = snapshot_book(book)
        if success:
            write_source_txt(book)
            ok += 1
            print(f"[OK] {book['title']}（{book['category']}）：{note}")
        else:
            fail += 1
            print(f"[FAIL] {book['title']}（{book['category']}）：{note}")
    manifest = write_unreachable_manifest()
    print(f"不可达台账：{manifest}（{len(UNREACHABLE_BOOKS)} 种）")
    print(f"本轮可达底本 {ok} 册，抓取失败 {fail} 册。")
    return 0 if fail == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
