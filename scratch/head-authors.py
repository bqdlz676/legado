#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""抽查四库本前 15 行内的作者/撰署行，供人工核定 AUTHOR 表。只读。"""
import os
import subprocess

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
CACHE = os.path.join(REPO, "data_scripts", "_cache", "dz-sparse")
TARGETS = [
    "子藏/农家/农政全书.txt", "子藏/农家/农桑辑要.txt", "子藏/农家/救荒本草.txt",
    "子藏/农家/泰西水法.txt", "子藏/农家/王氏农书.txt", "子藏/农家/野菜博录.txt",
    "子藏/农家/钦定授时通考.txt", "子藏/法家/疑狱集.txt", "子藏/法家/管子.txt",
    "子藏/法家/管子补注.txt", "子藏/法家/邓子.txt", "子藏/诸子/习学记言.txt",
    "子藏/诸子/傅子.txt", "子藏/诸子/公孙龙子.txt", "子藏/诸子/刘子.txt",
    "子藏/诸子/吕氏春秋.txt", "子藏/诸子/尹文子.txt", "子藏/诸子/昭德新编.txt",
    "子藏/诸子/本语.txt", "子藏/诸子/金楼子.txt", "子藏/诸子/颜氏家训.txt",
    "子藏/诸子/鬻子.txt", "子藏/诸子/鹖冠子.txt", "子藏/诸子/论衡校释.txt",
    "子藏/诸子/潜书.txt", "子藏/诸子/杨子法言.txt", "子藏/诸子/渔樵问对.txt",
    "子藏/诸子/止学.txt", "子藏/诸子/长短经.txt", "子藏/诸子/亢仓子.txt",
    "子藏/诸子/墨子.txt", "子藏/诸子/申子.txt", "子藏/诸子/鬼谷子.txt",
]
for path in TARGETS:
    raw = subprocess.run(["git", "-C", CACHE, "cat-file", "blob", "HEAD:" + path],
                          capture_output=True, check=True).stdout.decode("utf-8", "replace")
    lines = [ln.strip() for ln in raw.splitlines() if ln.strip()][:15]
    print("==== " + os.path.basename(path))
    for ln in lines:
        if any(k in ln for k in ("撰", "著", "注", "辑", "编", "敕", "臣")):
            print("  * " + ln[:90])
