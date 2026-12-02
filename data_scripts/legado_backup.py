#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""可复用备份工具库（A 线数据域）。

定位：数据资产改动前先留一份可追溯、可回读校验的备份。与历史三轮字典备份
（state 只记绝对路径、无哈希、copy2 后不验存在）切割：本库落盘即回读校验，
state 同时记相对路径、字节数、sha256，事后可用 verify_backup 复核备份是否仍在且完好。

只用标准库；编译类命令（gradlew/gradle/javac/kotlinc）与本库无关，全面禁用。
"""
import hashlib
import json
import os
import shutil
import sys
import tempfile
from datetime import datetime
from pathlib import Path

# 仓库根：本文件位于 data_scripts/ 下，上一级即仓库根（与 data_scripts 既有脚本约定一致）。
ROOT = Path(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))

# 运行期状态台账：追加写，不覆盖历史。该目录已被 .gitignore 排除，备份属于运行期产物，不进版本库。
STATE_FILE = ROOT / "data_scripts" / "_cache" / "backup_state.json"


def _hash_file(path: Path):
    """流式计算文件字节数与 sha256，避免大文件整体进内存。返回 (size, hexdigest)。"""
    h = hashlib.sha256()
    size = 0
    with open(path, "rb") as f:
        while True:
            chunk = f.read(1024 * 1024)
            if not chunk:
                break
            h.update(chunk)
            size += len(chunk)
    return size, h.hexdigest()


def _rel(p: Path) -> str:
    """转成相对仓库根的 POSIX 风格路径；在仓库外时允许 ../ 上溯（自测临时目录场景）。"""
    return Path(os.path.relpath(str(p), str(ROOT))).as_posix()


def _safe_tag(tag: str) -> str:
    # tag 只作文件名片段，隔离路径分隔符，防止备份名逃逸到别的目录。
    return tag.replace("/", "-").replace("\\", "-")


def _load_state() -> list:
    """读台账；文件缺失或 JSON 损坏时按空台账处理，不阻断新备份落盘。"""
    if not STATE_FILE.exists():
        return []
    try:
        data = json.loads(STATE_FILE.read_text(encoding="utf-8"))
        return data if isinstance(data, list) else []
    except (OSError, ValueError):
        return []


def _append_state(entry: dict) -> None:
    # 追加语义：读出历史全量 -> 末尾追加 -> 整份写回，历史条目一条不删不改。
    state = _load_state()
    state.append(entry)
    STATE_FILE.parent.mkdir(parents=True, exist_ok=True)
    STATE_FILE.write_text(
        json.dumps(state, ensure_ascii=False, indent=2), encoding="utf-8"
    )


def backup_file(path: Path, tag: str) -> Path:
    """把源文件备份到同目录；落盘后回读校验字节数与 sha256，不一致即抛 RuntimeError。

    备份名规则：{原名}.{YYYYmmddHHMMSS}-{tag}，落在源文件同目录，不新建目录；
    同秒同 tag 命名冲突时依次追加序号 -2、-3 …。
    返回备份文件路径。台账追加一条：source/backup 为相对仓库根路径，另记 bytes、sha256、tag、at。
    """
    src = Path(path)
    if not src.is_file():
        raise FileNotFoundError("源文件不存在或不是文件: %s" % src)

    src_size, src_digest = _hash_file(src)

    ts = datetime.now().strftime("%Y%m%d%H%M%S")
    safe_tag = _safe_tag(tag)
    base = "%s.%s-%s" % (src.name, ts, safe_tag)
    backup = src.parent / base
    seq = 2
    while backup.exists():
        backup = src.parent / ("%s-%d" % (base, seq))
        seq += 1

    with open(src, "rb") as fin, open(backup, "wb") as fout:
        shutil.copyfileobj(fin, fout)

    # 落盘即回读校验：备份的字节数与 sha256 必须与源文件一致；校验失败删掉半成品并抛错，不留假备份。
    bak_size, bak_digest = _hash_file(backup)
    if bak_size != src_size or bak_digest != src_digest:
        backup.unlink(missing_ok=True)
        raise RuntimeError(
            "备份校验失败: %s (bytes=%d/%d, sha256=%s/%s)"
            % (backup, bak_size, src_size, bak_digest, src_digest)
        )

    entry = {
        "source": _rel(src),
        "backup": _rel(backup),
        "bytes": src_size,
        "sha256": src_digest,
        "tag": tag,
        "at": datetime.now().astimezone().isoformat(timespec="seconds"),
    }
    _append_state(entry)
    return backup


def verify_backup(entry: dict) -> bool:
    """按台账条目复核备份是否仍在且完好：重算备份字节数与 sha256，与台账记录比对。

    缺文件、字段缺失、读取出错一律返回 False，不抛异常。核验对象是备份本身，
    不回查源文件当前内容（源文件事后被篡改不影响备份完好性判定）。
    """
    try:
        rel = entry["backup"]
        bak = Path(rel) if os.path.isabs(rel) else ROOT / rel
        if not bak.is_file():
            return False
        size, digest = _hash_file(bak)
        return size == entry["bytes"] and digest == entry["sha256"]
    except (KeyError, OSError, TypeError, ValueError):
        return False


def _selftest() -> int:
    """自测：全程走临时目录与临时台账，不碰仓库真实资产。返回进程退出码。"""
    import random

    global STATE_FILE
    old_state = STATE_FILE
    try:
        with tempfile.TemporaryDirectory() as td:
            td_path = Path(td)
            STATE_FILE = td_path / "backup_state.json"

            src = td_path / "sample.txt"
            payload = random.randbytes(1024)
            src.write_bytes(payload)

            bak1 = backup_file(src, "selftest")
            assert bak1.read_bytes() == payload, "备份内容与源文件不一致"
            print("[selftest] 1KB 临时文件备份落盘: %s" % bak1.name)

            bak2 = backup_file(src, "selftest")
            assert bak2 != bak1 and bak2.is_file(), "同秒同 tag 二次备份未成功"
            print("[selftest] 同秒同 tag 二次备份成功: %s" % bak2.name)

            state = json.loads(STATE_FILE.read_text(encoding="utf-8"))
            entry = state[-2]  # 第一条对应 bak1
            assert entry["backup"] == _rel(bak1), "台账 backup 路径与实际备份不符"

            src.write_bytes(random.randbytes(1024))  # 篡改源文件
            assert verify_backup(entry) is True, "源文件被篡改后备份应仍判为完好"
            print("[selftest] 篡改源文件后备份核验仍为 True: OK")

            bak1.unlink()
            assert verify_backup(entry) is False, "备份删除后核验应返回 False"
            print("[selftest] 删除备份后核验返回 False: OK")

            print("ALL GREEN: legado_backup 自测通过")
        return 0
    finally:
        STATE_FILE = old_state


if __name__ == "__main__":
    sys.exit(_selftest())
