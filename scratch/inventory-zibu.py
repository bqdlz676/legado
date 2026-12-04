#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""干跑盘点：从 dz-sparse git 对象树取三类书目，解码体检并 dump 文首/文末行供题署复核。只读，不写 books/。"""
import hashlib
import os
import subprocess
import sys

REPO = "/home/user/Doubao/chats/38454122521460994/legado"
CACHE = os.path.join(REPO, "data_scripts", "_cache", "dz-sparse")
BOOKS = os.path.join(REPO, "app", "src", "main", "assets", "books")
DIRS = ["子藏/农家", "子藏/法家", "子藏/诸子"]


def git(*args):
    return subprocess.run(["git", "-C", CACHE, *args], capture_output=True, check=True).stdout


def blob(path):
    return git("cat-file", "blob", "HEAD:" + path)


def tree_entries(prefix):
    out = git("ls-tree", "HEAD", prefix.rstrip("/") + "/").decode("utf-8")
    rows = []
    for ln in out.splitlines():
        meta, path = ln.split("\t", 1)
        _, _, sha = meta.split()
        rows.append((sha, path))
    return rows


def main():
    existing = {n for n in os.listdir(BOOKS) if n.endswith(".txt")}
    for d in DIRS:
        print("==== %s ====" % d)
        for sha, path in tree_entries(d):
            name = os.path.basename(path)
            raw = blob(path)
            # git 对象 id = sha1("blob <size>\0<content>")，须用 hash-object 复算，不能对裸内容 sha1sum。
            h = subprocess.run(["git", "-C", CACHE, "hash-object", "-t", "blob", "--stdin"],
                               input=raw, capture_output=True, check=True).stdout.decode().strip()
            assert h == sha, "sha1 mismatch %s: tree %s / blob %s" % (path, sha, h)
            try:
                text = raw.decode("utf-8")
                dec = "utf8-ok"
            except UnicodeDecodeError as e:
                text = raw.decode("utf-8", errors="replace")
                dec = "DECODE-ERR:%s" % e
            lines = [ln.rstrip() for ln in text.splitlines()]
            nonempty = [ln for ln in lines if ln.strip()]
            head = [ln.strip() for ln in nonempty[:3]]
            tail = nonempty[-1].strip() if nonempty else ""
            chars = sum(1 for c in text if not c.isspace())
            dup = "EXISTING-DISK" if name in existing else ""
            print("%s | %s | bytes=%d chars=%d lines=%d %s %s" % (
                name, sha[:12], len(raw), chars, len(nonempty), dec, dup))
            for h in head:
                print("    H| " + h[:60])
            print("    T| " + tail[:60])


if __name__ == "__main__":
    main()
