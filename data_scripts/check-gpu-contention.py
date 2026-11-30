#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""D24 / F-21 GPU 不竞争静态审计：渲染路径外持有 GPU 资源的调用点清单 + 机械风险判据。

规格回源：
  - docs/落文-模块契约索引.md:219：「②GPU 不竞争（地图前台时阅读 onDraw 返回空）」。
  - docs/落文-规格切片/切片-21-架构层.md:23：「地图前台时阅读 onDraw 返回空，不与地图抢 GPU
    线程；地图占屏期间阅读页不发起 GL/Canvas 绘制调用」；:24 切回成对恢复。

本脚本边界（诚实口径）：
  - 静态审计只能按「包路径 + 文件名 + API 形态」粗分线程风险，不能证明某调用真的跑在渲染线程；
    线程归属以调用方协程调度 / Service 线程为准，需真机/链路复核的点在报告里单列。
  - 规格的 GPU 互斥本体是「地图前台 → 阅读 onDraw 空返回」的生命周期让位（切片:23），那条
    互斥分支是否接线属业务代码面，本脚本不改业务代码，只静态盘点 GPU 资源持有面。

判据分级：
  HARD（FAIL）：main 源码出现 `createHardwareBitmap`（HardwareBitmap 绑定 GPU 显存，
    离渲染路径持有风险最高；当前基线 0 命中，出现即拦）。
  RISK（FAIL）：阅读/地图渲染包（`ui/book/read/`、`ui/map/`）内出现 `BitmapFactory.decode*`
    同步解码；Loader/Decoder/Cache/Provider/Store 命名的加载器文件豁免——它们按设计在后台
    协程解码后再把 Bitmap 交渲染层（如 DemTerrainLoader 后台解码）。
  WARN（不判红）：RenderScript `Toolkit.resize/blur` 调用点清单（计算可能走 GPU/NEON，
    调用线程需逐点复核）。
  INFO（不判红）：视频播放侧 Surface/SurfaceView/SurfaceHolder/EGL 持有清单（播放器自持
    Surface 属设计内占用，不与阅读/地图渲染争用）。

退出码：0 无 HARD/RISK；1 存在 HARD/RISK；2 用法/扫描根缺失。
用法：
  python3 data_scripts/check-gpu-contention.py [--root <仓根>]
  python3 data_scripts/check-gpu-contention.py --selftest
"""
import argparse
import re
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
MAIN_SRC = Path("app/src/main")

DECODE_RE = re.compile(r"BitmapFactory\.(decode\w+)")
RENDERSCRIPT_RE = re.compile(r"Toolkit\.(resize|blur)")
HARDWARE_RE = re.compile(r"createHardwareBitmap")
SURFACE_RE = re.compile(
    r"\b(SurfaceHolder|SurfaceView|GLSurfaceView|EGLContext|EGLDisplay|SurfaceTexture|Surface\()")
# 加载器/缓存命名豁免：后台解码属设计内，不在渲染线程同步解码口径内。
LOADER_NAME_RE = re.compile(r"(Loader|Decoder|Cache|Provider|Store)\.kt$")
RENDER_PKG_RE = re.compile(r"ui/(book/read|map)/")


def scan_file(path: Path, rel_root: Path) -> list[dict]:
    """单文件扫描，产出命中条目；category ∈ HARD/RISK/WARN/INFO。"""
    hits: list[dict] = []
    rel = path.relative_to(rel_root).as_posix()
    try:
        lines = path.read_text(encoding="utf-8", errors="replace").splitlines()
    except OSError:
        return hits
    exempt_loader = bool(LOADER_NAME_RE.search(path.name))
    in_render_pkg = bool(RENDER_PKG_RE.search(rel))
    for lineno, line in enumerate(lines, 1):
        stripped = line.strip()
        is_comment = stripped.startswith("//") or stripped.startswith("*") or stripped.startswith("/*")
        is_import = stripped.startswith("import ")
        if HARDWARE_RE.search(line):
            hits.append({"cat": "HARD", "file": rel, "line": lineno, "text": stripped})
        if DECODE_RE.search(line) and not is_comment:
            if in_render_pkg and not exempt_loader:
                hits.append({"cat": "RISK", "file": rel, "line": lineno, "text": stripped})
            else:
                note = "渲染包加载器豁免" if (exempt_loader and in_render_pkg) else ""
                hits.append({"cat": "INFO", "file": rel, "line": lineno, "text": stripped, "note": note})
        if RENDERSCRIPT_RE.search(line) and not is_comment:
            hits.append({"cat": "WARN", "file": rel, "line": lineno, "text": stripped})
        if SURFACE_RE.search(line) and not is_import:
            hits.append({"cat": "INFO", "file": rel, "line": lineno, "text": stripped})
    return hits


def scan(root: Path) -> list[dict]:
    src = root / MAIN_SRC
    if not src.is_dir():
        raise FileNotFoundError("源码根不存在：%s" % src)
    out: list[dict] = []
    for kt in src.rglob("*.kt"):
        out += scan_file(kt, root)
    return out


def report(hits: list[dict]) -> int:
    order = ["HARD", "RISK", "WARN", "INFO"]
    for cat in order:
        bucket = [h for h in hits if h["cat"] == cat]
        if not bucket:
            continue
        print("== %s（%d）==" % (cat, len(bucket)))
        for h in bucket:
            note = ("（%s）" % h["note"]) if h.get("note") else ""
            print("  %s:%d  %s%s" % (h["file"], h["line"], h["text"][:100], note))
    hard = [h for h in hits if h["cat"] == "HARD"]
    risk = [h for h in hits if h["cat"] == "RISK"]
    if hard or risk:
        print("GPU-CONTENTION: FAIL（HARD %d / RISK %d；WARN %d / INFO %d 仅清单）"
              % (len(hard), len(risk),
                 len([h for h in hits if h["cat"] == "WARN"]),
                 len([h for h in hits if h["cat"] == "INFO"])))
        return 1
    print("GPU-CONTENTION: PASS（无 HARD/RISK；WARN %d / INFO %d 条为盘点清单，不判红）"
          % (len([h for h in hits if h["cat"] == "WARN"]),
             len([h for h in hits if h["cat"] == "INFO"])))
    return 0


def selftest() -> int:
    """双向自测：
      A 加载器豁免 + utils 解码 → 无 HARD/RISK，PASS；
      B 阅读渲染包内非加载器文件直接 decode → RISK 判红；
      C createHardwareBitmap → HARD 判红；
      D 地图包 Loader 文件 decode → 豁免，不进 RISK。
    夹具 tempfile 自删，判定走生产 scan()/report()。"""
    tmp = Path(tempfile.mkdtemp(prefix="gpu-contention-selftest-"))
    try:
        (tmp / MAIN_SRC / "utils").mkdir(parents=True)
        (tmp / MAIN_SRC / "ui/book/read/ink").mkdir(parents=True)
        (tmp / MAIN_SRC / "ui/map/sandbox").mkdir(parents=True)

        # A：utils 层解码 + RenderScript → 仅 INFO/WARN
        (tmp / MAIN_SRC / "utils/BitmapUtils.kt").write_text(
            "package x\nimport android.graphics.BitmapFactory\n"
            "fun f() = BitmapFactory.decodeByteArray(b, 0, b.size)\n"
            "fun g() = Toolkit.blur(b, 5f)\n", encoding="utf-8")
        # B：阅读渲染包普通文件直接解码 → RISK
        (tmp / MAIN_SRC / "ui/book/read/ink/InkFoo.kt").write_text(
            "package x\nimport android.graphics.BitmapFactory\n"
            "fun h(c: android.content.Context) = BitmapFactory.decodeFile(c.filesDir.path)\n",
            encoding="utf-8")
        # C：HardwareBitmap → HARD
        (tmp / MAIN_SRC / "utils/Hard.kt").write_text(
            "package x\nfun hb(sw: Any) = sw.createHardwareBitmap(1, 1)\n", encoding="utf-8")
        # D：地图包 Loader 文件解码 → 豁免
        (tmp / MAIN_SRC / "ui/map/sandbox/DemTerrainLoader.kt").write_text(
            "package x\nimport android.graphics.BitmapFactory\n"
            "fun load() = BitmapFactory.decodeStream(null)\n", encoding="utf-8")

        hits = scan(tmp)
        cats = {(h["cat"], h["file"]) for h in hits}
        assert ("RISK", "app/src/main/ui/book/read/ink/InkFoo.kt") in cats, "B 应命中 RISK：%s" % hits
        assert ("HARD", "app/src/main/utils/Hard.kt") in cats, "C 应命中 HARD：%s" % hits
        assert not any(h["cat"] == "RISK" and "DemTerrainLoader" in h["file"] for h in hits), \
            "D Loader 应豁免 RISK：%s" % hits
        assert any(h["cat"] == "WARN" for h in hits), "RenderScript 应进 WARN 清单：%s" % hits
        print("[selftest] B 阅读包直接解码 RISK 判红；C HardwareBitmap HARD 判红；"
              "D Loader 豁免；A utils 解码/RenderScript 仅清单 OK")

        # 空干净树：无 HARD/RISK → report 通路 PASS。
        clean = Path(tempfile.mkdtemp(prefix="gpu-contention-clean-"))
        (clean / MAIN_SRC / "utils").mkdir(parents=True)
        (clean / MAIN_SRC / "utils/Plain.kt").write_text("package x\n", encoding="utf-8")
        clean_hits = scan(clean)
        assert report(clean_hits) == 0, "干净树应 PASS"
        print("[selftest] 干净树 PASS 通路 OK")
        import shutil
        shutil.rmtree(clean, ignore_errors=True)
        print("SELFTEST: PASS（RISK/HARD 双向判红；Loader 豁免；干净树放行；WARN/INFO 仅清单）")
        return 0
    finally:
        import shutil
        shutil.rmtree(tmp, ignore_errors=True)


def main(argv=None) -> int:
    ap = argparse.ArgumentParser(description="D24 GPU 不竞争静态审计")
    ap.add_argument("--root", default=str(ROOT), help="仓根（默认脚本上级目录）")
    ap.add_argument("--selftest", action="store_true")
    args = ap.parse_args(argv)

    if args.selftest:
        return selftest()
    try:
        hits = scan(Path(args.root))
    except FileNotFoundError as e:
        print("GPU-CONTENTION: ENV（根路径缺失，UNVERIFIED：%s）" % e)
        return 3
    return report(hits)


if __name__ == "__main__":
    sys.exit(main())
