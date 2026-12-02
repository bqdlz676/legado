#!/usr/bin/env python3
"""守则回执机检（2026-11-26 事故五的产品）。

为什么要有它：守则写在文件里，只证明它存在；不证明任何人读过并照做。
本夜实测——三份必读早就有"写码方该跑哪些门禁""验收方该验哪些陷阱"，
而我同一天连犯四类错。用户原话："为什么即使写了也不是实际就读了"。

所以把"读过"变成可验事实：
  1) 报告头必须有「守则回执」块，贴你所读那份必读的 sha256 前 12 位；
     RULES 是全项目必读集合（总控/写码/验收/文档各按身份取自己那一份），
     不是每份报告都要读全四份；文件一改，旧指纹失效 → 逼重读，吃老本当场被抓。
  2) 至少三条「逐字引用」必须回源命中：可取自你所读必读文件或任务书点名的
     规则文件；子串比对在全集合内任一命中即可，不要求同出一份。
  3) 写明实际照做的条款编号。

用法：
  python3 data_scripts/check-onboarding.py            # 查本轮新增/改动的报告
  python3 data_scripts/check-onboarding.py --emit     # 打印当前指纹块，派单时贴进任务书
  python3 data_scripts/check-onboarding.py --audit    # 扫历史报告，列老账（不判 FAIL）
退出码：0 = 合规或无需检查；1 = 有报告缺回执 / 引用回源不到 / 指纹过期；3 = ENV（git status 等环境错误，拿不到改动范围，必须记失败）。
"""
# 只读判定不得抢 .git/index.lock：满槽并发下主控提交会被判据的 git status 撞锁。
# 为什么在脚本顶部设：GIT_OPTIONAL_LOCKS=0 让 git 放弃刷新索引（只读足够）。
import os as _os; _os.environ.setdefault('GIT_OPTIONAL_LOCKS', '0')
import contextlib
import fnmatch
import glob
import hashlib
import io
import os
import re
import shutil
import subprocess
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))

# 全项目必读集合（注意：不是"每份报告都要读全四份"）。每个代理按身份取自己那一份：
# total 总控 / writer 写码（子代理）/ verifier 验收 / doc 文档；回执块只贴自己所读
# 那份的指纹。判据只要求"至少一枚现行命中"，不要求把集合里四份全贴上。
RULES = {
    'total': 'docs/机制-总控必读.md',
    'writer': 'docs/机制-子代理必读.md',
    'verifier': 'docs/机制-验收代理必读.md',
    'doc': 'docs/机制-文档子代理必读.md',
    # 公共前提：本棒实战沉淀的工作方式样板。为什么进必读集：不进集就没人校验
    # 「到底读没读」，接棒方会只读自己那份机制文档，把踩过的坑再踩一遍。
    'model': 'docs/规范-工作模范样板.md',
}

# 只管「执行类」报告（写码/验收/实现/组装）：这些报告的结论会被拿去推代码或判收口。
# 机制/复盘/诊断/分析/规划属调度层自撰，本身就是规则来源，不要求给自己贴回执（防自指噪音）。
LEGACY_NOTE = '回执缺失（规则上线前交付，留档）'  # 旧报告豁免标记：必须在报告里明写并进台账，不许默免
REPORT_PATTERNS = ('docs/修复-*.md', 'docs/验收-*.md', 'docs/实现-*.md', 'docs/组装-*.md')

# 回归夹具目录/后缀：测试样本是资产，不与真报告混命名空间，门禁一律跳过（2026-11-26 追加）。
FIXTURE_DIR = 'data_scripts/fixtures'
FIXTURE_SUFFIX = '.fixture'


def is_fixture(path):
    return FIXTURE_DIR in path or path.endswith(FIXTURE_SUFFIX)


def sha12(path):
    full = os.path.join(ROOT, path)
    if not os.path.isfile(full):
        return None
    with open(full, 'rb') as fh:
        return hashlib.sha256(fh.read()).hexdigest()[:12]


def current_block():
    rows = ['守则回执：']
    fps = '；'.join('%s=%s' % (p, sha12(p)) for p in RULES.values() if sha12(p))
    rows.append('- 指纹：' + fps)
    rows.append('- 逐字引用 1：「…」（文件:行）')
    rows.append('- 逐字引用 2：「…」（文件:行）')
    rows.append('- 逐字引用 3：「…」（文件:行）')
    rows.append('- 适用条款：…（逐条写本单照做的条款）')
    return '\n'.join(rows)


def is_small_readonly_report(path):
    """只读/查证小单可只贴指纹：以报告首行或机器头声明为据。判据保守，拿不准就当需要完整回执。"""
    with open(path, encoding='utf-8', errors='ignore') as fh:
        head = ''.join(fh.readline() for _ in range(12))
    return ('查证' in head and '工具调用' in head and '≤10' in head)


def check_report(path):
    with open(path, encoding='utf-8', errors='ignore') as fh:
        text = fh.read()
    problems = []
    if LEGACY_NOTE in text:
        return []  # 旧报告留档豁免（报告内已明写并进台账）
    # 只认同「独占行首的块标记」（可带 # 与冒号），并在多处时取最后一次。
    # 为什么不是 find/rfind 直接搜子串：find 会被正文先出现的散文句截断（A06 踩到），
    # rfind 又会被回执之后的散文复述截断（A08 踩到）——两次都是同一根因：把散文里
    # 提到的词当块标记。行首匹配把「提到」与「标块」区分开，且对只有一处标记的
    # 既有报告行为不变；回归用例见 --selftest 的混合样本。
    # 2026-11-30 放宽入口（宁窄勿宽）：标题四字前可带章节编号前缀（`一、` `13.` `0.`
    # `①` `附：`），行尾可带括号注记（`守则回执（块）`）；前缀/后缀都被 `^` 与 `$`
    # 锁在同一独占行，散文句中段提到「守则回执」仍不构成标题——只放行编号与注记，
    # 不放行散文续句（见 A06/A08 回归样本）。
    import re as _re
    _mark_re = _re.compile(
        r'(?m)^[ \t#>*\-]*'
        r'(?:[一二三四五六七八九十百〇\d]+(?:[、.）)])?\s*|[①-⑳]\s*|附：\s*)?'
        r'守则回执'
        r'(?:[ \t:：]*(?:[（(][^）)\n]*[）)])?[ \t:：]*)?$')
    _marks = [m.start() for m in _mark_re.finditer(text)]
    idx = _marks[-1] if _marks else text.find('守则回执')
    if idx < 0:
        if LEGACY_NOTE in text:
            return []  # 规则上线前交付的旧报告：留档豁免（但必须在台账里挂号）
        return ['缺「守则回执」块']
    # 从标记行的下一行起算（标记行只有标题，不含指纹/引用），再截到下一个二级标题止：
    # 否则 ANCHOR-ACK 里的编号行会被当成"逐字引用"误判回源失败。
    _lines = text[idx:].splitlines()
    block = '\n'.join(_lines[1:21]).split('\n## ')[0]

    # 指纹：至少一枚与当前磁盘一致
    fps = dict(re.findall(r'(docs/机制-[^\s；;=]+\.md)\s*=\s*([0-9a-f]{6,})', block))
    ok_fp = 0
    stale = []
    for p, h in fps.items():
        cur = sha12(p)
        if cur and (cur.startswith(h[:12]) or h.startswith(cur[:12])):
            ok_fp += 1
        elif cur:
            stale.append('%s 磁盘=%s 报告=%s' % (p, cur, h))
    if not fps:
        problems.append('指纹行缺少正确格式（docs/机制-xxx.md=<sha256 前 12 位>）')
    elif ok_fp == 0:
        # 判死只在"一枚都对不上"时发生。为什么改：主控每轮会修订必读，
        # 旧规则是"任一枚过期即判死"，等于主控一改书就打挂全仓在用报告，
        # 逼着大家别再改守则——制度无法进化。现在要求"至少一枚现行命中"，
        # 过期项降为提示，报告仍须在下次修订时刷新。
        problems.append('指纹全部过期（须重读守则并刷新）：' + '；'.join(stale))

    # 逐字引用：至少 3 条，且必须回源命中
    quotes = re.findall(r'(?:逐字引用\s*\d+：|^\s*\d+\.\s*)(.+?)$', block, flags=re.M)
    quotes = [q for q in quotes if q.strip()]
    if len(quotes) < 3 and not is_small_readonly_report(os.path.join(ROOT, path)):
        problems.append('逐字引用不足 3 条（实际 %d）' % len(quotes))
    srcs = {}
    for p in RULES.values():
        full = os.path.join(ROOT, p)
        if os.path.isfile(full):
            srcs[p] = open(full, encoding='utf-8', errors='ignore').read()
    hit = 0
    for q in quotes:
        inner = re.search(r'[「“"](.+?)[」”"]', q)
        if not inner:
            problems.append('引用格式错（须用「」包住逐字原句）：%s' % q.strip()[:30])
            continue
        frag = inner.group(1).strip()
        if len(frag) < 6:
            problems.append('引用过短（<6 字），无法回源：%s' % frag)
            continue
        if any(frag in s for s in srcs.values()):
            hit += 1
        else:
            problems.append('引用回源失败（守则里找不到这句）：%s' % frag[:40])
    if quotes and hit == 0:
        problems.append('三条引用全部回源失败')

    # 适用条款位置放宽到全文：它是"照做了哪些条"的登记项，位置不影响可核对性；
    # 早期实现只认回执块 20 行内，导致写在文末「总控补录」里的合规报告被判死（假红）。
    if '适用条款' not in text and not is_small_readonly_report(os.path.join(ROOT, path)):
        problems.append('缺「适用条款」行（须写出本单实际照做的条款）')
    return problems


def changed_reports():
    """本轮有改动的回执报告；工作区干净时返回空列表（合法空集，走 PASS 通路）。
    git 不可用/退出码非零时返回 None：异常空集不许吞成"无改动"，由 main() 按 ENV rc=3 判红。"""
    try:
        proc = subprocess.run(['git', '-c', 'core.quotepath=false', 'status', '--porcelain'],
                              cwd=ROOT,
                              capture_output=True, text=True)
    except Exception:
        # git 未安装/不可执行（FileNotFoundError 等）：兜住异常返回 None，交调用方判 ENV。
        return None
    if proc.returncode != 0:
        # git 退出码非零：拿不到改动面，验不了；不许按"无改动"静默 PASS。
        return None
    out = proc.stdout
    files = []
    for row in out.splitlines():
        status, path = row[:2], row[3:].strip().strip('"')
        if is_fixture(path):
            continue
        if status.strip() and status[0] in 'AM?' and any(
                fnmatch.fnmatch(path, pat) for pat in REPORT_PATTERNS):
            files.append(path)
    return files


DATA_REPORT_PATTERNS = ('docs/数据-*.md', 'docs/写码-*.md')


def changed_data_reports():
    """返回本轮 git status 里新增/改动的数据件报告（相对路径）。
    为什么单列：数据件报告按规范只写三节（交付/证据/未验证），不写回执块，
    不能拿 onboarding 的回执判据去量它——那是口径错配，不是报告缺陷。"""
    try:
        # 必须关 quotepath：中文文件名默认被 git 转成 \346\225\260 八进制转义，
        # 与 glob 模式永远匹配不上（W317 撞出的第二层坑，第一层是 patterns 没覆盖 数据-*）。
        out = subprocess.run(['git', '-c', 'core.quotepath=false', 'status', '--porcelain'],
                             cwd=ROOT, capture_output=True, text=True, timeout=30).stdout
    except Exception:
        return []
    hits = []
    for line in out.splitlines():
        if len(line) < 4:
            continue
        status, path = line[:2], line[3:].strip().strip('"')
        if status.strip() and status[0] in 'AM?' and any(
                fnmatch.fnmatch(path, pat) for pat in DATA_REPORT_PATTERNS):
            hits.append(path)
    return hits


def audit_all():
    files = []
    for pat in REPORT_PATTERNS:
        files.extend(glob.glob(os.path.join(ROOT, pat)))
    bad = []
    for f in sorted(set(files)):
        rel = os.path.relpath(f, ROOT)
        if is_fixture(rel):
            continue
        probs = check_report(f)
        if probs:
            bad.append((rel, probs[0]))
    print('ONBOARD-AUDIT: %d 份报告缺回执或不合规（历史留档可批量补，见 Q-199）' % len(bad))
    for rel, why in bad[:40]:
        print('  %s -> %s' % (rel, why))
    return 0


def selftest() -> int:
    """双向自测：回执块（现行指纹 + 三条回源命中引用 + 适用条款）→ check_report 空问题 PASS；
    无回执块 → FAIL。做法：临时目录接管 ROOT，必读集合真身复制进副本后直接调生产 check_report()，
    指纹/回源/条款判据全走原函数；夹具不污染真实 docs。"""
    saved_root = ROOT

    good = tempfile.mkdtemp(prefix='onboarding-selftest-')
    try:
        gdocs = os.path.join(good, 'docs')
        os.makedirs(gdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(gdocs, os.path.basename(rel)))
        globals()['ROOT'] = good
        fp = sha12('docs/机制-子代理必读.md')
        # 三条引用逐字取自副本内子代理必读原句（行号见 grep 回源），长度 ≥6 字可回源；
        # 夹具示范「写码代理只读 writer 那一份」这条合法路径，不引用总控必读。
        quotes = [
            ('你不接追加任务；改完即交报告，不再等新指示。', 'docs/机制-子代理必读.md:12'),
            ('不许 add/commit/push/revert/checkout——提交由总控统一做。', 'docs/机制-子代理必读.md:13'),
            ('不许编造 sha、行号、计数、测试结果。', 'docs/机制-子代理必读.md:35'),
        ]
        lines = ['# 修复-selftest-good', '守则回执：',
                 f'- 指纹：docs/机制-子代理必读.md={fp}']
        for i, (q, loc) in enumerate(quotes, 1):
            lines.append(f'- 逐字引用 {i}：「{q}」（{loc}）')
        lines.append('- 适用条款：B2、C3、F8')
        rel_good = 'docs/修复-selftest-good.md'
        open(os.path.join(good, rel_good), 'w', encoding='utf-8').write('\n'.join(lines) + '\n')
        probs_good = check_report(os.path.join(good, rel_good))
        assert probs_good == [], f"合规回执应 PASS，probs={probs_good}"
        print('[selftest] 好样本（现行指纹 + 三条回源引用 + 适用条款）PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(good, ignore_errors=True)

    # 夹具二（2026-11-30 根治"必读逼供"）：写码代理只贴 writer 必读一枚指纹，三条
    # 引用全部取自 writer 必读，不碰总控/验收/文档三份 —— 这条路径必须判 PASS。
    # 为什么必须有：旧夹具全拿总控必读句子当样板，代理想过门禁最稳做法是把四份都读
    # 一遍；本用例锁死"只读一份"是合法路径，判据本身（至少一枚命中 / ≥3 条 / ≥6 字 /
    # 回源命中）一条不降，只是把"读哪份"从隐含全读改回按身份取自己那份。
    writer = tempfile.mkdtemp(prefix='onboarding-selftest-writer-')
    try:
        wdocs = os.path.join(writer, 'docs')
        os.makedirs(wdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(wdocs, os.path.basename(rel)))
        globals()['ROOT'] = writer
        fpw = sha12('docs/机制-子代理必读.md')
        wlines = ['# 修复-selftest-writer-only',
                  '守则回执：',
                  f'- 指纹：docs/机制-子代理必读.md={fpw}',
                  '- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:12）',
                  '- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）',
                  '- 逐字引用 3：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）',
                  '- 适用条款：R48 一次性；禁 git 写操作；编数字禁令']
        rel_w = 'docs/修复-selftest-writer-only.md'
        open(os.path.join(writer, rel_w), 'w', encoding='utf-8').write('\n'.join(wlines) + '\n')
        probs_w = check_report(os.path.join(writer, rel_w))
        assert probs_w == [], f"只读 writer 一份必读应 PASS，probs={probs_w}"
        print('[selftest] 写码代理样本（仅 writer 指纹 + 三条 writer 引用）PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(writer, ignore_errors=True)

    # 夹具三（A06 事故回归）：正文别处先出现「守则回执」四个字，末尾才是真回执块。
    # 为什么必须有这条：rfind 修法若被后人改回 find，这一条会立刻红，防止回退。
    mixed = tempfile.mkdtemp(prefix='onboarding-selftest-mixed-')
    try:
        mdocs = os.path.join(mixed, 'docs')
        os.makedirs(mdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(mdocs, os.path.basename(rel)))
        globals()['ROOT'] = mixed
        fpm = sha12('docs/机制-子代理必读.md')
        mlines = ['# 修复-selftest-mixed',
                  '交接说明：本单不改必读，守则回执见文末。',
                  '- 指纹：docs/机制-子代理必读.md=000000000000',
                  '',
                  '## 守则回执',
                  f'- 指纹：docs/机制-子代理必读.md={fpm}',
                  '- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:12）',
                  '- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）',
                  '- 逐字引用 3：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）',
                  '- 适用条款：B2、C3、F8']
        rel_m = 'docs/修复-selftest-mixed.md'
        open(os.path.join(mixed, rel_m), 'w', encoding='utf-8').write('\n'.join(mlines) + '\n')
        probs_m = check_report(os.path.join(mixed, rel_m))
        assert probs_m == [], f"正文提及+末尾真回执应 PASS，probs={probs_m}"
        print('[selftest] 混合样本（正文先提及、末尾真回执）PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(mixed, ignore_errors=True)

    # 夹具四（A08 事故回归）：真回执在前部，正文后段散文里又复述了一次「守则回执」四个字。
    # 为什么必须有：rfind 修法会被后段散文截断（A08 实测），行首标记匹配才能分开。
    tail = tempfile.mkdtemp(prefix='onboarding-selftest-tail-')
    try:
        tdocs = os.path.join(tail, 'docs')
        os.makedirs(tdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(tdocs, os.path.basename(rel)))
        globals()['ROOT'] = tail
        fpt = sha12('docs/机制-子代理必读.md')
        tlines = ['# 修复-selftest-tail',
                  '守则回执：',
                  f'- 指纹：docs/机制-子代理必读.md={fpt}',
                  '- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:12）',
                  '- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）',
                  '- 逐字引用 3：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）',
                  '- 适用条款：B2、C3、F8',
                  '',
                  '## 交接',
                  '本单的守则回执见报告开头，指纹取自当次 --emit。']
        rel_t = 'docs/修复-selftest-tail.md'
        open(os.path.join(tail, rel_t), 'w', encoding='utf-8').write('\n'.join(tlines) + '\n')
        probs_t = check_report(os.path.join(tail, rel_t))
        assert probs_t == [], f"回执在前+后段复述应 PASS，probs={probs_t}"
        print('[selftest] 尾部复述样本（回执在前、后段散文复述关键词）PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(tail, ignore_errors=True)

    bad = tempfile.mkdtemp(prefix='onboarding-selftest-')
    try:
        os.makedirs(os.path.join(bad, 'docs'), exist_ok=True)
        rel_bad = 'docs/修复-selftest-bad.md'
        # 坏样本：正文里完全不出现回执块关键词，命中 check_report 首条「缺块」判据（措辞也不许自带该子串，否则会被当成块内文本）
        open(os.path.join(bad, rel_bad), 'w', encoding='utf-8').write(
            '# 修复-selftest-bad\n只有正文，未贴任何阅读凭证。\n')
        globals()['ROOT'] = bad
        probs_bad = check_report(os.path.join(bad, rel_bad))
        assert probs_bad and any('守则回执' in p for p in probs_bad), \
            f"缺回执块应 FAIL，probs={probs_bad}"
        print('[selftest] 坏样本（缺守则回执块）FAIL 通路 OK：' + '；'.join(probs_bad))
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(bad, ignore_errors=True)

    # 夹具五（2026-11-30 标题入口回归）：章节编号/注记变体标题必须被认成块标题并 PASS。
    # 覆盖：中文序号 `一、`、阿拉伯序号 `13.`/`0.`、圈码 `①`、前缀 `附：`、后缀括号注记 `（块）`。
    titled = tempfile.mkdtemp(prefix='onboarding-selftest-titled-')
    try:
        tdocs = os.path.join(titled, 'docs')
        os.makedirs(tdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(tdocs, os.path.basename(rel)))
        globals()['ROOT'] = titled
        fpt = sha12('docs/机制-子代理必读.md')
        headers = ['## 一、守则回执', '## 13. 守则回执', '## 0. 守则回执',
                   '## ① 守则回执', '## 附：守则回执', '### 守则回执（块）']
        for i, head in enumerate(headers, 1):
            rel_t = 'docs/修复-selftest-title-%d.md' % i
            tlines = ['# 修复-selftest-title-%d' % i, head,
                      f'- 指纹：docs/机制-子代理必读.md={fpt}',
                      '- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:12）',
                      '- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）',
                      '- 逐字引用 3：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）',
                      '- 适用条款：B2、C3、F8']
            open(os.path.join(titled, rel_t), 'w', encoding='utf-8').write('\n'.join(tlines) + '\n')
            probs = check_report(os.path.join(titled, rel_t))
            assert probs == [], f"编号/注记标题 `{head}` 应 PASS，probs={probs}"
        print('[selftest] 编号/注记标题变体样本（一、/13./0./①/附：/（块））PASS 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(titled, ignore_errors=True)

    # 夹具六（2026-11-30 标题入口负样本）：空块、散文提及「守则回执」但无独占行标题，仍必须 FAIL。
    tneg = tempfile.mkdtemp(prefix='onboarding-selftest-tneg-')
    try:
        ndocs = os.path.join(tneg, 'docs')
        os.makedirs(ndocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(ndocs, os.path.basename(rel)))
        globals()['ROOT'] = tneg
        # 空块：有独占标题行，块内无指纹/引用/条款 → FAIL（判据不因"有标题"就放行空壳）。
        rel_empty = 'docs/修复-selftest-empty.md'
        open(os.path.join(tneg, rel_empty), 'w', encoding='utf-8').write(
            '# 修复-selftest-empty\n## 守则回执\n本段未贴指纹、引用与条款。\n')
        probs_empty = check_report(os.path.join(tneg, rel_empty))
        assert probs_empty, f"空回执块应 FAIL，probs={probs_empty}"
        # 散文提及：关键词只出现在正文句中，无独占行标题 → FAIL（行首匹配思路不许回退成 find）。
        rel_prose = 'docs/修复-selftest-prose.md'
        open(os.path.join(tneg, rel_prose), 'w', encoding='utf-8').write(
            '# 修复-selftest-prose\n交接说明：本单的守则回执在正文里被提到一句，但并未贴出真正的回执块。\n')
        probs_prose = check_report(os.path.join(tneg, rel_prose))
        assert probs_prose, f"散文提及不带块应 FAIL，probs={probs_prose}"
        print('[selftest] 空块/散文提及样本 FAIL 通路 OK：空块 %d 条；散文 %d 条'
              % (len(probs_empty), len(probs_prose)))
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(tneg, ignore_errors=True)

    # 夹具七（2026-11-30 旧判据不降回归）：四条判据逐条构造坏样本，必须仍判红。
    crit = tempfile.mkdtemp(prefix='onboarding-selftest-crit-')
    try:
        cdocs = os.path.join(crit, 'docs')
        os.makedirs(cdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(cdocs, os.path.basename(rel)))
        globals()['ROOT'] = crit

        def write_crit(name, body_lines):
            rel = 'docs/修复-selftest-%s.md' % name
            open(os.path.join(crit, rel), 'w', encoding='utf-8').write(
                '# 修复-selftest-%s\n' % name + '\n'.join(body_lines) + '\n')
            return check_report(os.path.join(crit, rel))

        q1 = '你不接追加任务；改完即交报告，不再等新指示。'
        q2 = '不许 add/commit/push/revert/checkout——提交由总控统一做。'
        q3 = '不许编造 sha、行号、计数、测试结果。'
        fpc = sha12('docs/机制-子代理必读.md')
        # 判据一：指纹至少一枚现行命中 —— 全部过期应判死。
        p_stale = write_crit('stale', [
            '守则回执：', '- 指纹：docs/机制-子代理必读.md=000000000000',
            f'- 逐字引用 1：「{q1}」（docs/机制-子代理必读.md:12）',
            f'- 逐字引用 2：「{q2}」（docs/机制-子代理必读.md:13）',
            f'- 逐字引用 3：「{q3}」（docs/机制-子代理必读.md:35）',
            '- 适用条款：B2、C3、F8'])
        assert any('指纹全部过期' in p for p in p_stale), f"指纹全过期应 FAIL，probs={p_stale}"
        # 判据二：逐字引用 ≥3 条 —— 只贴两条应判死。
        p_less = write_crit('less', [
            '守则回执：', f'- 指纹：docs/机制-子代理必读.md={fpc}',
            f'- 逐字引用 1：「{q1}」（docs/机制-子代理必读.md:12）',
            f'- 逐字引用 2：「{q2}」（docs/机制-子代理必读.md:13）',
            '- 适用条款：B2、C3'])
        assert any('逐字引用不足 3 条' in p for p in p_less), f"引用不足 3 条应 FAIL，probs={p_less}"
        # 判据三：片段 ≥6 字 —— 两字引用应判死。
        p_short = write_crit('short', [
            '守则回执：', f'- 指纹：docs/机制-子代理必读.md={fpc}',
            '- 逐字引用 1：「测试」（docs/机制-子代理必读.md:12）',
            f'- 逐字引用 2：「{q2}」（docs/机制-子代理必读.md:13）',
            f'- 逐字引用 3：「{q3}」（docs/机制-子代理必读.md:35）',
            '- 适用条款：B2、C3、F8'])
        assert any('引用过短' in p for p in p_short), f"短引用应 FAIL，probs={p_short}"
        # 判据四：引用回源命中 —— 守则里找不到的句子应判死。
        p_miss = write_crit('miss', [
            '守则回执：', f'- 指纹：docs/机制-子代理必读.md={fpc}',
            '- 逐字引用 1：「本段守则里绝不可能出现的虚构长句甲乙丙丁戊己庚」（docs/机制-子代理必读.md:12）',
            f'- 逐字引用 2：「{q2}」（docs/机制-子代理必读.md:13）',
            f'- 逐字引用 3：「{q3}」（docs/机制-子代理必读.md:35）',
            '- 适用条款：B2、C3、F8'])
        assert any('回源失败' in p for p in p_miss), f"回源失败应 FAIL，probs={p_miss}"
        print('[selftest] 旧判据负样本（指纹过期/引用<3/片段<6字/回源失败）FAIL 通路 OK')
    finally:
        globals()['ROOT'] = saved_root
        shutil.rmtree(crit, ignore_errors=True)

    # 夹具八（2026-11-30 文案一致性回归）：有问题样本走 main()，末行不许再出现
    # ONBOARD: PASS，退出码必须 1；干净样本对照：末行 PASS、rc=0。文案与 rc 同一 boolean。
    cons = tempfile.mkdtemp(prefix='onboarding-selftest-cons-')
    saved_changed = changed_reports
    saved_wired = check_model_wired
    saved_argv = sys.argv
    try:
        cdocs = os.path.join(cons, 'docs')
        os.makedirs(cdocs, exist_ok=True)
        for rel in RULES.values():
            shutil.copy(os.path.join(saved_root, rel), os.path.join(cdocs, os.path.basename(rel)))
        globals()['ROOT'] = cons
        rel_bad = 'docs/修复-selftest-cons-bad.md'
        open(os.path.join(cons, rel_bad), 'w', encoding='utf-8').write(
            '# 修复-selftest-cons-bad\n只有正文，未贴任何阅读凭证。\n')
        rel_good = 'docs/修复-selftest-cons-good.md'
        fpc = sha12('docs/机制-子代理必读.md')
        glines = ['# 修复-selftest-cons-good', '守则回执：',
                  f'- 指纹：docs/机制-子代理必读.md={fpc}',
                  '- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:12）',
                  '- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）',
                  '- 逐字引用 3：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）',
                  '- 适用条款：B2、C3、F8']
        open(os.path.join(cons, rel_good), 'w', encoding='utf-8').write('\n'.join(glines) + '\n')
        globals()['changed_reports'] = lambda: [rel_bad]
        globals()['check_model_wired'] = lambda: []
        sys.argv = [sys.argv[0]]
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc_bad = main()
        out_bad = buf.getvalue()
        assert rc_bad == 1, f"坏样本 main() rc 应为 1，实际 {rc_bad}"
        assert 'ONBOARD: PASS' not in out_bad, f"坏样本输出不许出现 ONBOARD: PASS：{out_bad}"
        assert 'ONBOARD: FAIL' in out_bad, f"坏样本应有 ONBOARD: FAIL 文案：{out_bad}"
        globals()['changed_reports'] = lambda: [rel_good]
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc_good = main()
        out_good = buf.getvalue()
        assert rc_good == 0 and 'ONBOARD: PASS' in out_good, \
            f"干净样本应 PASS rc=0：rc={rc_good} out={out_good}"
        # EMPTY 通路：本轮无报告改动且样板已接通（wired=[]）→ 双侧空集，EMPTY rc=2。
        # 反向边界：样板未接通（wired 非空）+ 无报告改动仍 FAIL rc=1，上方坏样本口径已覆盖。
        globals()['changed_reports'] = lambda: []
        globals()['check_model_wired'] = lambda: []
        buf = io.StringIO()
        with contextlib.redirect_stdout(buf):
            rc_empty = main()
        out_empty = buf.getvalue()
        assert rc_empty == 2, f"双侧空集应 EMPTY rc=2，实际 {rc_empty}"
        assert 'ONBOARD: EMPTY' in out_empty, f"空集应有 EMPTY 文案：{out_empty}"
        print('[selftest] EMPTY 通路（本轮无报告改动、样板已接通）空集 rc=2 出口 OK')
        print('[selftest] main() 文案一致性：坏样本 FAIL/rc=1 且无 PASS 文案；干净样本 PASS/rc=0 OK')
    finally:
        globals()['ROOT'] = saved_root
        globals()['changed_reports'] = saved_changed
        globals()['check_model_wired'] = saved_wired
        sys.argv = saved_argv
        shutil.rmtree(cons, ignore_errors=True)

    print('[selftest] 夹具已自删，双向自测通过。')
    return 0


MODEL_DOC = 'docs/规范-工作模范样板.md'


def check_model_wired():
    """校验「工作模范样板」真的被四份必读必读到了，而不是只躺在 docs 里。

    为什么要有这一条：把一份新规范加进 RULES 只保证「报告回执里能写它的指纹」，
    保证不了任何一份必读文档提到过它——接棒方照着自己那份必读开工，永远看不到它。
    适用条件：只校验「必读文档里出现该文件全路径」这一机械事实，不判内容深浅。
    """
    problems = []
    full = os.path.join(ROOT, MODEL_DOC)
    if not os.path.isfile(full):
        return ['必读样板文件缺失：%s' % MODEL_DOC]
    for key, rel in RULES.items():
        if rel == MODEL_DOC:
            continue
        src = open(os.path.join(ROOT, rel), encoding='utf-8', errors='ignore').read()
        if MODEL_DOC not in src:
            problems.append('%s 未引用 %s（接棒方照它开工就看不到样板）' % (rel, MODEL_DOC))
    return problems


def main():
    if '--selftest' in sys.argv:
        return selftest()
    args = sys.argv[1:]
    if '--emit' in args:
        print(current_block())
        return 0
    if '--audit' in args:
        return audit_all()
    wired = check_model_wired()
    for p in wired:
        print('FAIL %s' % p)
    files = changed_reports()
    if files is None:
        # ENV（rc=3）：git status 失败属环境/输入错误——拿不到改动范围，验不了；
        # 不能在空集上判 PASS，也不许按 EMPTY 放行。
        print('ONBOARD: FAIL（git status 执行失败，无法判定改动范围）')
        return 3
    if not files:
        # 2026-12-02 修（W317 撞出）：数据单报告按规范命名为 `数据-*`，三节结构里没有回执块，
        # 不在本闸覆盖面内；此时若直接判 EMPTY rc=2，acceptance-evidence 会把「口径不覆盖」误读成红。
        # 处理：认得出本轮确有数据件报告时打 N/A rc=0（不是 PASS、不是 FAIL），把裁定权留回数据闸三件。
        _data_changed = changed_data_reports()
        if _data_changed and not wired:
            print('ONBOARD: N/A（本轮仅有数据件报告 %d 份：onboarding 只覆盖 修复/验收/实现/组装，'
                  '数据件改由 DATA-CONTRACT / DATA-MANIFEST / UNRESOLVED-COMPLETENESS 三闸裁定）'
                  % len(_data_changed))
            return 0
        # 空集早返前必须先复核 wired：样板未接通是判据不满足，不能被"本轮无报告改动"绕过判红。
        if wired:
            print('ONBOARD: FAIL（必读样板未接通 %d 处；本轮无报告改动）' % len(wired))
            return 1
        # 双侧皆空＝本轮无可验报告对象，EMPTY rc=2；不判 PASS（假绿），也不记失败。
        print('ONBOARD: EMPTY（无可验对象：本轮无新增/改动报告）')
        return 2
    bad = 0
    for rel in files:
        probs = check_report(os.path.join(ROOT, rel))
        for p in probs:
            print('FAIL %s：%s' % (rel, p))
            bad += 1
    # 文案与退出码必须由同一个 boolean 决定：有 wired 或有 bad 即 FAIL，
    # 杜绝旧实现「逐条 FAIL 行 + ONBOARD: PASS 文案 + rc=1」的分叉（日志说通过、退出码失败）。
    failed = bool(wired) or bad > 0
    if failed:
        print('ONBOARD: FAIL（必读样板未接通 %d 处 + 报告问题 %d 处）' % (len(wired), bad))
        return 1
    print('ONBOARD: PASS（%d 份报告；样板已接通四份必读）' % len(files))
    return 0


if __name__ == '__main__':
    sys.exit(main())
