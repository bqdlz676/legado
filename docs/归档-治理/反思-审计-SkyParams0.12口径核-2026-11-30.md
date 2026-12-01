锚点卡：docs/锚点/审计-SkyParams0.12口径核-2026-11-30.md

# 反思 · 审计 SkyParams 0.12f 口径核（Q-740，2026-11-30）

总结论：PASS（只读审计零改动；三方案 A/B/C 挂待裁，交总控拍板）。

## 守则回执

- 指纹：docs/机制-子代理必读.md=393f2d9f249f；docs/机制-文档子代理必读.md=1ff00f6633c3
- 逐字引用 1：「**禁本地编译**：不许跑 gradle / kotlinc / assemble。编译只在云端 CI 发生。」（docs/机制-子代理必读.md:14）
- 逐字引用 2：「**文件域独占**：只碰任务书白名单里的文件；工作区里别人未提交的改动（`git status` 里不是你的）**不许删、不许改、不许提交**。」（docs/机制-子代理必读.md:15）
- 适用条款：只读审计单，未跑编译、未碰他人未提交改动；结论推断处已在第 3 节标注未证实项。

## 1. 做了什么

在基线 HEAD `3b476e05` 上只读核对 `SkyParams.kt:203` `SHEET_CLOSE_THRESHOLD_RATIO=0.12f` 与 `ComponentPalette.kt:144` `SHEET_LOW_OVERSHOOT=0.12f` 是否同源；零代码改动，产出主报告、锚点卡、本反思三份文件。结论：生产层零消费（测试钉值 1 处），不能判定语义同源，三方案挂待裁交总控。

## 2. 踩的坑 / 教训

- 全仓 grep 必须排除 `app/build/` KSP 缓存：第一次不带过滤的 grep 命中 131K 字符符号表缓存，淹没真实引用点；正确做法是限定 `app/src core/src docs data_scripts` 并带 `--include`。
- 规格摘引文必须现场带行号重跑 `awk NR` 核对：凭前一次 sed 记忆誊抄时，条目 20 的措辞与行号映射都漂了一次，回源重抄才纠正。行号锚点不能凭记忆落。
- 「零生产消费」要和「零引用」分开陈述：本常数有 1 处测试钉值断言，汇报时若笼统说「零引用」会误导删除判断。

## 3. 我可能判断错的地方（改坏推演：哪些结论若被推翻会影响裁决）

- 「不能判定同源」是证据缺口下的保守结论：若后续接线单写出星空层判定式，或规格补注公式，结论可能被推翻为同源 / 不同源。
- 同族常数「仅测试钉值」的范围，只核了本报告点名的几个 Sheet 常数；`SkyParams.kt` 其余常数未逐个 sweep，可能还有未消费项。
- 规格第 25 条挂名 `SHEET_LOW_OVERSHOOT` 是否构成规格意图认定，本报告按「挂名≠公式认定」处理；解释口径可能偏保守。

## 4. 遗留未决项

- 三方案 A/B/C 未拍板，挂待裁；裁决前提是星空层接线单写出真实判定式。
- 7 处历史文档提及的行号 / 符号名回填未做（归规格与锚点刷新单）。
- `SkyParams.kt:202` 注释锚「§五.7」与规格条目编号（第 25 条）的对应关系未核实。
- core `DISMISS_THRESHOLD=0.15f` 第三套口径未纳入深度对比。

## 新发现问题

- `app/src/main/java/io/legado/app/ui/map/globe/astro/contract/SkyParams.kt:194/197/200/191/203` 一族 Sheet 常数在 main 无生产消费、仅 `app/src/test/java/io/legado/app/ui/map/globe/astro/contract/SkyContractTest.kt:100` 钉值——状态：待裁。
- `docs/规格-设计-星空天象层-候选A.md:199` 挂名符号 `SHEET_LOW_OVERSHOOT` 与 `SkyParams.kt:203` 实际符号 `SHEET_CLOSE_THRESHOLD_RATIO` 不一致——状态：待裁。
- `docs/审计-core契约横向重叠-2026-11-30.md:151` 行号记 `SkyParams.kt:202`，实测定义在 `:203`——状态：已入队。
- `SkyParams.kt:202` 注释锚「§五.7」与规格第 25 条（`docs/规格-设计-星空天象层-候选A.md:199`）编号对应关系未核实——状态：待裁。

## 5. 给下任的一句话提醒

复核本单结论前必须回仓库重跑 `grep -rn "SHEET_CLOSE_THRESHOLD_RATIO" app/src core/src` 与 `sed -n '199p' docs/规格-设计-星空天象层-候选A.md`；行号与消费点会随接线单变动，不要照抄本报告的行号。规格没写判定式这件事，不许在后续单里反推成「规格已定绝对阈值」。
