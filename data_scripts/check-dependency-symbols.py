#!/usr/bin/env python3
"""S6 依赖符号存在性索引检查（离线，不编译；2026-11-26 88e62bc 两路 CI 红复盘产物）。

为什么需要它：
  S5（kotlin-syntax-lint.py 的种子表）只能抓"同一符号在仓内已有文件里包不一致"，
  抓不到"抄到一个根本不存在的符号"。本脚本从真实依赖包（Google Maven 下载的
  AAR classes.jar + sources.jar）抽出类名与包级声明名，落成 data_scripts/dep-symbols.json，
  push 前对每条 import 判：这个包、这个符号到底在不在依赖里。

判据（保守，宁 WARN 不 FAIL，避免误杀把门禁打成噪音）：
  作用域：只判索引根（androidx.compose.* / androidx.activity.* / androidx.lifecycle.compose.*）
  下的 import；其余依赖（androidx.core、kotlinx、okhttp、仓内 io.legado…）直接 SKIP，不判。
  对每条 import <pkg>.<sym>（通配符 import …* 跳过）：
    ① 包路径不在索引            → FAIL（包不存在，硬事实）
    ② sym 命中 classes/decls/ktClasses → PASS
    ③ 近似兜底：首字母大写化 + "Kt" 命中 ktClasses（顶层文件类）→ PASS（近似）
    ④ 仍未命中：
       - sym 首字母小写（函数/属性形态）→ WARN（可能是未收录构件里的扩展函数，不判死）
       - sym 首字母大写（类/对象/枚举形态）→ FAIL（类不存在，硬事实）

退出码：0 = 无 FAIL（WARN 不计失败）；1 = 有 FAIL；2 = EMPTY（本轮无 .kt 改动/未传入文件，无可验对象）；
3 = ENV（git status 等环境错误，拿不到改动范围）。
用法：
  python3 data_scripts/check-dependency-symbols.py <kt 文件…>   # 指定文件
  python3 data_scripts/check-dependency-symbols.py             # 只查 git 本轮改动的 kt
"""
import json
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
INDEX = os.path.join(ROOT, "data_scripts", "dep-symbols.json")

IMPORT_RE = re.compile(r"^\s*import\s+([\w.]+)(?:\s+as\s+\w+)?\s*$")


def load_index():
    with open(INDEX, encoding="utf-8") as fh:
        doc = json.load(fh)
    return doc["packages"], tuple(doc["meta"]["indexedRoots"])


def changed_kt_files():
    """本轮新增/改动的 kt 文件；工作区干净时返回空列表（调用方按"无需检查"处理）。
    git 执行失败时返回 None：异常空集不许吞成"无改动"，由调用方判环境错误 rc=3。"""
    # -uall：未跟踪目录默认被折叠成一条目录记录，列不出里面的 .kt，必须展开到文件级
    try:
        proc = subprocess.run(
            ["git", "-c", "core.quotepath=false", "status", "--porcelain", "-uall"],
            cwd=ROOT, capture_output=True, text=True,
            env={**os.environ, "GIT_OPTIONAL_LOCKS": "0"},
        )
    except Exception:
        # git 未安装/不可执行等（FileNotFoundError 等）：兜住异常返回 None，
        # 交 main() 的 files is None 分支走 ENV rc=3，不许 traceback 退出 1。
        return None
    if proc.returncode != 0:
        return None
    out = proc.stdout
    files = []
    for row in out.splitlines():
        status, path = row[:2], row[3:].strip().strip('"')
        if status.strip() and status[0] in "AM?" and path.endswith(".kt"):
            files.append(path)
    return files


def check_file(path, packages, roots):
    """返回 (fails, warns, checked, skipped)。"""
    fails, warns, checked, skipped = [], [], 0, 0
    full = os.path.join(ROOT, path)
    if not os.path.isfile(full):
        return fails, warns, checked, skipped
    with open(full, encoding="utf-8", errors="ignore") as fh:
        for lineno, line in enumerate(fh, 1):
            m = IMPORT_RE.match(line)
            if not m:
                continue
            fqn = m.group(1)
            if fqn.endswith(".*"):
                continue
            if not fqn.startswith(roots):
                skipped += 1
                continue
            pkg, _, sym = fqn.rpartition(".")
            checked += 1
            if pkg not in packages:
                fails.append(f"{path}:{lineno} FAIL 包不存在：{fqn}")
                continue
            bucket = packages[pkg]
            if sym in bucket["classes"] or sym in bucket["decls"] or sym in bucket["ktClasses"]:
                continue
            # 近似兜底：顶层文件类 XxxKt（函数名首字母大写化 + Kt）
            kt_candidate = sym[:1].upper() + sym[1:] + "Kt"
            if kt_candidate in bucket["ktClasses"]:
                continue
            if sym[:1].islower():
                warns.append(f"{path}:{lineno} WARN 顶层函数/属性未在索引命中（不判死）：{fqn}")
            else:
                fails.append(f"{path}:{lineno} FAIL 类不存在：{fqn}")
    return fails, warns, checked, skipped


def main():
    args = [a for a in sys.argv[1:] if not a.startswith("--")]
    if not os.path.isfile(INDEX):
        print(f"DEP-SYMBOLS: FAIL 索引缺失：{INDEX}（先按 docs/机制-S6依赖符号索引.md 重建）")
        return 1
    packages, roots = load_index()

    files = args or changed_kt_files()
    if files is None:
        # ENV（rc=3）：git status 失败属环境/输入错误——拿不到改动面，验不了；
        # 不能在空集上判 PASS，也不许按 EMPTY 放行。
        print("DEP-SYMBOLS: FAIL（git status 执行失败，无法判定改动范围）")
        return 3
    if not files:
        # EMPTY（rc=2）：收集流程正常跑完得空集，本轮无 .kt 改动＝没有可验对象；
        # 空集不判 PASS（"什么都没检查"不允许伪装成"检查通过"），也不记失败；
        # 聚合口径见 pre-push-check.sh run_step：rc=2 入 EMPTY 清单，不置 FAILED。
        print("DEP-SYMBOLS: EMPTY（无可验对象：本轮无 .kt 改动且未传入文件）")
        return 2

    total_fail = total_warn = total_checked = total_skip = 0
    for path in files:
        fails, warns, checked, skipped = check_file(path, packages, roots)
        for f in fails:
            print(f)
        for w in warns:
            print(w)
        total_fail += len(fails)
        total_warn += len(warns)
        total_checked += checked
        total_skip += skipped

    verdict = "FAIL" if total_fail else "PASS"
    print(f"DEP-SYMBOLS: {verdict}（{len(files)} 文件，{total_checked} 条索引域 import，"
          f"{total_warn} WARN，{total_skip} 条域内跳过）")
    return 1 if total_fail else 0


def selftest() -> int:
    """双向自测：索引内符号 → PASS；包不在索引 / 类不在分桶 → FAIL rc=1；
    小驼峰符号未收录 → WARN rc=0；索引文件缺失 → FAIL rc=1；
    ENV 负样本：假 git 非零退出 / git 二进制不可执行 → 收集函数返回 None → rc=3；
    EMPTY 对照：真 git 仓无 kt 改动 → 空集通路 rc=2，不许被带进 ENV(rc=3)，也不再判 PASS(rc=0)。
    夹具 tempfile.mkdtemp + rmtree 自删；ROOT/INDEX/PATH 临时接管并在 finally 还原，判定回调生产 main()。"""
    saved_root, saved_index = ROOT, INDEX

    # 夹具索引：只登记 foundation 包的 Row / Modifier / RowKt，其余符号按生产分桶规则判据
    tmp = tempfile.mkdtemp(prefix='dep-symbols-selftest-')
    fake_index = os.path.join(tmp, 'fake-index.json')
    with open(fake_index, 'w', encoding='utf-8') as f:
        json.dump({
            'packages': {
                'androidx.compose.foundation': {
                    'classes': ['Row'], 'decls': ['Modifier'], 'ktClasses': ['RowKt'],
                }
            },
            'meta': {'indexedRoots': ['androidx.compose.']},
        }, f, ensure_ascii=False)

    def _write(rel: str, src: str) -> None:
        p = os.path.join(tmp, rel)
        os.makedirs(os.path.dirname(p), exist_ok=True)
        open(p, 'w', encoding='utf-8').write(src)

    def _run(argv: list[str]) -> int:
        old = sys.argv
        sys.argv = ['check-dependency-symbols.py'] + argv
        try:
            return main()
        finally:
            sys.argv = old

    try:
        globals()['ROOT'] = tmp
        globals()['INDEX'] = fake_index

        # 好样本：类 Row 与顶层声明 Modifier 均在分桶内 → 无 bad
        _write('src/Good.kt',
               'import androidx.compose.foundation.Row\n'
               'import androidx.compose.foundation.Modifier\n')
        rc_good = _run(['src/Good.kt'])
        assert rc_good == 0, f"索引内符号应 PASS，rc={rc_good}"
        print('[selftest] 好样本（类/顶层声明均在索引分桶）PASS 通路 OK')

        # 坏样本一：包不在索引 → 包不存在 FAIL
        _write('src/BadPkg.kt', 'import androidx.compose.unknown.Foo\n')
        rc_b1 = _run(['src/BadPkg.kt'])
        assert rc_b1 == 1, f"未登记包应 FAIL，rc={rc_b1}"
        print('[selftest] 坏样本一（包不在索引）FAIL 通路 OK')

        # 坏样本二：类名在包内分桶缺失 → 类不存在 FAIL
        _write('src/BadCls.kt', 'import androidx.compose.foundation.MissingCls\n')
        rc_b2 = _run(['src/BadCls.kt'])
        assert rc_b2 == 1, f"未登记类应 FAIL，rc={rc_b2}"
        print('[selftest] 坏样本二（类不在分桶）FAIL 通路 OK')

        # WARN 通路：小驼峰符号未收录 → 警告，rc=0
        _write('src/WarnDecl.kt', 'import androidx.compose.foundation.missingDecl\n')
        rc_warn = _run(['src/WarnDecl.kt'])
        assert rc_warn == 0, f"未收录小驼峰符号仅 WARN 应 rc=0，rc={rc_warn}"
        print('[selftest] WARN 通路（小驼峰符号未收录）提示通路 OK')

        # 跳过通路：非根前缀包 → 不参与核对
        _write('src/Skip.kt', 'import androidx.core.Core\n')
        rc_skip = _run(['src/Skip.kt'])
        assert rc_skip == 0, f"非根前缀应跳过，rc={rc_skip}"
        print('[selftest] 跳过通路（非根前缀包）按设计放行 OK')

        # ENV 负样本一：PATH 首位放一个退出非零的假 git 可执行文件 → git status 非零退出，
        # changed_kt_files() 返回 None → main 的 files is None 分支判 ENV rc=3。
        # 为什么用假 git 而不是只靠非 git 目录：非零退出分支不依赖 /tmp 上方有无 .git，条件确定必败。
        env1 = tempfile.mkdtemp(prefix='dep-symbols-env1-')
        try:
            fake_bin = os.path.join(env1, 'bin')
            os.makedirs(fake_bin, exist_ok=True)
            fake_git = os.path.join(fake_bin, 'git')
            with open(fake_git, 'w', encoding='utf-8') as fg:
                fg.write('#!/bin/sh\necho "fake git: boom" >&2\nexit 128\n')
            os.chmod(fake_git, 0o755)
            saved_path = os.environ.get('PATH', '')
            os.environ['PATH'] = fake_bin + os.pathsep + saved_path
            try:
                globals()['ROOT'] = env1
                rc_env1 = _run([])
                assert rc_env1 == 3, f"git 非零退出应走 ENV rc=3，rc={rc_env1}"
                print('[selftest] ENV 负样本一（假 git 退出非零）环境错误通路 OK')
            finally:
                os.environ['PATH'] = saved_path
        finally:
            shutil.rmtree(env1, ignore_errors=True)

        # ENV 负样本二：PATH 只含空目录、找不到 git 二进制 → subprocess.run 抛 FileNotFoundError，
        # 被 changed_kt_files() 的 except Exception 兜成 None → 同样判 ENV rc=3（异常兜底分支）。
        env2 = tempfile.mkdtemp(prefix='dep-symbols-env2-')
        try:
            no_git_bin = os.path.join(env2, 'empty-bin')
            os.makedirs(no_git_bin, exist_ok=True)
            saved_path = os.environ.get('PATH', '')
            os.environ['PATH'] = no_git_bin
            try:
                globals()['ROOT'] = env2
                rc_env2 = _run([])
                assert rc_env2 == 3, f"git 不可执行应走 ENV rc=3，rc={rc_env2}"
                print('[selftest] ENV 负样本二（git 二进制缺失/不可执行）异常兜底通路 OK')
            finally:
                os.environ['PATH'] = saved_path
        finally:
            shutil.rmtree(env2, ignore_errors=True)

        # EMPTY 对照夹具：真初始化一个 git 仓、工作区无任何 .kt 改动 → 收集流程正常跑完得空集，
        # 必须走空集通路 rc=2（EMPTY），既不许被误判成 ENV(rc=3)，也不许再按旧口径判 PASS(rc=0)。
        empty_repo = tempfile.mkdtemp(prefix='dep-symbols-empty-')
        try:
            subprocess.run(['git', 'init', '-q'], cwd=empty_repo, capture_output=True, text=True)
            subprocess.run(['git', 'config', 'user.email', 'selftest@example.com'],
                           cwd=empty_repo, capture_output=True, text=True)
            subprocess.run(['git', 'config', 'user.name', 'selftest'],
                           cwd=empty_repo, capture_output=True, text=True)
            globals()['ROOT'] = empty_repo
            rc_empty = _run([])
            assert rc_empty == 2, f"合法空集应走 EMPTY rc=2，rc={rc_empty}"
            print('[selftest] EMPTY 对照（真 git 仓无 kt 改动）空集 rc=2 通路 OK（且未误判 ENV rc=3）')
        finally:
            shutil.rmtree(empty_repo, ignore_errors=True)
    finally:
        # 索引缺失 FAIL 通路须在还原前单独跑：INDEX 指向不存在文件，main 直接守卫返回
        globals()['INDEX'] = os.path.join(tmp, 'no-such-index.json')
        rc_noidx = _run([])
        assert rc_noidx == 1, f"索引缺失应 FAIL，rc={rc_noidx}"
        print('[selftest] 边界·索引文件缺失 FAIL 通路 OK')

        globals()['ROOT'] = saved_root
        globals()['INDEX'] = saved_index
        shutil.rmtree(tmp, ignore_errors=True)

    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


if __name__ == "__main__":
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    sys.exit(main())
