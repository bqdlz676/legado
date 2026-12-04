#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""退役分片再平衡（2026-12-04 一次性操作，留痕可复现）。

口径：把旧两片 part-000/001 的原始字节流按顺序拼成 blob，仅在 LF 行边界切成
三片，行内容逐字节不变、只换片归属；不重写表头、不清洗行。旧 part-001 自带的
两行表头（注释 + 列名）随字节流留在原位，读侧（load_retired / _count_tsv_rows）
本来就跳过注释与表头行，不影响解析。

零漂移证明：三片按序拼接的 sha256 必须与旧两片拼接的 sha256 相等。
"""
import hashlib
import os

REPO = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
RET = os.path.join(REPO, "app", "src", "main", "assets", "_unresolved", "_retired")
SHARDS = ["part-000.tsv", "part-001.tsv", "part-002.tsv"]
SIZE_LIMIT = 45 * 1024 * 1024  # 每片 < 45 MB（GitHub 50 MB 推荐上限留余量）


def main() -> int:
    old_names = ["part-000.tsv", "part-001.tsv"]
    blob = b"".join(open(os.path.join(RET, n), "rb").read() for n in old_names)
    old_sha = hashlib.sha256(blob).hexdigest()
    L = len(blob)

    def cut_after(pos: int) -> int:
        i = blob.find(b"\n", pos)
        if i < 0:
            raise SystemExit("找不到行边界")
        return i + 1

    c1 = cut_after(L // 3)
    c2 = cut_after(2 * L // 3)
    segs = [blob[:c1], blob[c1:c2], blob[c2:]]

    for name, seg in zip(SHARDS, segs):
        if len(seg) >= SIZE_LIMIT:
            raise SystemExit(f"{name} {len(seg)} 字节超 45 MB 上限")
        tmp = os.path.join(RET, name + ".tmp")
        with open(tmp, "wb") as f:
            f.write(seg)
        os.replace(tmp, os.path.join(RET, name))

    new_blob = b"".join(open(os.path.join(RET, n), "rb").read() for n in SHARDS)
    new_sha = hashlib.sha256(new_blob).hexdigest()
    print("旧拼接字节:", L, "sha:", old_sha)
    print("新拼接字节:", len(new_blob), "sha:", new_sha)
    print("零漂移:", "PASS" if new_sha == old_sha and len(new_blob) == L else "FAIL")
    for name, seg in zip(SHARDS, segs):
        print(name, "bytes:", len(seg))
    return 0 if new_sha == old_sha else 1


if __name__ == "__main__":
    raise SystemExit(main())
