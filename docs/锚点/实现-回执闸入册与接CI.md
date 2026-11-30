# 锚点卡 · 回执闸入册与接CI（g84，2026-11-30）

> 实现报告 `docs/实现-回执闸入册与接CI-2026-11-30.md`；卡内行号可回源三份配置本体与 `check-report-receipt.py`。

## 一、事实锚点

- 登记条目：`data_scripts/gate-levels.json:1249-1265`，id `g84`，name「报告守则回执块存在性」，script `check-report-receipt.py`，level `audit`，nature `bad`，scope `docs-report-receipt`。
- 补偿渠道：`full_gate_round` + `closing_report_check`（均在册）；note：存量清完后评估升 blocking。
- 执行块：`data_scripts/rule-gate.sh:1009-1019`；`gate_active g84` 开关；rc=0 ok / rc=2 EMPTY 提示不记失败 / rc=3 UNVERIFIED 跳过 / 其余 bad。
- CI 接线：`.github/workflows/verify.yml:1200`，`run_script g84 报告守则回执 python3 data_scripts/check-report-receipt.py`，追加进既有 `gate-report-ab` job（未新建 job）；`:1210` 接线范围改 A 组 8 + B 组 22。
- 分级口径：audit 只报告不阻断；`--blocking-only` 跳过；四态 0 PASS / 1 FAIL / 2 EMPTY / 3 ENV。

## 二、存量红项结论（本单复跑快照）

- 复跑：`python3 data_scripts/check-report-receipt.py`，123 份，PASS 106 / FAIL 17，rc=1。
- 基线 19 份：真缺块 16（散文提及子类 5）、空块 1、标题变体误判 0、其他 0、复跑转绿 2。
- 处置：入队补 9、待裁 8、判废 0、已闭环 2；明细逐份见实现报告 §5.2。
- 红线：未批量补回执块、未批量挂留档豁免标记。

## 三、验证与边界

- 四项验证：json 加载通过；`bash -n` 通过；yaml safe_load 通过；`--selftest` rc=0。
- 边界：只验「块在 + 可回查痕迹在」；指纹现行/引用回源归 `check-onboarding.py`；锚点漂移归 `check-drift.py`。
- 待验证：云端 CI run 实跑输出与 `合计` 四态计数待下一轮 artifact 回看；未跑编译/单测/真机。
- 交接：g82/g83 引用未注册渠道 `manual_recheck`（预存在缺陷），归分级表维护批次处理。
