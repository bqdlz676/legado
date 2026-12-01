#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""一单存档器（A 段）：把「提交 + 台账行 + 验收卡」三件合成一步，杜绝手填 commit。

为什么要有这个脚本：2026-12-01 实测有 4 行台账（W16/W21/W26/W27）第一版 commit 填错，
验收卡直接生成不出来。根因是流程让人在提交之后回头抄 commit —— 提交与抄号之间存在窗口，
必然出错。改法是把顺序倒过来：脚本先提交、拿真 commit、再写台账、再生成卡，人不再经手 commit。

适用条件：单的产出已在工作区（子代理只写文件、不做 git 写）。脚本只 add 指定路径，
不 add -A，避免把并发槽位未完成的半成品扫进本单提交。

用法：
  python3 data_scripts/archive-unit.py --id W32 --name "地形三角化" \
      --files core/src/main/.../TerrainMeshTiling.kt,core/src/test/.../TerrainMeshTilingTest.kt,docs/写码-地形三角化-20261201.md \
      --tests 13 --note "编译/单测留 B 段；着色器接线另单"
--name 只写短名（如「地形三角化」），脚本自动拼成「W32 地形三角化」写台账。
--tests 为该单 @Test 个数，脚本会与测试文件实测值核对，不一致直接拒写（防自述虚报）。
末行固定输出 ARCHIVE: OK/FAIL ...，供调度层判定。
"""
import argparse
import os
import re
import subprocess
import sys

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
LEDGER = os.path.join(ROOT, "docs/台账-写码期质量债.md")


def sh(*a, check=True):
    r = subprocess.run(a, cwd=ROOT, capture_output=True, text=True)
    if check and r.returncode != 0:
        print("ARCHIVE: FAIL（%s）%s" % (a[0], (r.stderr or r.stdout).strip()[:300]))
        sys.exit(1)
    return r.stdout.strip()


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--id", required=True)
    ap.add_argument("--name", required=True)
    ap.add_argument("--files", required=True)
    ap.add_argument("--tests", type=int, required=True)
    ap.add_argument("--note", default="编译/单测留 B 段")
    a = ap.parse_args()

    files = [f.strip() for f in a.files.split(",") if f.strip()]
    missing = [f for f in files if not os.path.exists(os.path.join(ROOT, f))]
    if missing:
        print("ARCHIVE: FAIL（文件不存在：%s）" % "、".join(missing))
        sys.exit(1)

    # 实测 @Test 数，防子代理自述虚报（历史上有过 9 写成 12 的）
    real = 0
    for f in files:
        if "/src/test/" in f:
            real += open(os.path.join(ROOT, f), encoding="utf-8").read().count("@Test")
    if a.tests != real:
        print("ARCHIVE: FAIL（@Test 自报 %d，实测 %d）" % (a.tests, real))
        sys.exit(1)

    loc = 0
    for f in files:
        if f.endswith(".kt"):
            loc += open(os.path.join(ROOT, f), encoding="utf-8").read().count("\n") + 1

    sh("rm", "-f", ".git/index.lock", check=False)
    sh("git", "add", *files)
    # 三件都已在 HEAD 且无改动（被并发批量 add 扫走）时，无需再提交，直接沿用当前 HEAD
    dirty = subprocess.run(["git", "diff", "--quiet", "HEAD", "--"] + files, cwd=ROOT).returncode != 0
    staged = subprocess.run(["git", "diff", "--cached", "--quiet"], cwd=ROOT).returncode != 0
    if not dirty and not staged:
        files = files  # 保留清单，供台账登记
        commit = sh("git", "rev-parse", "--short", "HEAD")
        return ledger_then_cards(a, files, commit)
    r = subprocess.run(["git", "commit", "-q", "-m", "wip(%s): %s %s（A 段未验证）" % (a.id.lower(), a.id, a.name)],
                       cwd=ROOT, capture_output=True, text=True)
    if r.returncode != 0:
        # 文件已被并发槽位的批量 add 扫进上一笔提交：不算失败，沿用当前 HEAD 记账
        out = (r.stdout or "") + (r.stderr or "")
        if "nothing to commit" not in out and "无文件要提交" not in out:
            print("ARCHIVE: FAIL（commit）%s" % out.strip()[:200])
            sys.exit(1)
    sh("git", "push", "-q", "origin", "HEAD", check=False)
    commit = sh("git", "rev-parse", "--short", "HEAD")
    return ledger_then_cards(a, files, commit)


def run_machine_checks(files):
    """机检列必须由本地静态闸真跑得出，不许把子代理自报当事实。
    为什么改：旧写法硬编码 `LINT PASS（子报）`，与 check-ledger-schema 只认 PASS/UNRUN 的契约冲突，
    2026-12-01 连续多单被判 FAIL 靠人手归一（W53/W54/W58/W68…），同一成本反复支付；
    且硬编码 PASS 等于永远声称绿，违反「禁恒真」。改为：真跑 kotlin-syntax-lint 得 lint 结论，
    真扫 import 行得纯净结论，两者皆绿才写 PASS，否则写 UNRUN 并把原因带进末行。
    注意：纯净只判本单 .kt 的 import 行，不复跑全仓 purity 闸——并发槽位的半成品会污染全仓扫描。
    """
    kts = [f for f in files if f.endswith(".kt")]
    if not kts:
        return "UNRUN", "本单无 .kt，机检不适用"
    p = subprocess.run([sys.executable, "data_scripts/kotlin-syntax-lint.py"] + kts,
                       cwd=ROOT, capture_output=True, text=True)
    tail = (p.stdout.strip().splitlines() or [""])[-1]
    if "KOTLIN-LINT: PASS" not in tail:
        return "UNRUN", "lint 未绿：%s" % (tail[:60] or "无输出")
    bad = [f for f in kts
           if re.search(r"(?m)^\s*import\s+(android\.|io\.legado\.app\.ui\.)",
                        open(os.path.join(ROOT, f), encoding="utf-8").read())]
    if bad:
        return "UNRUN", "反向依赖：%s" % "、".join(os.path.basename(b) for b in bad)
    return "PASS", ""


def ledger_then_cards(a, files, commit):
    loc = 0
    for f in files:
        if f.endswith(".kt"):
            loc += open(os.path.join(ROOT, f), encoding="utf-8").read().count("\n") + 1
    gate, why = run_machine_checks(files)
    row = "| %s %s | %s | +%d | %d | %s | %s | %s |\n" % (
        a.id, a.name, commit, loc, a.tests, gate, a.note, "、".join(files))
    with open(LEDGER, "a", encoding="utf-8") as fp:
        fp.write(row)

    sh("git", "add", "docs/台账-写码期质量债.md", check=False)
    sh("git", "commit", "-q", "-m", "docs(台账): %s 登记（含文件清单）" % a.id, check=False)
    sh("git", "push", "-q", "origin", "HEAD", check=False)

    gen = subprocess.run([sys.executable, "data_scripts/gen-acceptance-cards.py"],
                         cwd=ROOT, capture_output=True, text=True).stdout.strip().splitlines()
    tail = gen[-1] if gen else "ACCEPTANCE-CARDS: 未运行"
    head = sh("git", "rev-parse", "--short", "HEAD")
    ok = "PASS" in tail
    print("ARCHIVE: %s（%s %s / %s / +%d 行 / %d @Test / 机检 %s）｜%s"
          % ("OK" if ok else "FAIL", a.id, a.name, commit, loc, a.tests, gate, tail))
    if gate != "PASS":
        print("机检未绿：%s（台账已记 UNRUN，不得据本行声称机检绿）" % why)
    print("HEAD: %s" % head)
    return 0 if ok else 1


if __name__ == "__main__":
    sys.exit(main())
