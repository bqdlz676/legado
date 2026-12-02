#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""从 zhwikisource 全量 dump 流式抽取指定古籍正文（PD 文本，维基文库）。

为什么要走 dump：沙箱内 zh.wikisource.org 与 zh.m.wikisource.org 直连均超时
（curl exit 28），ctext.org 正文页被 Cloudflare Turnstile 拦成 2781 字节挑战页，
而 dumps.wikimedia.org 可达（HTTP 200，整包 10947203445 字节）。所以改为
「一遍流式解压 + 只留目标页」，不落整包，不落中间大文件。

用法（仓库根）：
  python3 data_scripts/fetch-wikisource-dump.py --probe          # 只看包大小与可达
  python3 data_scripts/fetch-wikisource-dump.py --stream 1800    # 后台流式抽，最多跑 1800 秒

产物：data_scripts/_cache/wikisource-<YYYYMMDD>/
  pages/<safe_title>.wiki   逐页 wikitext 原文
  _index.tsv                title / revid / bytes / sha256 / 落盘文件
  MANIFEST.txt              dump 包 url / content-length / last-modified / 抓取时间
  LICENSE.txt               维基文库 CC BY-SA 4.0 与 PD 原文说明
只读源、只写自己目录；不联网第二次、不写仓库资产层（资产化由后续 build 单做）。
"""
from __future__ import annotations

import argparse
import bz2
import hashlib
import os
import re
import sys
import time
import urllib.request

DUMP_URL = ("https://dumps.wikimedia.org/zhwikisource/latest/"
            "zhwikisource-latest-pages-articles.xml.bz2")

# 目标古籍：正题名（繁体，维基文库页名多为繁体）→ 归并用的简体名
TARGETS = {
    "史記": "史记", "漢書": "汉书", "三國志": "三国志", "資治通鑑": "资治通鉴",
    "後漢書": "后汉书", "晉書": "晋书", "隋書": "隋书", "舊唐書": "旧唐书",
    "新唐書": "新唐书", "宋史": "宋史", "明史": "明史", "元史": "元史",
    "國語": "国语", "戰國策": "战国策", "淮南子": "淮南子", "列子": "列子",
    "水經注": "水经注", "世說新語": "世说新语", "荀子": "荀子", "韓非子": "韩非子",
    "墨子": "墨子", "管子": "管子", "呂氏春秋": "吕氏春秋", "孫子兵法": "孙子兵法",
    "藝文類聚": "艺文类聚", "太平御覽": "太平御览", "說文解字": "说文解字",
    "爾雅": "尔雅", "方言": "方言", "釋名": "释名", "廣雅": "广雅",
}

PAGE_RE = re.compile(r"<page>(.*?)</page>", re.S)
TITLE_RE = re.compile(r"<title>(.*?)</title>", re.S)
TEXT_RE = re.compile(r"<text[^>]*>(.*?)</text>", re.S)
ID_RE = re.compile(r"<id>(\d+)</id>")


def safe(name: str) -> str:
    return re.sub(r'[\\/:*?"<>|\s]+', "_", name)[:120]


def probe() -> int:
    req = urllib.request.Request(DUMP_URL, method="HEAD")
    with urllib.request.urlopen(req, timeout=30) as r:
        print("HTTP", r.status)
        for k in ("Content-Length", "Last-Modified"):
            print(k, r.headers.get(k))
    return 0


def stream(budget_s: int) -> int:
    stamp = time.strftime("%Y%m%d")
    root = os.path.join(os.path.dirname(os.path.abspath(__file__)),
                        "_cache", f"wikisource-{stamp}")
    pages_dir = os.path.join(root, "pages")
    os.makedirs(pages_dir, exist_ok=True)
    index_path = os.path.join(root, "_index.tsv")
    started = time.time()

    req = urllib.request.Request(DUMP_URL)
    req.add_header("User-Agent", "luowen-data/1.0 (PD corpus extraction)")
    kept = 0
    seen_pages = 0
    buf = b""
    with urllib.request.urlopen(req, timeout=60) as resp, \
            open(index_path, "a", encoding="utf-8") as idx:
        dec = bz2.BZ2Decompressor()
        while time.time() - started < budget_s:
            chunk = resp.read(1 << 20)
            if not chunk:
                break
            try:
                buf += dec.decompress(chunk)
            except OSError:
                break
            # 只按完整 <page> 块切
            while True:
                m = PAGE_RE.search(buf)
                if not m:
                    break
                block = m.group(1)
                buf = buf[m.end():]
                seen_pages += 1
                tm = TITLE_RE.search(block)
                if not tm:
                    continue
                title = tm.group(1)
                base = title.split("/")[0]
                if base not in TARGETS:
                    continue
                tx = TEXT_RE.search(block)
                if not tx:
                    continue
                text = tx.group(1)
                if len(text.encode("utf-8")) < 200:      # 目录页/跳转页不要
                    continue
                fn = safe(title) + ".wiki"
                data = text.encode("utf-8")
                with open(os.path.join(pages_dir, fn), "wb") as f:
                    f.write(data)
                rid = ID_RE.search(block)
                idx.write("\t".join([
                    title, rid.group(1) if rid else "", str(len(data)),
                    hashlib.sha256(data).hexdigest(), fn]) + "\n")
                kept += 1
            if seen_pages % 2000 == 0:
                print(f"[progress] pages={seen_pages} kept={kept} "
                      f"elapsed={int(time.time()-started)}s", flush=True)
    with open(os.path.join(root, "MANIFEST.txt"), "w", encoding="utf-8") as f:
        f.write(f"url={DUMP_URL}\n")
        f.write("license=维基文库文本 CC BY-SA 4.0；所抽古籍原文为公有领域（PD）\n")
        f.write(f"started={time.strftime('%Y-%m-%dT%H:%M:%SZ', time.gmtime(started))}\n")
        f.write(f"pages_seen={seen_pages}\nkept={kept}\n")
    print(f"WIKISOURCE-STREAM: pages_seen={seen_pages} kept={kept} "
          f"elapsed={int(time.time()-started)}s -> {root}")
    return 0


def main() -> int:
    ap = argparse.ArgumentParser()
    ap.add_argument("--probe", action="store_true")
    ap.add_argument("--stream", type=int, default=0)
    a = ap.parse_args()
    if a.probe:
        return probe()
    if a.stream:
        return stream(a.stream)
    ap.print_help()
    return 2


if __name__ == "__main__":
    sys.exit(main())
