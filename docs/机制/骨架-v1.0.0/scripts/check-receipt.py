#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""报告回执闸：每份声称完成的报告必须留下回执块，块内至少一类可回查痕迹（通用版）。

判什么（窄核心，宁窄勿宽）：
  一份报告必须在正文留下行首的回执块标题（标题文字由 config.json 的
  ``receipt_title`` 配置，默认「守则回执」），且块内至少命中一类可回查痕迹：
  指纹对（file.md=<sha256 前 12 位>）、文件:行号锚、文件::符号锚、commit: 提交锚、
  或仓内自检命令。只有标题头、没有任何可回查痕迹的空块，按「没有回执」判红。

边界：本闸只验「回执在不在、有没有可回查痕迹」，不验痕迹真伪（指纹是否现行、
引用是否回源命中）；那是细判闸的职责，本闸不重复造细判，也不放宽它。

退出码（四态口径）：
  0 PASS   全部待检报告合规；
  1 FAIL   有报告缺回执块，或回执块内无可回查锚点 / 命令；
  2 EMPTY  本轮无待检报告（合法空集，不判 PASS）；
  3 ENV    报告目录不存在 / 不可读等环境错误（不许按空集静默 PASS）。

用法：
  python3 scripts/check-receipt.py [报告文件...] [--config config.json]
  python3 scripts/check-receipt.py --selftest
"""
import argparse
import json
import re
import shutil
import sys
import tempfile
from pathlib import Path

# 块内可回查痕迹：任一命中即算「留下了可回查凭证」。
FINGERPRINT_RE = re.compile(r'[\w./-]+\.md\s*=\s*[0-9a-f]{12}')
FILE_LINE_RE = re.compile(
    r'[\w./-]+\.(?:md|kt|py|sh|xml|json|txt|gradle|js|ts|swift|java|rs|go|c|cpp|h)\s*:\s*\d+'
)
SYMBOL_RE = re.compile(r'[\w./-]+\.(?:kt|py|md|sh|xml|js|ts|swift|java)::\w+')
COMMIT_RE = re.compile(r'commit:[0-9a-f]{12,}')
COMMAND_RE = re.compile(r'python3?\s+[\w./-]+\.py')
TRACEABLE_RES = (FINGERPRINT_RE, FILE_LINE_RE, SYMBOL_RE, COMMIT_RE, COMMAND_RE)

FIXTURE_SUFFIX = '.fixture'


def kit_root() -> Path:
    return Path(__file__).resolve().parent.parent


def load_config(config_path: str | None):
    root = kit_root()
    path = Path(config_path) if config_path else root / 'config.json'
    if not path.is_file():
        raise EnvironmentError('配置文件不存在：%s' % path)
    try:
        cfg = json.loads(path.read_text(encoding='utf-8'))
    except json.JSONDecodeError as exc:
        raise EnvironmentError('配置 JSON 非法：%s（%s）' % (path, exc))
    return cfg, path.parent.resolve()


def mark_re(title: str) -> re.Pattern:
    """行首匹配回执块标题：兼容章节编号前缀（一、/ 13. / ① / 附：）与标题尾注。

    为什么行首匹配：散文句里提到回执四个字不算标块——子串匹配会被正文散文截断。
    """
    return re.compile(
        r'(?m)^[ \t#>*\-]*'
        r'(?:[一二三四五六七八九十百〇\d]+(?:\.\d+)?[、.）):]?\s*|[①-⑳]\s*|附：\s*)?'
        + re.escape(title) + r'块?'
        r'(?:[ \t:：（(][^\n]*)?$'
    )


def is_fixture(path: str) -> bool:
    norm = path.replace('\\', '/')
    return norm.endswith(FIXTURE_SUFFIX) or '/fixtures/' in norm or '/fixture/' in norm


def extract_block(text: str, marks: list[re.Match]) -> str:
    """从最后一处块标题行起截取回执块正文（含标题行）：截到下一个二级标题止，上限 21 行。

    取最后一处标记：正文先散文提及、末尾才是真块时，不应被前段散文截断。
    """
    tail = text[marks[-1].start():]
    block = '\n'.join(tail.splitlines()[:21])
    nxt = block.find('\n## ')
    if nxt >= 0:
        block = block[:nxt]
    return block


def judge(text: str, title: str) -> tuple[bool, str]:
    """单份报告判定。返回 (是否合规, 理由)。两条判据缺一即红。"""
    marks = list(mark_re(title).finditer(text))
    if not marks:
        return False, '缺「%s」块' % title
    block = extract_block(text, marks)
    if not any(r.search(block) for r in TRACEABLE_RES):
        return False, '回执块内无可回查锚点/命令（指纹、文件:行、符号锚、提交锚、脚本命令均未命中）'
    return True, '回执块存在且含可回查痕迹'


def check_file(path: Path, title: str, legacy_note: str | None) -> list[str]:
    if not path.is_file():
        return ['文件不存在：%s' % path]
    text = path.read_text(encoding='utf-8', errors='ignore')
    if legacy_note and legacy_note in text:
        return []
    ok, why = judge(text, title)
    return [] if ok else [why]


def scan(root: Path, cfg: dict) -> list[Path] | None:
    """列报告目录下待检报告；目录不可读返回 None（ENV）。"""
    report_dir = root / cfg.get('report_dir', 'reports')
    if not report_dir.is_dir():
        return None
    glob = cfg.get('report_glob') or '*.md'
    out: list[Path] = []
    for p in sorted(report_dir.iterdir()):
        if not p.is_file() or is_fixture(str(p)):
            continue
        if p.match(glob):
            out.append(p)
    return out


def main(argv: list[str], cfg: dict | None = None, root: Path | None = None) -> int:
    ap = argparse.ArgumentParser(description='报告回执闸（四态：0 通过 / 1 不合格 / 2 空集 / 3 环境错误）')
    ap.add_argument('--config', help='配置文件路径（默认 kit 根下 config.json）')
    ap.add_argument('--selftest', action='store_true', help='跑内置正/负样本自测')
    ap.add_argument('files', nargs='*', help='显式直判的报告文件；省略则扫描 report_dir')
    a = ap.parse_args(argv)

    if a.selftest:
        return selftest()

    if cfg is None:
        try:
            cfg, root = load_config(a.config)
        except EnvironmentError as exc:
            print('REPORT-RECEIPT: ENV —— %s' % exc)
            return 3
    assert root is not None

    title = cfg.get('receipt_title') or '守则回执'
    legacy_note = (cfg.get('legacy_note') or '').strip() or None

    positional = a.files
    if not positional:
        files = scan(root, cfg)
        if files is None:
            print('REPORT-RECEIPT: ENV（报告目录不存在或不可读，无法判定）')
            return 3
        if not files:
            print('EMPTY: 本轮无待检报告可判（空集不判 PASS）')
            return 2
    else:
        files = [Path(p) for p in positional]

    bad: list[tuple[Path, list[str]]] = []
    total = 0
    for f in files:
        if is_fixture(str(f)):
            continue
        total += 1
        probs = check_file(f, title, legacy_note)
        if probs:
            bad.append((f, probs))
            print('FAIL %s' % f)
            for w in probs:
                print('    %s' % w)
        else:
            print('PASS %s' % f)

    if total == 0:
        print('EMPTY: 待检路径均为夹具，无可判报告（空集不判 PASS）')
        return 2
    if bad:
        print('REPORT-RECEIPT: FAIL（%d 份中 %d 份缺回执或回执无可回查痕迹）'
              % (total, len(bad)))
        return 1
    print('REPORT-RECEIPT: PASS（%d 份报告均含回执块与可回查痕迹）' % total)
    return 0


# ---------- 自测 ----------

def _write(tmp: Path, rel: str, text: str) -> Path:
    p = tmp / rel
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(text, encoding='utf-8')
    return p


def selftest() -> int:
    ok_all = True
    title = '守则回执'

    # 正样本：回执块 + 指纹行 + 文件:行引用锚点 → PASS。
    good = tempfile.mkdtemp(prefix='receipt-selftest-')
    try:
        f = _write(Path(good), 'reports/ok.md',
                   '# 修复-good\n'
                   '守则回执：\n'
                   '- 指纹：demo/source-rules.md=c6806030a6d5\n'
                   '- 逐字引用：「正文只写在唯一事实源文件里。」（demo/source-rules.md:5）\n')
        ok, why = judge(f.read_text(encoding='utf-8'), title)
        if not ok:
            ok_all = False
            print('  SELFTEST FAIL 正样本应 PASS：%s' % why)
        else:
            print('[selftest] 正样本（回执块 + 指纹/文件:行锚点）PASS 通路 OK')
    finally:
        shutil.rmtree(good, ignore_errors=True)

    # 负样本一：完全缺块 → FAIL，理由为缺回执块。
    bad1 = tempfile.mkdtemp(prefix='receipt-selftest-')
    try:
        f = _write(Path(bad1), 'reports/no-block.md',
                   '# 修复-no-block\n只有一段正文，未贴任何阅读凭证。\n')
        ok, why = judge(f.read_text(encoding='utf-8'), title)
        if ok or title not in why:
            ok_all = False
            print('  SELFTEST FAIL 缺块样本应 FAIL：ok=%s why=%s' % (ok, why))
        else:
            print('[selftest] 负样本一（缺回执块）FAIL 通路 OK：%s' % why)
    finally:
        shutil.rmtree(bad1, ignore_errors=True)

    # 负样本二：有块标题，但块内只有散文，无任何可回查痕迹 → 空块判红。
    bad2 = tempfile.mkdtemp(prefix='receipt-selftest-')
    try:
        f = _write(Path(bad2), 'reports/empty-block.md',
                   '# 修复-empty-block\n守则回执：\n（本单已读守则，按要求执行。）\n')
        ok, why = judge(f.read_text(encoding='utf-8'), title)
        if ok or '可回查' not in why:
            ok_all = False
            print('  SELFTEST FAIL 空块样本应 FAIL：ok=%s why=%s' % (ok, why))
        else:
            print('[selftest] 负样本二（空块标题、无可回查痕迹）FAIL 通路 OK：%s' % why)
    finally:
        shutil.rmtree(bad2, ignore_errors=True)

    # 负样本三：回执字样只出现在散文句中，没有行首块标题 → 不得误判为有块。
    bad3 = tempfile.mkdtemp(prefix='receipt-selftest-')
    try:
        f = _write(Path(bad3), 'reports/prose.md',
                   '# 修复-prose\n报告末尾应写守则回执以便回查，但本单没有成行标题，'
                   '也没有任何锚点。\n')
        ok, why = judge(f.read_text(encoding='utf-8'), title)
        if ok:
            ok_all = False
            print('  SELFTEST FAIL 散文提及样本应 FAIL：ok=%s' % ok)
        else:
            print('[selftest] 负样本三（散文提及、非行首块标题）FAIL 通路 OK：%s' % why)
    finally:
        shutil.rmtree(bad3, ignore_errors=True)

    # 空集：空目录 → main() 退出码 2 EMPTY，不判 PASS。
    empty = tempfile.mkdtemp(prefix='receipt-selftest-empty-')
    try:
        cfg = {'report_dir': '.', 'report_glob': '*.md', 'receipt_title': title}
        import io
        buf = io.StringIO()
        old = sys.stdout
        sys.stdout = buf
        try:
            rc = main([], cfg=cfg, root=Path(empty))
        finally:
            sys.stdout = old
        if rc != 2 or 'EMPTY' not in buf.getvalue():
            ok_all = False
            print('  SELFTEST FAIL 空集应 rc=2 且报 EMPTY：rc=%s 输出=%r'
                  % (rc, buf.getvalue()))
        else:
            print('[selftest] 空集通路 OK：报 EMPTY、退出码 2，不判 PASS')
    finally:
        shutil.rmtree(empty, ignore_errors=True)

    # 环境错误：报告目录不存在 → main() 退出码 3 ENV，不许按空集放行。
    env = tempfile.mkdtemp(prefix='receipt-selftest-env-')
    try:
        cfg = {'report_dir': 'no-such-dir', 'report_glob': '*.md', 'receipt_title': title}
        import io
        buf = io.StringIO()
        old = sys.stdout
        sys.stdout = buf
        try:
            rc = main([], cfg=cfg, root=Path(env))
        finally:
            sys.stdout = old
        if rc != 3 or 'ENV' not in buf.getvalue():
            ok_all = False
            print('  SELFTEST FAIL 环境错误应 rc=3：rc=%s 输出=%r' % (rc, buf.getvalue()))
        else:
            print('[selftest] 环境错误通路 OK：报 ENV、退出码 3')
    finally:
        shutil.rmtree(env, ignore_errors=True)

    print('[selftest] 夹具已自删，自测' + ('通过。' if ok_all else '存在失败项。'))
    return 0 if ok_all else 1


if __name__ == '__main__':
    sys.exit(main(sys.argv[1:]))
