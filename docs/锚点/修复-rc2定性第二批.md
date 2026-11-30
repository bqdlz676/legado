# 锚点卡 · rc2 定性第二批（18 处 EMPTY/ENV 分流）

路径：docs/锚点/修复-rc2定性第二批.md
规范：docs/规范-门禁退出码四态.md（第四节清单）
报告：docs/修复-rc2定性第二批-2026-11-30.md
回源：python3 -m py_compile data_scripts/check-apk-budget.py check-ci-green.py check-design-tokens.py check-gpu-contention.py check-package-trigger.py check-sky-colors.py check-visual-separation.py
回源：各改动脚本 --selftest 退出码 0（apk-budget / ci-green / design-tokens / gpu-contention / package-trigger / sky-colors / visual-separation）

类别：四态收敛第二批；rc=2 逐条定性；apk-budget 混合出口拆 ENV 3 / FAIL 1。

## 一、判定口径

- EMPTY(2)：输入通道正常跑完，集合为空，没有可验对象，不记失败。
- ENV(3)：通道断裂（缺文件/目录、凭据/网络不通、参数错、产物缺席），验不了，必须记失败。
- 判据只问一句：对象不存在/为空，还是存在但环境判不动。

## 二、改后回源锚点

- 留 2（EMPTY，8 处）：check-anchor-card.py:240；check-apk-budget.py:134；check-evidence.py:175；check-problem-finding.py:421；check-report-fields.py:332；check-test-corpus-honesty.py:556；check-triple-anchor.py:210；check-lock-rule.py:205（--help 用法出口，四态外）。
- 改 3（ENV，9 处）：check-apk-budget.py:152（缺文件/非文件）；check-ci-green.py:425（参数错）；check-design-tokens.py:274（拒覆写锁定契约）；check-design-tokens.py:281（源码根缺失）；check-gpu-contention.py:183（FileNotFoundError）；check-package-trigger.py:211（凭据缺失）；check-package-trigger.py:217（InfraError）；check-sky-colors.py:388（帧产物缺席）；check-visual-separation.py:113（范围不存在/非 .kt）。
- 拆分：check-apk-budget.py:154 超预算/0 字节维持 FAIL(1)；缺文件侧归 3。
- 判废：check-ci-green.py:267 是 rank() 排序优先级返回值，非退出码，不改。

## 三、消费端口径

- pre-push-check.sh run_step：rc=2 入 EMPTY_STEPS 不置 FAILED；rc=3 入 FAIL_STEPS 置 FAILED。
- rule-gate.sh：非零即 bad；唯一 rc=2 放行点 g67；g69 等 rc=3 走 UNVERIFIED skip，口径差已入队待裁。

## 四、登记项与边界

- 已入队：corpus-honesty / problem-finding 收集函数吞 git 异常成空集，ENV 被记 EMPTY（N1/N2）。
- 已入队：report-receipt.py:304/:324 两处 EMPTY 2 漏登规范清单（N2b）。
- 待裁：rule-gate rc=3 当 UNVERIFIED skip 与「ENV 必须记失败」口径差（N3）。
- 未跑编译链；未 git add/commit/push；未改 gate-levels.json 与 rule-gate.sh。
