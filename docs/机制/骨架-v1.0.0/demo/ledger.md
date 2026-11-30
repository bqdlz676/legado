# demo 台账

**L1 · 示例：副本漂移修复** —— 已闭环
证据：`demo/copy-a.md`，提交 `abc1234`，复跑 `python3 scripts/sync-rules.py --check`

**L2 · 示例：报告缺回执块待补** —— 已入队
证据：`demo/reports/report-without-receipt.md:1`

**L3 · 示例：某门禁无负样本** —— 待裁
证据：`scripts/check-levels.py` 自测输出
