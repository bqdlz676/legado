#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""字典域第五轮：佛经音义与宋辽字书公版底本快照抓取器（20261205 轮）。

为什么:
  前四轮已回源康熙字典 v3f / 说文段注 / 玉篇 / 广韵 / 尔雅 / Unihan /
  char_means 书证层；ExtB 生僻字仍余 5,005 条待考。本轮补拉前四轮未试的
  五类公版底本：慧琳《一切经音义》、玄应《一切经音义》、《龙龛手镜》、
  《类篇》、《集韵》。本器只做「拓底本」：把可合法访问的全文快照落
  ``data_scripts/_cache/<书>-20261205/``，每册写 SOURCE.txt（源 URL /
  抓取时间 / 逐文件 sha256 / 许可说明）；抓不到的底本如实登记到
  ``_cache/_unreachable-dict-classics-20261205.tsv``，不在主表硬凑条目。

口径:
  可合规抓取源：Kanripo GitHub 组织（古籍作者逝世逾版权期，文本属公有领域；
  数字化转录仅作本轮研究核对，不二次分发）。ctext 站点条款禁止抓取，本轮不
  绕过；zh.wikisource.org 连接不可达，同样登记。

幂等:
  重跑只补缺：缓存目录内已有同名快照文件则不重抓；SOURCE.txt 每次按现盘
  文件重算 sha256 并覆写。连跑两次产物字节不变。

用法（仓库根）:
  python3 data_scripts/fetch-dict-classics-20261205.py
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

# 可抓取底本：目录名 / Kanripo 仓库 / 书名 / 源仓库 URL。
REACHABLE_BOOKS = [
    {
        "dir": "慧琳一切經音義-20261205",
        "repo": "KR6s0013",
        "title": "一切經音義（唐·慧琳）",
        "url": "https://github.com/kanripo/KR6s0013",
    },
    {
        "dir": "玄應一切經音義-20261205",
        "repo": "KR6s0010",
        "title": "一切經音義（唐·玄應）",
        "url": "https://github.com/kanripo/KR6s0010",
    },
    {
        "dir": "龍龕手鑑-20261205",
        "repo": "KR1j0036",
        "title": "龍龕手鑑（遼·釋行均）",
        "url": "https://github.com/kanripo/KR1j0036",
    },
    {
        "dir": "類篇-20261205",
        "repo": "KR1j0029",
        "title": "類篇（宋·司馬光等）",
        "url": "https://github.com/kanripo/KR1j0029",
    },
    {
        "dir": "集韻-20261205",
        "repo": "KR1j0057",
        "title": "集韻（宋·丁度等）",
        "url": "https://github.com/kanripo/KR1j0057",
    },
]

# 本轮未试 / 不可达底本登记：书名 / 探测过的 URL / 下次条件。
UNREACHABLE_BOOKS = [
    {
        "title": "希麟《續一切經音義》",
        "probe_urls": "Kanripo KR6s0014（本轮未拉，留作下一轮音义补源）",
        "next_condition": "下一轮按本器同口径 codeload 拉取复核。",
    },
    {
        "title": "可洪《新集藏經音義隨函錄》",
        "probe_urls": "Kanripo KR6s0015（本轮未拉，留作下一轮音义补源）",
        "next_condition": "下一轮按本器同口径 codeload 拉取复核。",
    },
    {
        "title": "ctext.org 字典/韵书页",
        "probe_urls": "https://ctext.org/ （Cloudflare 验证页，站点条款禁止抓取，未绕过）",
        "next_condition": "机构订阅 JSON API 后取录；或入本地四库/四部丛刊电子版逐字核对。",
    },
    {
        "title": "zh.wikisource.org 古籍页",
        "probe_urls": "https://zh.wikisource.org/ （本轮连接不可达 000）",
        "next_condition": "网络可达后按公版文本条款核对。",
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
            if base.endswith(".txt"):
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
        "归域：字典域（小学/音义底本）",
        f"源仓库：{book['url']}",
        f"抓取时间（UTC）：{fetched_at}",
        "许可说明：所收古籍作者逝世逾版权期，文本属公有领域；Kanripo 数字化转录"
        "（含标点/校记）仅作本轮研究核对，不二次分发。仓库未随附独立 LICENSE 文件，"
        "转录层条款以 Kanripo 官网公开声明为准。",
        "底本版本：以各 txt 卷首 `#+PROPERTY: BASEEDITION` 标注为准"
        "（T 大正藏 / C 中华藏 / SBCK 四部丛刊 / WYG 四库全书本）。",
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
    path = os.path.join(CACHE_DIR, "_unreachable-dict-classics-20261205.tsv")
    header = "title\tstatus\tprobeUrls\tnextCondition"
    rows = [header]
    for b in UNREACHABLE_BOOKS:
        rows.append("\t".join([
            b["title"], "本轮未试/不可达", b["probe_urls"], b["next_condition"],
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
            print(f"[OK] {book['title']}：{note}")
        else:
            fail += 1
            print(f"[FAIL] {book['title']}：{note}")
    manifest = write_unreachable_manifest()
    print(f"不可达台账：{manifest}（{len(UNREACHABLE_BOOKS)} 种）")
    print(f"本轮可达底本 {ok} 册，抓取失败 {fail} 册。")
    return 0 if fail == 0 else 1


if __name__ == "__main__":
    sys.exit(main())
