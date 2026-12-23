#!/usr/bin/env python3
"""门禁 ㉝ 本地禁止编译守卫（F-107）——「阻断级」。

为什么：沙箱 2 核 4G，本地跑 gradle 既产假绿假红、留常驻 daemon，又会拉依赖打满网络
触发限流把整队打停（2026-11-29T21:51 daemon-58085 实证）。唯一可信编译验证是 GitHub Actions。

判据（前三条是「有没有跑过」，后两条是「闸还在不在」——只抓违规不查闸，闸被拆了也没人知道）：
  ①存在 GradleDaemon / KotlinCompileDaemon 进程 → FAIL
  ②java 进程参数里出现 gradle / gradle-wrapper.jar / kotlin-compiler → FAIL
    （补 ① 的洞：`java -jar gradle/wrapper/gradle-wrapper.jar` 不起 daemon，① 抓不到）
  ③~/.gradle/daemon/*/daemon-*.out.log 在「处置锚点」之后被写 → FAIL
  ④仓库 app/build 或 build 目录在锚点之后被写 → FAIL
  ⑤仓库 gradlew 顶部的 F-107 硬拦截标记缺失 → FAIL（执行口墙被拆）
  ⑥~/.local/bin/{gradle,javac,kotlinc,kotlin} 四个 shim 缺失或不可执行 → FAIL（裸命令墙被拆）
     ⑥ 在 CI 环境（CI=true / GITHUB_ACTIONS=true）整条跳过：CI runner 上本来就不该有这些 shim，
     且云端编译是唯一正途，不该被本地纪律件误判。

锚点 = repo/docs/台账-本地编译违规.md 内最后一次处置的 epoch 秒（没有锚点则退回 120 分钟窗口）。
为什么要有锚点：抓到一次违规后要能「清零重算」，否则杀完 daemon 日志 mtime 还在窗口内，门禁永远红。
为什么锚点只能有一个：见 ㊱ check-anchor-integrity.py——多锚点＝洗白历史。
"""
import os
import re
import shutil
import subprocess
import sys
import tempfile
import time
from pathlib import Path

WINDOW_S = 120 * 60
MARKER = 'docs/台账-本地编译违规.md'
GUARD_MARK = 'F-107 本地禁止编译 · 执行口硬拦截'
SHIMS = ('gradle', 'javac', 'kotlinc', 'kotlin')
# 进程参数里出现这些子串即认定为编译活动；用子串而非整词，防拼法绕过
PROC_HINTS = ('GradleDaemon', 'org.gradle.launcher.daemon', 'KotlinCompileDaemon',
              'gradle-wrapper.jar', 'kotlin-compiler', 'kotlin-compiler-embeddable')


def in_ci() -> bool:
    return os.environ.get('CI') == 'true' or os.environ.get('GITHUB_ACTIONS') == 'true'


def marker_epoch(repo: Path) -> float | None:
    """读处置锚点：台账里最后一行 `处置锚点 epoch=<秒>`。"""
    f = repo / MARKER
    if not f.exists():
        return None
    epochs = []
    for ln in f.read_text(encoding='utf-8', errors='ignore').splitlines():
        if '处置锚点 epoch=' in ln:
            # 锚点数字后面常紧跟中文括号，不能按空白切；按正则取第一段数字
            m = re.search(r'处置锚点 epoch=(\d+)', ln)
            if m:
                epochs.append(float(m.group(1)))
    return max(epochs) if epochs else None


# 判不了项登记：文件 mtime 读不到属证据面缺失，交主流程按 UNKNOWN rc=2 收口，不静默按不新近处理。
_UNKNOWN: list[str] = []


def recent(path: Path) -> bool:
    try:
        return (time.time() - path.stat().st_mtime) < WINDOW_S
    except OSError as exc:
        _UNKNOWN.append(f"{path.name} 状态读不到：{type(exc).__name__}: {exc}")
        return False


def main(repo: str, home: Path | None = None, check_ps: bool = True) -> int:
    bad = []
    _UNKNOWN.clear()
    home = home or Path.home()
    base0 = Path(repo)
    anchor = marker_epoch(base0)

    if check_ps:
        try:
            # 只认 comm=java 的进程行：调用方 shell 的 argv 里可能正好含 "GradleDaemon"
            # 这个字样（例如本脚本被 heredoc/管道包裹时），整表匹配会自匹配成假阳性。
            ps = subprocess.run(['ps', '-eo', 'comm=,args='], capture_output=True,
                                text=True, timeout=10).stdout
            for row in ps.splitlines():
                parts = row.split(None, 1)
                if len(parts) != 2:
                    continue
                comm, args = parts
                if not comm.lower().startswith('java'):
                    continue
                hit = next((h for h in PROC_HINTS if h in args), None)
                if hit:
                    bad.append(f'有 Gradle/Kotlin 编译进程在跑（命中 {hit}）：{args[:120]}')
                    break
        except Exception as e:  # 无 ps 时降级为不判，但要明说，不许静默
            print(f'NO-LOCAL-BUILD: WARN（ps 不可用：{e}）')

    for log in home.glob('.gradle/daemon/*/daemon-*.out.log'):
        mtime = log.stat().st_mtime if log.exists() else 0
        hit = (mtime > anchor) if anchor else recent(log)
        if hit:
            bad.append(f'gradle daemon 日志在锚点/窗口内被写：{log}')
            break

    for d in (base0 / 'app' / 'build', base0 / 'build'):
        if d.is_dir() and (d.stat().st_mtime > anchor if anchor else recent(d)):
            bad.append(f'本地构建产物目录在锚点/窗口内被写：{d}')

    # ⑤ 仓库 gradlew 的硬拦截标记：gradlew 存在却没标记＝执行口的墙被拆了
    gw = base0 / 'gradlew'
    if gw.is_file():
        try:
            head = gw.read_text(encoding='utf-8', errors='ignore')[:4000]
        except OSError:
            head = ''
        if GUARD_MARK not in head:
            bad.append(f'{gw} 顶部缺 F-107 硬拦截标记（执行口守卫被拆；重装见 bash data_scripts/install-build-shims.sh）')

    # ⑥ 机器级 shim：只在非 CI 环境判，CI 上本就不该有这些文件
    if not in_ci():
        bin_dir = home / '.local' / 'bin'
        missing = [n for n in SHIMS
                   if not (bin_dir / n).is_file() or not os.access(bin_dir / n, os.X_OK)]
        if missing:
            bad.append('裸命令拦截 shim 缺失/不可执行：' + ','.join(missing)
                       + '（跑 bash data_scripts/install-build-shims.sh 重装）')

    if bad:
        print('NO-LOCAL-BUILD: FAIL（违反 F-107 本地禁止编译）')
        for b in bad:
            print('  ' + b)
        return 1
    if _UNKNOWN:
        print('NO-LOCAL-BUILD: UNKNOWN（判不了项：%s；证据面缺失，不冒充 PASS）'
              % '；'.join(_UNKNOWN))
        return 2
    print('NO-LOCAL-BUILD: PASS（无编译进程/无锚点后构建痕迹/gradlew 守卫与 shim 均在位）')
    return 0


def _mk_repo(root: Path, guarded: bool) -> Path:
    """造夹具仓库：guarded=True 时 gradlew 带 F-107 标记。"""
    d = root / 'docs'
    d.mkdir(parents=True, exist_ok=True)
    # 锚点取当前时刻：机器上历史 daemon 日志早于锚点即不计，避免历史残留把好样本误红
    (d / '台账-本地编译违规.md').write_text(f'处置锚点 epoch={int(time.time())}\n', encoding='utf-8')
    gw = root / 'gradlew'
    gw.write_text(('#!/usr/bin/env sh\n# ' + GUARD_MARK + '\n' if guarded
                   else '#!/usr/bin/env sh\n'), encoding='utf-8')
    return root


def _mk_home(root: Path, with_shims: bool) -> Path:
    """造夹具 HOME：with_shims=True 时装齐四个可执行 shim。"""
    root.mkdir(parents=True, exist_ok=True)
    if with_shims:
        b = root / '.local' / 'bin'
        b.mkdir(parents=True, exist_ok=True)
        for n in SHIMS:
            p = b / n
            p.write_text('#!/usr/bin/env bash\nexit 86\n', encoding='utf-8')
            p.chmod(0o755)
    return root


def selftest() -> int:
    """四条通路都要跑到：好样本 PASS、构建产物 FAIL、守卫被拆 FAIL、shim 缺失 FAIL。
    ps 判据在自测里关掉——否则机器上真有人开 daemon 会把自测判红，掩盖夹具本身的结论。"""
    cases = []

    def run(tag: str, guarded: bool, with_shims: bool, expect: int):
        tmp = Path(tempfile.mkdtemp(prefix='no-local-build-selftest-'))
        try:
            repo = _mk_repo(tmp / 'repo', guarded)
            h = _mk_home(tmp / 'home', with_shims)
            rc = main(str(repo), home=h, check_ps=False)
            cases.append((tag, rc, expect, rc == expect))
        finally:
            shutil.rmtree(tmp, ignore_errors=True)

    run('好样本(守卫在+shim在)', True, True, 0)
    run('坏样本(gradlew 无守卫)', False, True, 1)
    run('坏样本(shim 缺失)', True, False, 1)

    # 构建产物通路：app/build 目录 mtime 晚于锚点
    tmp = Path(tempfile.mkdtemp(prefix='no-local-build-selftest-'))
    try:
        repo = _mk_repo(tmp / 'repo', True)
        h = _mk_home(tmp / 'home', True)
        (repo / 'app' / 'build').mkdir(parents=True)
        rc = main(str(repo), home=h, check_ps=False)
        cases.append(('坏样本(app/build 在锚点后被写)', rc, 1, rc == 1))
    finally:
        shutil.rmtree(tmp, ignore_errors=True)

    for tag, rc, expect, ok in cases:
        print(f'[selftest] {tag}: rc={rc} 期望={expect} -> {"OK" if ok else "FAIL"}')
    failed = [c for c in cases if not c[3]]
    if failed:
        print(f'[selftest] 失败 {len(failed)} 条')
        return 1
    print('[selftest] 四条通路全部通过，夹具已自删。')
    return 0


if __name__ == '__main__':
    if '--selftest' in sys.argv:
        sys.exit(selftest())
    sys.exit(main(sys.argv[1] if len(sys.argv) > 1 else '.'))
