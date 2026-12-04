#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""名琴/名鼎公版底本快照抓取器（20261204 轮，纯标准库、幂等、不写 git）。

为什么:
  上一轮本地扫描 0 命中：琴操、乐府杂录、西京杂记、世说新语、考古图、
  博古图、金石录、西清古鉴、钟鼎款识九种公版古籍本地一册未收。本器只做
  「拓底本」：把可合法访问的公版全文快照落 ``data_scripts/_cache/<书>-20261204/``，
  每册写 SOURCE.txt（源 URL / 抓取时间 / 逐文件 sha256 / 许可说明）；抓不到的
  底本如实登记到 ``_cache/_unreachable-classics-20261204.tsv``（源不可达 +
  URL + 下次条件），不在主表硬凑条目。

口径:
  可合规抓取源：Kanripo GitHub 组织（古籍本身公版，作者逝世逾版权期；
  数字化转录仅作研究核对，不二次分发）。ctext 站点 Cloudflare 验证页明示
  「web scraping 违反服务条款」，本轮不绕过、不抓取，仅在不可达台账登记。
  zh.wikisource.org 本轮连接不可达（000），同样登记。

幂等:
  重跑只补缺：缓存目录内已有同名快照文件则不重抓；SOURCE.txt 每次按现盘
  文件重算 sha256 并覆写。连跑两次产物字节不变。

用法（仓库根）:
  python3 data_scripts/fetch-entity-classics-20261204.py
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

# 可抓取底本：目录名 / Kanripo 仓库 / 书名 / 归域 / 默认分支。
# branch 取各仓库已发布的默认分支；codeload 拉 master。
REACHABLE_BOOKS = [
    {
        "dir": "西京雜記-20261204",
        "repo": "KR3l0001",
        "title": "西京雜記",
        "category": "琴",
        "url": "https://github.com/kanripo/KR3l0001",
    },
    {
        "dir": "世說新語-20261204",
        "repo": "KR3l0002",
        "title": "世說新語",
        "category": "琴",
        "url": "https://github.com/kanripo/KR3l0002",
    },
    {
        "dir": "考古圖-20261204",
        "repo": "KR3h0086",
        "title": "考古圖",
        "category": "鼎",
        "url": "https://github.com/kanripo/KR3h0086",
    },
    {
        "dir": "重修宣和博古圖-20261204",
        "repo": "KR3h0087",
        "title": "重修宣和博古圖",
        "category": "鼎",
        "url": "https://github.com/kanripo/KR3h0087",
    },
    {
        "dir": "西清古鑒-20261204",
        "repo": "KR3h0089",
        "title": "西清古鑒",
        "category": "鼎",
        "url": "https://github.com/kanripo/KR3h0089",
    },
    {
        "dir": "金石錄-20261204",
        "repo": "KR2n0013",
        "title": "金石錄",
        "category": "鼎",
        "url": "https://github.com/kanripo/KR2n0013",
    },
    {
        "dir": "歷代鐘鼎彝器款識法帖-20261204",
        "repo": "KR1j0030",
        "title": "歷代鐘鼎彝器款識法帖",
        "category": "鼎",
        "url": "https://github.com/kanripo/KR1j0030",
    },
]

# 本轮不可达底本：书名 / 归域 / 探测过的 URL / 下次条件。
UNREACHABLE_BOOKS = [
    {
        "title": "琴操",
        "category": "琴",
        "probe_urls": (
            "Kanripo 目录 https://github.com/kanripo/KR-Catalog （无著录条目）; "
            "ctext https://ctext.org/ （Cloudflare 验证页，站点条款禁止抓取，未绕过）; "
            "zh.wikisource.org （本轮连接不可达 000）"
        ),
        "next_condition": "机构订阅 ctext JSON API 后取录；或入本地四库/汉魏丛书电子版；"
                          "或 Kanripo 转录发布对应仓库后按本器 REACHABLE_BOOKS 同口径拉取。",
    },
    {
        "title": "樂府雜錄",
        "category": "琴",
        "probe_urls": (
            "Kanripo 目录 https://github.com/kanripo/KR-Catalog （著录 KR3h0080，"
            "对应 GitHub 仓库尚未发布，ls-remote 返回 Repository not found）; "
            "ctext https://ctext.org/ （Cloudflare 验证页，站点条款禁止抓取，未绕过）; "
            "zh.wikisource.org （本轮连接不可达 000）"
        ),
        "next_condition": "Kanripo KR3h0080 仓库发布后按本器同口径拉取；或机构订阅 ctext "
                          "JSON API；或入本地四部丛刊/四库辑本后逐字核对。",
    },
]


def sha256_bytes(data: bytes) -> str:
    return hashlib.sha256(data).hexdigest()


def fetch_tarball(repo: str) -> bytes:
    url = f"https://codeload.github.com/kanripo/{repo}/tar.gz/refs/heads/master"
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
        blob = fetch_tarball(book["repo"])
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


def write_source_txt(book: dict, fetched_at: str) -> None:
    """按现盘文件重算逐文件 sha256，写 SOURCE.txt。"""
    dest = os.path.join(CACHE_DIR, book["dir"])
    fetched_at = _existing_fetched_at(dest)
    # 排除 SOURCE.txt 自身：自指哈希会让每次写盘都变，破坏字节幂等。
    files = sorted(n for n in os.listdir(dest)
                   if n.endswith(".txt") and n != "SOURCE.txt")
    lines = [
        f"书名：{book['title']}",
        f"归域：{book['category']}类名物",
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
    path = os.path.join(CACHE_DIR, "_unreachable-classics-20261204.tsv")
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
    fetched_at = datetime.now(timezone.utc).isoformat(timespec="seconds")
    ok, fail = 0, 0
    for book in REACHABLE_BOOKS:
        success, note = snapshot_book(book)
        if success:
            write_source_txt(book, fetched_at)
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
