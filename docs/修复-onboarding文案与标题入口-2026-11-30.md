# 修复-onboarding 文案与标题入口（2026-11-30）

## 一、任务与范围

- 目标脚本：`data_scripts/check-onboarding.py`（守则回执机检）。
- 两处外壳缺陷：① 有报告问题时末行仍打 `ONBOARD: PASS` 但退出码为 1（文案假绿）；② 块标题正则只认裸「守则回执」，把带章节编号/注记的真实标题判成缺块（入口假红）。
- 硬约束：只改这一个脚本；指纹现行命中、引用 ≥3 条、片段 ≥6 字、回源命中四条判据一条不降；不跑 gradlew/gradle/javac/kotlinc；不 git add/commit/push。

## 二、改动清单（文件:行 + before/after）

### 缺陷一：文案假绿（`data_scripts/check-onboarding.py:565-578`）

before（旧 main 尾部，文案与退出码分叉）：

```python
    bad = 0
    for rel in files:
        probs = check_report(os.path.join(ROOT, rel))
        for p in probs:
            print('FAIL %s：%s' % (rel, p))
            bad += 1
    if wired:
        print('ONBOARD: FAIL（必读样板未接通 %d 处 + 报告问题 %d 处）' % (len(wired), bad))
        return 1
    print('ONBOARD: PASS（%d 份报告；样板已接通四份必读）' % len(files))
    return 0 if bad == 0 else 1
```

分叉根因：`wired` 为空但 `bad > 0` 时，不进 FAIL 分支，末行无条件打 PASS 文案，最后才由 `return 0 if bad == 0 else 1` 返 1 —— 日志说通过、退出码失败。

after（同一 boolean 决定文案与退出码）：

```python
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
```

修法要点：`failed` 同时喂给分支条件与退出码；FAIL 分支返 1，落出分支即返 0，不再有第二条独立的 rc 推导通路。空集早返分支（`:558-563`）原本就是同一 boolean，未动。

### 缺陷二：标题入口假红（`data_scripts/check-onboarding.py:103-110`）

before（旧正则，只认裸词 + 尾随冒号/空白）：

```python
    _marks = [m.start() for m in _re.finditer(r'(?m)^[ \t#>*\-]*守则回执[ \t:：]*$', text)]
```

after（放行编号前缀与括号注记，仍锁独占行）：

```python
    _mark_re = _re.compile(
        r'(?m)^[ \t#>*\-]*'
        r'(?:[一二三四五六七八九十百〇\d]+(?:[、.）)])?\s*|[①-⑳]\s*|附：\s*)?'
        r'守则回执'
        r'(?:[ \t:：]*(?:[（(][^）)\n]*[）)])?[ \t:：]*)?$')
    _marks = [m.start() for m in _mark_re.finditer(text)]
```

放行形态（前缀三选一，均可缺省）：

- 中文序号：`一、` `二、` …；阿拉伯序号：`13.` `0.`；圈码：`①`；前缀：`附：`。
- 行尾括号注记：`守则回执（块）`。

不收窄也不放宽的边界：`^`/`$` 仍把整行锁死；散文句中段提到「守则回执」（如 `交接说明：本单的守则回执见文末。`）不构成标题；编号后夹带别的词、标题后接散文续句均不匹配（见第五节反例）。

## 三、grep 回证

```
$ grep -n "failed = bool(wired)\|_mark_re\|import contextlib\|import io" data_scripts/check-onboarding.py
22:import contextlib
26:import io
105:    _mark_re = _re.compile(
110:    _marks = [m.start() for m in _mark_re.finditer(text)]
573:    failed = bool(wired) or bad > 0
```

```
$ grep -n "ONBOARD: PASS\|ONBOARD: FAIL" data_scripts/check-onboarding.py
556:        print('ONBOARD: FAIL（git status 执行失败，无法判定改动范围）')
561:            print('ONBOARD: FAIL（必读样板未接通 %d 处；本轮无报告改动）' % len(wired))
563:        print('ONBOARD: PASS（本轮无报告改动）')
575:        print('ONBOARD: FAIL（必读样板未接通 %d 处 + 报告问题 %d 处）' % (len(wired), bad))
577:    print('ONBOARD: PASS（%d 份报告；样板已接通四份必读）' % len(files))
```

旧分叉语句 `return 0 if bad == 0 else 1` 已清零：

```
$ grep -n "return 0 if bad" data_scripts/check-onboarding.py
（无命中）
```

编译检查：`python3 -m py_compile data_scripts/check-onboarding.py` 通过（COMPILE_OK）。

## 四、为什么判据不受影响

两处修复都在「呈现层」与「入口识别层」，判据本体（`check_report` 内指纹/引用/长度/回源）一行未改：

1. 指纹至少一枚现行命中：`:131-136`（`ok_fp == 0` 才判死）逻辑未动；夹具七 `stale` 样本贴过期指纹 `000000000000`，仍判「指纹全部过期」。
2. 逐字引用 ≥3 条：`:143` 计数未动；夹具七 `less` 样本只贴两条，仍判「逐字引用不足 3 条」。
3. 片段 ≥6 字：`:157` 长度闸未动；夹具七 `short` 样本贴两字引用「测试」，仍判「引用过短」。
4. 引用回源命中：`:160-164` 子串回源未动；夹具七 `miss` 样本贴守则里不存在的长句，仍判「回源失败」。

标题正则只改变「块从哪一行起算」；块内指纹、引用、条款的核对代码与阈值原样保留。文案修复只改末行措辞与 rc 汇总，不触碰任何单份报告的问题判定。

## 五、二阶三阶影响、反例与边界

二阶影响：`main()` 的 rc 汇总从「wired 单独判 + bad 二次推导」改为单 boolean；调用方（rule-gate.sh / pre-push 链路）只看退出码，行为上更诚实——以前 bad>0 时 rc 本来就是 1，本次只把日志对齐到 rc，不改变任何既有的放行/拦截结论。

反例与边界（逐条推演）：

- 散文提及不带块：`交接说明：本单的守则回执在正文里被提到一句……` 正则不命中，仍走既有 `text.find` 兜底并判问题（夹具六 `prose` 样本 FAIL）。
- 空块：有独占标题行但块内无指纹/引用/条款，夹具六 `empty` 样本判 3 条问题 FAIL，不会因「有标题」放行空壳。
- 多级编号 `## 13.1 守则回执`：本正则只认单段序号，不命中；属已知边界，未在本单放宽（见新发现问题）。
- 标题编号与关键词之间夹词（`## 一、开工守则回执（……）`）、关键词后裸接「块」字（`## 二、守则回执块`）：本单未放行，行为与旧版一致，留待裁决。
- 括号注记内含换行：后缀组 `[^\n]` 拦住，不跨行吞正文。
- ENV 出口（git status 失败 rc=3）与空集早返分支未改，三态退出码语义保持不变。

认知成本：新增一个编译后的正则常量 `_mark_re` 与两个夹具辅助导入（`contextlib`、`io`）；无新增抽象层，接手人读正则注释即可看懂放行范围。

## 六、selftest 完整输出

命令：`python3 data_scripts/check-onboarding.py --selftest`，退出码 0。

```
[selftest] 好样本（现行指纹 + 三条回源引用 + 适用条款）PASS 通路 OK
[selftest] 写码代理样本（仅 writer 指纹 + 三条 writer 引用）PASS 通路 OK
[selftest] 混合样本（正文先提及、末尾真回执）PASS 通路 OK
[selftest] 尾部复述样本（回执在前、后段散文复述关键词）PASS 通路 OK
[selftest] 坏样本（缺守则回执块）FAIL 通路 OK：缺「守则回执」块
[selftest] 编号/注记标题变体样本（一、/13./0./①/附：/（块））PASS 通路 OK
[selftest] 空块/散文提及样本 FAIL 通路 OK：空块 3 条；散文 3 条
[selftest] 旧判据负样本（指纹过期/引用<3/片段<6字/回源失败）FAIL 通路 OK
[selftest] main() 文案一致性：坏样本 FAIL/rc=1 且无 PASS 文案；干净样本 PASS/rc=0 OK
[selftest] 夹具已自删，双向自测通过。
```

夹具对照任务书要求：

- 编号/注记变体 PASS：`## 一、守则回执`、`## 13. 守则回执`、`## 0. 守则回执`、`## ① 守则回执`、`## 附：守则回执`、`### 守则回执（块）` 共 6 例（夹具五）。
- 负样本 FAIL：缺块（既有坏样本）、空块、散文提及不带块（夹具六）。
- 文案一致性：坏样本走 `main()`，输出无 `ONBOARD: PASS`、rc=1；干净样本对照 rc=0 且含 PASS 文案（夹具八）。
- 旧判据负样本：指纹过期 / 引用 <3 / 片段 <6 字 / 回源失败四例均判红（夹具七）。

## 七、真跑结论

命令：`python3 data_scripts/check-onboarding.py`（对现仓工作区，最终一轮）。

```
ONBOARD: PASS（3 份报告；样板已接通四份必读）
RC=0
```

改动面 3 份：本单报告 `docs/修复-onboarding文案与标题入口-2026-11-30.md`、在飞他单 `docs/实现-回执闸入册与接CI-2026-11-30.md`、在飞他单 `docs/验收-g64批M02-2026-11-30.md`；逐份 `check_report` 均返回空问题集，样板已接通，文案与退出码一致（PASS/0）。`--audit` 扫历史 255 份老账（指纹过期为主），audit 口径不判 FAIL，属存量留档批量刷新事项，非本单入口问题。

抽样回证：现存带编号标题的 `docs/修复-B6-03-发现页VM编排.md`（`## 一、守则回执`）、`docs/修复-B6-04-令牌动效吸收.md`（`## ① 守则回执`）、`docs/修复-g65消费方反查.md`（`## 七、守则回执`）、`docs/审计-已入库提交质量-2026-11-29.md`（`## 附：守则回执`），旧正则会判「缺块」；改后块被正确识别，剩余问题仅为存量指纹过期（真实判据，非入口假红）。

## 新发现问题

- 【待裁】`docs/修复-Sheet判据与反查索引.md:19` 标题为 `## 一、开工守则回执（㊽ 三段：……）`：编号与关键词之间夹了「开工」二字，本正则未放行；是否兼容夹词形态需总控裁决。
- 【待裁】`docs/修复-组件七态与缺件补齐.md:23` 标题为 `## 二、守则回执块`：关键词后裸接「块」字（非括号注记），本正则未放行；与姊妹脚本 `守则回执块?` 的宽松度是否对齐需裁决。
- 【待裁】多级章节编号（如 `## 13.1 守则回执`）本正则不匹配；现仓未发现该写法，若后续出现需再放宽。
- 【已入队】`--audit` 列 255 份历史报告指纹过期（存量老账）；按制度 audit 不判 FAIL，留待批量刷新指纹，非本单范围。
- 【已处置】工作区中 `check-readonly-setter.py`、`check-report-fields.py`、`docs/派单台账.md`、`docs/派单队列.md` 及 verify.yml / gate-levels.json / rule-gate.sh 等未提交改动属其他在飞单据，本单未读未改未提交。

## 八、未验证项

- 未跑云端 CI、未真机构建（本单为纯静态 Python 机检脚本，沙箱禁本地编译；未跑 gradlew/gradle/javac/kotlinc）。
- 未调用姊妹脚本 `check-report-receipt.py`，其正则仅作思路参考，未复制代码。
- 并发避让：本单工作区存在其他在飞单据的未提交改动；本单只写 `data_scripts/check-onboarding.py` 一个文件，未触碰他人改动。

## 九、本单实读文件清单

- `data_scripts/check-onboarding.py`（本单修复本体，通读）。
- `data_scripts/check-report-receipt.py`（仅参考标题正则思路：`:59-68`，未改未调）。
- `docs/机制-子代理必读.md`（本棒必读，逐字引用来源）。
- `docs/机制-证据锚规范.md`（任务书点名参考）。
- 未读：`docs/机制-总控必读.md` §1–§20（按硬约束豁免）。

## 守则回执：

- 指纹：docs/机制-子代理必读.md=393f2d9f249f
- 逐字引用 1：「你不接追加任务；改完即交报告，不再等新指示。」（docs/机制-子代理必读.md:12）
- 逐字引用 2：「不许 add/commit/push/revert/checkout——提交由总控统一做。」（docs/机制-子代理必读.md:13）
- 逐字引用 3：「不许编造 sha、行号、计数、测试结果。」（docs/机制-子代理必读.md:35）
- 适用条款：R57 一条缺陷一单（只修本单两处外壳）；禁 git 写操作（未 add/commit/push）；禁本地编译；文件域独占（只碰 check-onboarding.py）；改完先 grep 回证再报完成。
