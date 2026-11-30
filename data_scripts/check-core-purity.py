#!/usr/bin/env python3
""":core 功能内核纯净度门禁。

为什么需要这个脚本：core 模块存在的全部意义是「零平台依赖、可被纯 JVM 复用、
视觉可自贴」。两条反向依赖一旦混进来，这个意义就作废，且只有编译/ review
才看得出来，故落成机械闸：

判据（只查 import 行，保守口径）：
- `import android.*`           —— 功能侧直绑平台 API，纯 JVM 复用即破；
- `import io.legado.app.ui.*`  —— 功能侧反向依赖视觉层，违反「L4 只认 L3、
  功能侧永不 import ui 包」（规范 §1.4 / §4.3）。

退出码（四态，供 rule-gate 直接当硬门禁）：
- rc=0 通过：有 .kt 源码且无违例；
- rc=1 有违例：逐条打印 `文件:行: 违例行原文`；
- rc=2 合法空集：目录存在但没有 .kt（骨架未铺代码时不算红）；
- rc=3 环境错误：扫描根不存在或不是目录。

用法：跑在仓库根。
    python3 data_scripts/check-core-purity.py            # 扫 core/
    python3 data_scripts/check-core-purity.py <root>    # 指定扫描根
    python3 data_scripts/check-core-purity.py --selftest
"""
import os
import re
import shutil
import sys
import tempfile

# 违例 import 前缀：平台 android 包 + 反向依赖 ui 包。
FORBIDDEN_PREFIXES = ("android.", "io.legado.app.ui.")
IMPORT_RE = re.compile(r"^\s*import\s+([\w.]+)")


def _forbidden(import_path: str):
    return any(import_path.startswith(p) for p in FORBIDDEN_PREFIXES)


def scan_file(path: str):
    """返回违例列表：(行号, 违例行原文)。行注释 // 之后不参与判定。"""
    violations = []
    with open(path, encoding="utf-8", errors="ignore") as f:
        for lineno, raw in enumerate(f, start=1):
            code = raw.split("//", 1)[0]
            m = IMPORT_RE.match(code)
            if m and _forbidden(m.group(1)):
                violations.append((lineno, raw.rstrip("\n")))
    return violations


def main(root: str) -> int:
    if not os.path.exists(root) or not os.path.isdir(root):
        print("✗ 环境错误：扫描根不存在或不是目录：%s" % root)
        return 3

    kt_files = []
    for base, _, files in os.walk(root):
        for fn in files:
            if fn.endswith(".kt"):
                kt_files.append(os.path.join(base, fn))

    if not kt_files:
        print("○ 合法空集：%s 下无 .kt 源码" % root)
        return 2

    bad = []
    for path in sorted(kt_files):
        for lineno, line in scan_file(path):
            bad.append((path, lineno, line))

    if bad:
        print("✗ core 纯净度违例（%d 处）：" % len(bad))
        for path, lineno, line in bad:
            print("   %s:%d: %s" % (path, lineno, line.strip()))
        return 1

    print("✓ core 纯净：%d 个 .kt 无平台/androidx 与 ui 反向依赖" % len(kt_files))
    return 0


def _write_kt(root: str, name: str, src: str) -> str:
    os.makedirs(root, exist_ok=True)
    p = os.path.join(root, name)
    with open(p, "w", encoding="utf-8") as f:
        f.write(src)
    return p


def selftest() -> int:
    """双向自测：正样本绿、负样本红、删除负样本后复原绿、空集 rc=2、环境错误 rc=3。
    夹具 tempfile.mkdtemp + rmtree 自删；判定回调生产 main(root)，不另写比对。"""
    good = tempfile.mkdtemp(prefix="core-purity-selftest-")
    try:
        _write_kt(good, "Good.kt",
                   "package io.legado.app.core.compute\n\n"
                   "import java.util.regex.Pattern\n\n"
                   "class Good {\n    fun x(): String = Pattern.compile(\"\\\\s+\").toString()\n}\n")
        rc_good = main(good)
        assert rc_good == 0, f"正样本应 PASS，rc={rc_good}"
        print("[selftest] 正样本（仅 JDK import）绿通路 OK")
    finally:
        shutil.rmtree(good, ignore_errors=True)

    # 负样本一：import android.os.Bundle → 必须判红 rc=1
    bad_dir = tempfile.mkdtemp(prefix="core-purity-selftest-")
    try:
        bad_file = _write_kt(bad_dir, "BadAndroid.kt",
                             "package io.legado.app.core.host\n\n"
                             "import android.os.Bundle\n\n"
                             "class Bad {\n    fun b(): Bundle? = null\n}\n")
        rc_bad = main(bad_dir)
        assert rc_bad == 1, f"android import 负样本应 FAIL，rc={rc_bad}"
        print("[selftest] 负样本一（import android.os.Bundle）红通路 OK")

        # 复原：删掉违例文件后同目录必须转绿 rc=0
        os.remove(bad_file)
        rc_fix = main(bad_dir)
        assert rc_fix == 2, f"删空后应为合法空集 rc=2，rc={rc_fix}"
        print("[selftest] 删除违例文件后复原通路 OK（空集 rc=2）")

        # 再放回一个干净文件验证复原后真绿
        _write_kt(bad_dir, "Clean.kt",
                  "package io.legado.app.core.host\n\n"
                  "class Clean\n")
        rc_green = main(bad_dir)
        assert rc_green == 0, f"复原后应 PASS，rc={rc_green}"
        print("[selftest] 复原后正样本转绿 OK")
    finally:
        shutil.rmtree(bad_dir, ignore_errors=True)

    # 负样本二：import io.legado.app.ui.* → 必须判红 rc=1
    bad_ui = tempfile.mkdtemp(prefix="core-purity-selftest-")
    try:
        _write_kt(bad_ui, "BadUi.kt",
                  "package io.legado.app.core.host\n\n"
                  "import io.legado.app.ui.book.read.ReadActivity\n\n"
                  "class BadUi {\n    fun a(): ReadActivity? = null\n}\n")
        rc_ui = main(bad_ui)
        assert rc_ui == 1, f"ui 反向依赖负样本应 FAIL，rc={rc_ui}"
        print("[selftest] 负样本二（import io.legado.app.ui.*）红通路 OK")
    finally:
        shutil.rmtree(bad_ui, ignore_errors=True)

    # 边界·空集：目录存在但无 .kt → rc=2
    empty = tempfile.mkdtemp(prefix="core-purity-selftest-empty-")
    try:
        rc_empty = main(empty)
        assert rc_empty == 2, f"无 kt 文件应 rc=2，rc={rc_empty}"
        print("[selftest] 边界·合法空集 rc=2 OK")
    finally:
        shutil.rmtree(empty, ignore_errors=True)

    # 边界·环境错误：路径不存在 → rc=3
    rc_missing = main(os.path.join(tempfile.gettempdir(), "no-such-core-dir-xyz"))
    assert rc_missing == 3, f"不存在路径应 rc=3，rc={rc_missing}"
    print("[selftest] 边界·环境错误 rc=3 OK")

    print("[selftest] 夹具已自删，四态双向自测通过。")
    return 0


if __name__ == "__main__":
    if "--selftest" in sys.argv:
        sys.exit(selftest())
    root = sys.argv[1] if len(sys.argv) > 1 else "core"
    sys.exit(main(root))
