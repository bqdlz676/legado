#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""回执块存在性门禁（回执层机器化第一条，2026-11-30）。

判什么（窄核心，宁窄勿宽）：
  一份声称完成的报告，必须在正文留下「守则回执」块，且块内至少有一处可回查的
  锚点或命令；只有标题头、没有任何可回查痕迹的空块，按「没有回执」判红。
  依据：`docs/机制-守则回执规范.md:19`「只有汇报、没有回执的报告，一律视为未开工：
  门禁判 FAIL，不推」；规范第一节给出的回执块固定格式——指纹行、三条逐字引用（文件:行）、
  适用条款行。

为什么只判这两条（边界）：
  本闸只验「回执在不在、有没有可回查痕迹」，不验回执内容真伪。指纹是否取了当前磁盘
  sha12、三条引用是否回源命中、适用条款写没写、有没有「参考了/了解了」含糊词，属
  `data_scripts/check-onboarding.py` 的细判域；本闸不重复造细判，也不放宽它。回执格式
  过细的争议（如只读小单只贴指纹一行）本闸不判，避免误伤。

扫描规则：
  - 默认聚合 `git diff --name-only origin/main..HEAD` 与工作区未跟踪/改动报告的并集，
    只取 docs/ 顶层报告类 .md（前缀白名单见 REPORT_RE）；锚点卡（docs/锚点/）、
    回归夹具（data_scripts/fixtures/、*.fixture 后缀）跳过。
  - 命令行显式传入文件路径时绕开聚合，直判传入文件（同样跳过夹具/锚点卡）。

退出码四态（与既有门禁同口径）：
  0 PASS   全部待检报告合规；
  1 FAIL   有报告缺回执块，或回执块内无任何可回查锚点/命令；
  2 EMPTY  本轮无新增/改动报告（空集不判 PASS，没有可核验对象不等于合规）；
  3 ENV    git 不可用/退出码非零，拿不到改动范围，验不了（不许按空集静默 PASS）。

用法：
  python3 data_scripts/check-report-receipt.py            # 聚合扫描
  python3 data_scripts/check-report-receipt.py <file...> # 显式直判
  python3 data_scripts/check-report-receipt.py --selftest # 双向自测
"""
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent

# 报告类前缀白名单：只收「声称完成/处置」类执行报告；机制/规范/台账/索引/路线/反思/
# 任务书等调度层自撰件不在本闸域（防自指噪音，口径同 check-onboarding.py 的角色划分）。
REPORT_RE = re.compile(
    r'docs/(修复|验收|实现|组装|分析|诊断|复盘|复扫|复核|重判|修红|收口|补强|返工|'
    r'审计|CI核验|CI归因|门禁全量|机检|复验|排查|对账|巡检|清点)-[^/]*\.md$'
)

FIXTURE_DIR = 'data_scripts/fixtures'
FIXTURE_SUFFIX = '.fixture'

# 规则上线前交付的留档豁免标记（与 check-onboarding.py LEGACY_NOTE 同一串）：
# 报告内明写并在台账挂号的存量件，本闸不再判红；不许静默免，必须带此标记。
LEGACY_NOTE = '回执缺失（规则上线前交付，留档）'

# 回执块标题行：行首匹配（可带 # / > / - / * 列表前缀），兼容章节编号前缀
# （`一、` `13.` `0.` `①` `附：`）与标题尾部括号注记 / 同行命令。
# 为什么行首匹配：散文句里提到「守则回执」四个字不算标块
# （onboarding A06/A08 事故回归口径：find/rfind 子串匹配会被正文散文截断）。
MARK_RE = re.compile(
    r'(?m)^[ \t#>*\-]*'
    r'(?:[一二三四五六七八九十百〇\d]+(?:\.\d+)?[、.）):]?\s*|[①-⑳]\s*|附：\s*)?'
    r'守则回执块?'
    r'(?:[ \t:：（(][^\n]*)?$'
)

# 块内可回查痕迹：任一命中即算「留下了可回查凭证」。
# 1) 指纹对：docs/xxx.md=<sha256 前 12 位>（规范第一节指纹行形式）
FINGERPRINT_RE = re.compile(r'[\w./-]+\.md\s*=\s*[0-9a-f]{12}')
# 2) 文件:行号锚（含存量裸锚；证据锚规范 §二 的行号锚形式）
FILE_LINE_RE = re.compile(r'[\w./-]+\.(?:md|kt|py|sh|xml|json|txt|gradle)\s*:\s*\d+')
# 3) 符号锚 文件::符号（证据锚规范 §二 首选形式）
SYMBOL_RE = re.compile(r'[\w./-]+\.(?:kt|py|md|sh|xml)::\w+')
# 4) 提交锚 commit:sha（12 位以上）
COMMIT_RE = re.compile(r'commit:[0-9a-f]{12,}')
# 5) 可回查命令：python3 跑仓内脚本（报告贴出自检/门禁命令）
COMMAND_RE = re.compile(r'python3?\s+data_scripts/[\w./-]+\.py')

TRACEABLE_RES = (FINGERPRINT_RE, FILE_LINE_RE, SYMBOL_RE, COMMIT_RE, COMMAND_RE)


def is_fixture(path: str) -> bool:
    """回归夹具是测试资产，不按真报告判（口径同既有各闸）。"""
    return FIXTURE_DIR in path or path.endswith(FIXTURE_SUFFIX)


def is_anchor_card(path: str) -> bool:
    """docs/锚点/ 下是前置设计卡，本身不是报告（口径同 check-report-fields.py）。"""
    norm = path.replace('\\', '/')
    return '/锚点/' in norm or norm.startswith('docs/锚点/')


def _status_path(line: str) -> str:
    """解析 porcelain 行路径：重命名行 `R  old -> new` 取箭头右侧新路径；剥成对引号。"""
    body = line[3:].strip() if len(line) > 3 else ''
    if ' -> ' in body:
        body = body.split(' -> ', 1)[1].strip()
    return body.strip('"').strip("'")


def _git(args: list[str]) -> subprocess.CompletedProcess | None:
    """跑 git 子进程；git 未安装/退出码非零时返回 None，交上层按 ENV rc=3 判。"""
    try:
        return subprocess.run(
            ['git', '-c', 'core.quotepath=false'] + args,
            cwd=ROOT, capture_output=True, text=True,
            env={**os.environ, 'GIT_OPTIONAL_LOCKS': '0'},
        )
    except Exception:
        # FileNotFoundError/PermissionError 等：兜住异常，不许吞成「无改动」。
        return None


def aggregate_reports() -> list[str] | None:
    """聚合本轮待检报告：`origin/main..HEAD` diff 面 ∪ 工作区未跟踪/改动面。

    返回 None = git 不可用/工作区状态也拿不到（ENV，验不了）；返回空列表 = 合法空集（EMPTY）。
    diff 面非零退出（如本地仓无 `origin/main` 引用、浅克隆缺 ref）按降级处理：该来源视为
    空，继续用工作区状态聚合；只有 `git status` 本身也跑不起来才判 ENV。口径同
    check-problem-finding.py 对 rev-list 失败的容忍通路。
    必须带 `-c core.quotepath=false`：否则中文路径被转成八进制转义串，前缀正则匹配不到。
    """
    paths: set[str] = set()
    diff_proc = _git(['diff', '--name-only', 'origin/main..HEAD'])
    if diff_proc is not None and diff_proc.returncode == 0:
        for line in diff_proc.stdout.splitlines():
            p = line.strip().strip('"').strip("'")
            if p:
                paths.add(p)
    else:
        print('INFO: `git diff origin/main..HEAD` 不可用（缺 ref/浅克隆？），降级为只扫工作区改动面')
    work_proc = _git(['status', '--porcelain', '-uall'])
    if work_proc is None or work_proc.returncode != 0:
        return None
    for line in work_proc.stdout.splitlines():
        p = _status_path(line)
        if p:
            paths.add(p)
    out: list[str] = []
    for p in paths:
        p = os.path.normpath(p.replace('\\', '/')) if p else p
        if is_fixture(p) or is_anchor_card(p):
            continue
        if REPORT_RE.match(p) and (ROOT / p).is_file():
            out.append(p)
    return sorted(set(out))


def _extract_block(text: str, marks: list[re.Match]) -> str:
    """从最后一处块标题行起截取回执块正文（含标题行）：截到下一个二级标题止，上限 21 行。

    取最后一处标记：与 check-onboarding.py 同口径——正文先散文提及、末尾才是真块时，
    不应被前段散文截断；块内编号行也不应越界到后面的章节。标题行一并纳入痕迹扫描：
    既有报告存在 `守则回执：` 同行贴 `python3 ...` 命令的变体。
    """
    tail = text[marks[-1].start():]
    block = '\n'.join(tail.splitlines()[:21])
    nxt = block.find('\n## ')
    if nxt >= 0:
        block = block[:nxt]
    return block


def judge(text: str) -> tuple[bool, str]:
    """单份报告判定。返回 (是否合规, 理由)。

    判据一：正文存在行首的「守则回执」块标题；
    判据二：块内至少命中一类可回查痕迹（指纹对 / 文件:行 / 符号锚 / 提交锚 / 脚本命令）。
    两条缺一即红；痕迹真伪（指纹现行否、引用回源否）不在本闸判定域。
    """
    marks = list(MARK_RE.finditer(text))
    if not marks:
        return False, '缺「守则回执」块'
    block = _extract_block(text, marks)
    if not any(r.search(block) for r in TRACEABLE_RES):
        return False, '回执块内无可回查锚点/命令（指纹、文件:行、符号锚、提交锚、脚本命令均未命中）'
    return True, '回执块存在且含可回查痕迹'


def check(path: Path) -> list[str]:
    """读单份报告并返回问题列表；空列表 = 合规。留档豁免件直接放行。"""
    if not path.is_file():
        return ['文件不存在：%s' % path]
    text = path.read_text(encoding='utf-8', errors='ignore')
    if LEGACY_NOTE in text:
        return []
    ok, why = judge(text)
    return [] if ok else [why]


def selftest() -> int:
    """双向自测：必备三夹具 + 两条回归。
      正样本（合规回执块：指纹行 + 文件:行引用锚点）→ PASS；
      负样本一（完全缺块）→ FAIL，理由为「缺守则回执块」；
      空集夹具（临时迷你 git 仓，无报告）→ main() 退出码 2 EMPTY，不判 PASS；
      回归一：章节编号前缀标题（`## 一、守则回执`）必须被认成块标题；
      回归二：只有块标题、块内无可回查痕迹的空块 → FAIL。
    做法：临时目录接管 ROOT 后直接调生产 judge()/main()，判据全走原函数，夹具不污染真 docs。
    """
    saved_root = ROOT
    ok_all = True

    good = tempfile.mkdtemp(prefix='report-receipt-selftest-')
    try:
        os.makedirs(os.path.join(good, 'docs'), exist_ok=True)
        rel_good = 'docs/修复-selftest-good.md'
        open(os.path.join(good, rel_good), 'w', encoding='utf-8').write(
            '# 修复-selftest-good\n'
            '守则回执：\n'
            '- 指纹：docs/机制-子代理必读.md=c6806030a6d5\n'
            '- 逐字引用 1：「禁 git 写操作：不许 add/commit/push/revert/checkout」'
            '（docs/机制-子代理必读.md:13）\n'
            '- 适用条款：R48 一次性；R57 一条缺陷一单\n')
        globals()['ROOT'] = Path(good)
        ok, why = judge((Path(good) / rel_good).read_text(encoding='utf-8'))
        if not ok:
            ok_all = False
            print('  SELFTEST FAIL 正样本应 PASS：%s' % why)
        else:
            print('[selftest] 正样本（回执块 + 指纹/文件:行锚点）PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(good, ignore_errors=True)

    # 回归夹具：章节编号前缀标题（`## 一、守则回执`、`## 13. 守则回执`）必须被认成块标题。
    numbered = tempfile.mkdtemp(prefix='report-receipt-selftest-')
    try:
        os.makedirs(os.path.join(numbered, 'docs'), exist_ok=True)
        rel_n = 'docs/修复-selftest-numbered.md'
        open(os.path.join(numbered, rel_n), 'w', encoding='utf-8').write(
            '# 修复-selftest-numbered\n'
            '## 一、守则回执\n'
            '- 指纹：docs/机制-子代理必读.md=c6806030a6d5\n'
            '- 逐字引用 1：「禁 git 写操作：不许 add/commit/push/revert/checkout」'
            '（docs/机制-子代理必读.md:13）\n')
        globals()['ROOT'] = Path(numbered)
        ok, why = judge((Path(numbered) / rel_n).read_text(encoding='utf-8'))
        if not ok:
            ok_all = False
            print('  SELFTEST FAIL 编号前缀标题样本应 PASS：%s' % why)
        else:
            print('[selftest] 回归样本（`## 一、守则回执` 编号前缀标题）PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(numbered, ignore_errors=True)

    bad_no_block = tempfile.mkdtemp(prefix='report-receipt-selftest-')
    try:
        os.makedirs(os.path.join(bad_no_block, 'docs'), exist_ok=True)
        rel_bad = 'docs/修复-selftest-noblock.md'
        open(os.path.join(bad_no_block, rel_bad), 'w', encoding='utf-8').write(
            '# 修复-selftest-noblock\n只有一段正文，未贴任何阅读凭证。\n')
        globals()['ROOT'] = Path(bad_no_block)
        ok, why = judge((Path(bad_no_block) / rel_bad).read_text(encoding='utf-8'))
        if ok or '守则回执' not in why:
            ok_all = False
            print('  SELFTEST FAIL 缺块样本应 FAIL：ok=%s why=%s' % (ok, why))
        else:
            print('[selftest] 负样本一（缺守则回执块）FAIL 通路 OK：%s' % why)
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(bad_no_block, ignore_errors=True)

    bad_empty_block = tempfile.mkdtemp(prefix='report-receipt-selftest-')
    try:
        os.makedirs(os.path.join(bad_empty_block, 'docs'), exist_ok=True)
        rel_bad2 = 'docs/修复-selftest-emptyblock.md'
        # 坏样本二：有块标题，但块内只有散文，无指纹/锚点/命令 → 空块按没有回执判红。
        open(os.path.join(bad_empty_block, rel_bad2), 'w', encoding='utf-8').write(
            '# 修复-selftest-emptyblock\n'
            '守则回执：\n'
            '（本单已读守则，按要求执行。）\n')
        globals()['ROOT'] = Path(bad_empty_block)
        ok, why = judge((Path(bad_empty_block) / rel_bad2).read_text(encoding='utf-8'))
        if ok or '可回查' not in why:
            ok_all = False
            print('  SELFTEST FAIL 空块样本应 FAIL：ok=%s why=%s' % (ok, why))
        else:
            print('[selftest] 负样本二（空块标题、无可回查痕迹）FAIL 通路 OK：%s' % why)
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(bad_empty_block, ignore_errors=True)

    # 空集夹具：临时迷你 git 仓，无任何报告文件 → main() 应返 EMPTY rc=2，不判 PASS。
    empty = tempfile.mkdtemp(prefix='report-receipt-selftest-empty-')
    try:
        subprocess.run(['git', 'init', '-q'], cwd=empty, capture_output=True, text=True)
        subprocess.run(['git', 'config', 'user.email', 'selftest@example.com'],
                       cwd=empty, capture_output=True, text=True)
        subprocess.run(['git', 'config', 'user.name', 'selftest'],
                       cwd=empty, capture_output=True, text=True)
        globals()['ROOT'] = Path(empty)
        found = aggregate_reports()
        if found != []:
            ok_all = False
            print('  SELFTEST FAIL 空仓聚合应返回空列表，实得：%s' % found)
        buf = __import__('io').StringIO()
        old_stdout = sys.stdout
        sys.stdout = buf
        try:
            rc_empty = main([])
        finally:
            sys.stdout = old_stdout
        if rc_empty != 2 or 'EMPTY' not in buf.getvalue():
            ok_all = False
            print('  SELFTEST FAIL 空集应 rc=2 且报 EMPTY：rc=%s 输出=%r'
                  % (rc_empty, buf.getvalue()))
        else:
            print('[selftest] 空集通路 OK：报 EMPTY、退出码 2，不判 PASS')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(empty, ignore_errors=True)

    print('[selftest] 夹具已自删，双向自测' + ('通过。' if ok_all else '存在失败项。'))
    return 0 if ok_all else 1


def main(argv: list[str]) -> int:
    if '--selftest' in argv:
        return selftest()
    paths = [a for a in argv if not a.startswith('-')]
    if not paths:
        files = aggregate_reports()
        if files is None:
            # ENV（rc=3）：git 拿不到改动范围，验不了；不能在空集上判 PASS，也不许按 EMPTY 放行。
            print('REPORT-RECEIPT: FAIL（git 执行失败，无法判定改动范围）')
            return 3
        paths = files
    if not paths:
        print('EMPTY: 本轮无新增/改动报告可判（空集不判 PASS）')
        return 2

    bad: list[tuple[str, list[str]]] = []
    total = 0
    for p in paths:
        if is_fixture(p) or is_anchor_card(p):
            continue
        total += 1
        full = Path(p) if os.path.isabs(p) else ROOT / p
        probs = check(full)
        if probs:
            bad.append((p, probs))
            print('FAIL %s' % p)
            for w in probs:
                print('    %s' % w)
        else:
            print('PASS %s' % p)
    if total == 0:
        # 显式传入的路径全是夹具/锚点卡：没有可判对象，按 EMPTY 口径处理。
        print('EMPTY: 待检路径均为夹具/锚点卡，无可判报告（空集不判 PASS）')
        return 2
    if bad:
        print('REPORT-RECEIPT: FAIL（%d 份，%d 份缺回执或回执无可回查痕迹）'
              % (total, len(bad)))
        return 1
    print('REPORT-RECEIPT: PASS（%d 份报告均含守则回执块）' % total)
    return 0


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
