#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""SEC-KEYSTORE-01 签名密钥与硬编码口令静态核查（落文3.0 总规格 v3 §4.3）。

为什么需要它：旧问题清单 M3 要求仓库内不得含 `.jks`/`.keystore` 与口令明文；
换新 keystore、口令只进 CI Secrets、清历史属用户侧动作（见交接项），本脚本只做可回源的
静态指纹核查，在 push 前把「密钥文件入库 / 口令硬编码」两类红线问题机械拦下来。

扫描口径（限定路径，不做全仓扫描）：
  - 目录白名单：app/、core/、help/（可由 --paths 覆盖）；
  - 文件指纹：后缀 `.jks` / `.keystore`（大小写不敏感）；
  - 内容指纹：storepass/keypass/storePassword/keyPassword/password 等带引号字面量赋值、
    PEM 私钥块、signingConfig 内联口令；占位符（空串、CHANGE_ME、your_xxx、****、
    ${env}、System.getenv）不算命中，避免把文档示例误报成口令。

枚举来源：优先 `git ls-files -- <paths>`（只列受控路径，不碰全树）；git 不可用时
回退到限定目录 os.walk。二进制内容（含 NUL 字节）不做逐行口令扫描，仅按后缀判指纹。

退出码：
  0 = PASS：限定路径内无密钥文件、无口令明文命中；
  1 = FAIL：存在命中，逐条打印 `文件:行: 命中说明`；
  2 = 参数 / 环境错误；
  3 = selftest 断言失败。

用法：
  python3 data_scripts/security-keystore-audit.py [--repo <dir>] [--paths app core help]
  python3 data_scripts/security-keystore-audit.py --selftest
"""

import argparse
import os
import re
import shutil
import subprocess
import sys
import tempfile

# 受控扫描根：默认只盯 app/ core/ help/，不扫 docs/、scratch/、data/ 等历史堆积区。
DEFAULT_PATHS = ("app", "core", "help")

# 密钥文件后缀（文件指纹，与内容无关）。
KEYSTORE_SUFFIXES = (".jks", ".keystore")

# 内容指纹：前三条为带引号取值的口令赋值；第 4 条为 PEM 私钥块（无取值分组）。
SECRET_LINE_RES = (
    re.compile(r'(?i)\b(storepass|keypass|storePassword|keyPassword)\s*=\s*["\']([^"\']+)["\']'),
    re.compile(r'(?i)\bpassword\s*=\s*["\']([^"\']{3,})["\']'),
    re.compile(r'(?i)signingConfig\s*\.\s*storePassword\s*=\s*["\']([^"\']+)["\']'),
    # 类型段用非捕获括号：私钥块不解析取值，避免被占位符规则剔除或误挂口令标签。
    re.compile(r'-----BEGIN\s+(?:RSA\s+|OPENSSH\s+|EC\s+|DSA\s+)?PRIVATE\s*KEY-----'),
)

# PEM 私钥块在 SECRET_LINE_RES 中的序号：_scan_text_line 按序号直判私钥块口径。
_PEM_PATTERN_INDEX = 3

# 占位符 / 环境取值：不是硬编码口令，剔除命中以免误报。
_PLACEHOLDER_RE = re.compile(
    r'^\s*$|CHANGE[_-]?ME|your[_-]|xxxx+|\*{3,}|^\$\{|System\.getenv|null|""',
    re.IGNORECASE,
)

# 逐行扫描时只看文本类源码；其余扩展名交给后缀指纹判定。
TEXT_EXTENSIONS = (
    ".kt", ".kts", ".java", ".gradle", ".properties", ".xml", ".yml", ".yaml",
    ".json", ".txt", ".md", ".toml", ".ini", ".pem", ".key",
)


def _is_placeholder(value: str) -> bool:
    return bool(_PLACEHOLDER_RE.search(value or ""))


def _enumerate_tracked(repo: str, paths):
    """优先 git ls-files 限定路径；不可用或为空时回退限定目录 walk。"""
    rel = []
    try:
        proc = subprocess.run(
            ["git", "ls-files", "--"] + list(paths),
            cwd=repo, capture_output=True, text=True, timeout=20,
            env={**os.environ, "GIT_OPTIONAL_LOCKS": "0"},
        )
        if proc.returncode == 0:
            rel = [line for line in proc.stdout.splitlines() if line.strip()]
    except (OSError, subprocess.SubprocessError):
        rel = []

    if rel:
        return rel

    # 回退：只 walk 受控目录，不扫仓库根。
    for base in paths:
        root = os.path.join(repo, base)
        if not os.path.isdir(root):
            continue
        for dirpath, _, files in os.walk(root):
            for fn in files:
                rel.append(os.path.relpath(os.path.join(dirpath, fn), repo))
    return rel


def _scan_text_line(line: str):
    """返回命中说明；非命中返回 None。占位符赋值不判命中。"""
    for idx, pattern in enumerate(SECRET_LINE_RES):
        m = pattern.search(line)
        if not m:
            continue
        # 私钥块无取值分组：直接按 PEM 私钥块口径命中，不参与占位符剔除，也不挂口令标签。
        if idx == _PEM_PATTERN_INDEX:
            return "PEM 私钥块"
        value = m.group(m.lastindex) or ""
        if _is_placeholder(value):
            return None
        return "硬编码口令字面量"
    return None


def audit(repo: str, paths=DEFAULT_PATHS):
    """核查限定路径，返回 (退出码, 命中列表 [(relpath, 行号或 0, 说明)])。"""
    hits = []
    rel_files = _enumerate_tracked(repo, paths)
    for rel in rel_files:
        rel = rel.replace(os.sep, "/")
        name = os.path.basename(rel)
        lower_name = name.lower()
        full = os.path.join(repo, rel)
        if not os.path.isfile(full):
            continue

        # 指纹一：密钥文件后缀。
        if lower_name.endswith(KEYSTORE_SUFFIXES):
            hits.append((rel, 0, "密钥文件入库（.jks/.keystore）"))
            continue

        # 内容扫描只看文本源码；二进制读入行扫描无意义且易误判。
        if not lower_name.endswith(TEXT_EXTENSIONS):
            continue
        try:
            with open(full, "rb") as f:
                raw = f.read()
        except OSError:
            continue
        if b"\x00" in raw:
            continue
        text = raw.decode("utf-8", errors="ignore")
        for lineno, line in enumerate(text.splitlines(), start=1):
            note = _scan_text_line(line)
            if note:
                hits.append((rel, lineno, note))
    return (1 if hits else 0, hits)


def _print_report(rc: int, hits, paths) -> int:
    scope = ", ".join(paths)
    if rc == 0:
        print("✓ PASS：限定路径 [%s] 内无 .jks/.keystore 入库、无口令明文命中" % scope)
        return 0
    print("✗ FAIL：SEC-KEYSTORE-01 红线命中 %d 处（路径 [%s]）：" % (len(hits), scope))
    for rel, lineno, note in hits:
        where = rel if lineno == 0 else "%s:%d" % (rel, lineno)
        print("   %s — %s" % (where, note))
    return 1


def _write(root: str, rel: str, content: str) -> str:
    full = os.path.join(root, rel)
    os.makedirs(os.path.dirname(full), exist_ok=True)
    with open(full, "w", encoding="utf-8") as f:
        f.write(content)
    return full


def selftest() -> int:
    """双向自测：负样本（密钥文件 + 口令字面量 + PEM 私钥）必须 FAIL 并列命中；
    正样本（占位符 / getenv / 普通文案）必须 PASS；空目录 PASS。夹具自删。"""

    # 负样本一：密钥文件 + 硬编码口令 + PEM 私钥块。
    bad = tempfile.mkdtemp(prefix="sec-keystore-audit-bad-")
    try:
        _write(bad, "app/release.jks", "binary-placeholder")
        _write(bad, "core/src/main/java/Signing.kt",
               "package io.legado.app.core\n\n"
               "object Signing {\n"
               "    const val storePass = \"s3cr3t-plain-123\"\n"
               "}\n")
        # 含带类型前缀与无前缀两种私钥块写法，覆盖旧版误分类与裸块漏报两条路径。
        _write(bad, "help/key.pem",
               "-----BEGIN RSA PRIVATE KEY-----\n"
               "dummy\n"
               "-----END RSA PRIVATE KEY-----\n"
               "-----BEGIN PRIVATE KEY-----\n"
               "dummy\n"
               "-----END PRIVATE KEY-----\n")
        rc, hits = audit(bad, DEFAULT_PATHS)
        assert rc == 1, "负样本应 FAIL，rc=%s" % rc
        rels = {h[0] for h in hits}
        assert "app/release.jks" in rels, "密钥文件后缀指纹漏报：%s" % rels
        kt_hits = [h for h in hits if "Signing.kt" in h[0]]
        assert kt_hits, "口令字面量漏报：%s" % rels
        assert all(h[2] == "硬编码口令字面量" for h in kt_hits), "口令字面量标签错误：%s" % kt_hits
        pem_hits = [h for h in hits if "key.pem" in h[0]]
        assert pem_hits, "PEM 私钥块漏报：%s" % rels
        assert all(h[2] == "PEM 私钥块" for h in pem_hits), "PEM 私钥块标签错误：%s" % pem_hits
        print("[selftest] 负样本（密钥文件 / 硬编码口令 / PEM 私钥）红通路 OK，命中 %d 处" % len(hits))
    finally:
        shutil.rmtree(bad, ignore_errors=True)

    # 正样本：占位符、环境取值、普通文案不算口令。
    good = tempfile.mkdtemp(prefix="sec-keystore-audit-good-")
    try:
        _write(good, "core/src/main/java/Settings.kt",
               "package io.legado.app.core\n\n"
               "object Settings {\n"
               "    val passwordHint = \"请输入密码\"\n"
               "    val storePass = System.getenv(\"STORE_PASS\")\n"
               "    const val placeholder = \"CHANGE_ME\"\n"
               "}\n")
        rc, hits = audit(good, DEFAULT_PATHS)
        assert rc == 0, "正样本应 PASS，rc=%s，hits=%s" % (rc, hits)
        print("[selftest] 正样本（占位符 / getenv / 文案）不误报 OK")
    finally:
        shutil.rmtree(good, ignore_errors=True)

    # 空目录：无受控路径时 PASS。
    empty = tempfile.mkdtemp(prefix="sec-keystore-audit-empty-")
    try:
        rc, hits = audit(empty, DEFAULT_PATHS)
        assert rc == 0 and not hits, "空目录应 PASS 且无命中，rc=%s" % rc
        print("[selftest] 空目录通路 OK")
    finally:
        shutil.rmtree(empty, ignore_errors=True)

    print("[selftest] SEC-KEYSTORE-01 核查脚本全部通过")
    return 0


def main(argv=None) -> int:
    parser = argparse.ArgumentParser(description="SEC-KEYSTORE-01 密钥 / 口令静态核查")
    parser.add_argument("--repo", default=".", help="仓库根目录，默认当前目录")
    parser.add_argument("--paths", nargs="+", default=list(DEFAULT_PATHS),
                        help="受控扫描根目录，默认 app core help")
    parser.add_argument("--selftest", action="store_true", help="跑内置临时样本自测")
    args = parser.parse_args(argv)

    if args.selftest:
        try:
            return selftest()
        except AssertionError as exc:
            print("✗ selftest 失败：%s" % exc)
            return 3

    repo = os.path.abspath(args.repo)
    if not os.path.isdir(repo):
        print("✗ 环境错误：仓库根不存在或不是目录：%s" % repo)
        return 2

    rc, hits = audit(repo, tuple(args.paths))
    return _print_report(rc, hits, args.paths)


if __name__ == "__main__":
    sys.exit(main())
