# 写码 · highlight 规则优先级裁决状态机（WB180）

## 交付

新增三件（纯 Kotlin / 纯 JVM，未改同包既有件）：

1. `app/src/main/java/io/legado/app/ui/highlight/HighlightPriorityState.kt` — 物理 183 行 / 有效 67 行。规则、命中处、作用域封闭枚举、并列策略枚举、拒绝原因、阈值常量、事件、单处结果与 sealed 裁决状态（已裁决 / 拒绝）的类型定义集中处。
2. `app/src/main/java/io/legado/app/ui/highlight/HighlightPriorityResolver.kt` — 物理 200 行 / 有效 158 行。纯函数 `resolve` 与事件归约 `reduce`：合法性校验 → 启用 / 作用域过滤 → 逐处按优先级与显式并列策略裁决，输出稳定序。
3. `app/src/test/java/io/legado/app/ui/highlight/HighlightPriorityResolverTest.kt` — 物理 352 行 / 有效 282 行，`@Test` 24 个（≥16）。覆盖单规则生效、高优先胜、LAST_WINS、FIRST_WINS、TIE_REPORT 带并列、未启用不参与、作用域不匹配不参与、多命中处分裁、冲突处计数、空集 / 空键 / 重复键 / NaN / 无穷 / 未知作用域 / 规则超上限 / 冲突处超上限 / 策略缺失拒绝、幂等、稳定序、事件回放、悬空键跳过。

预算（W20b）：R 自算 = 公开入口 2（resolve / reduce）+ sealed 分支 2（Adjudicated / Rejected）+ 并列策略 3 + 关键私有不变量 3（启用过滤、作用域过滤、稳定序）= 10；有效行合计 507，脚本档位建议 IN-BAND，未超硬顶 900。

阈值锚点（W21）：规格切片 `docs/落文-规格切片/` 与 `docs/落文-规矩总纲.md` 均未单列规则条数上限与同时命中处上限，按兜底取值并写入常量 KDoc：
- `MAX_RULES = 200`：对齐同域 `HighlightRuleTransferMachine.MAX_ENTRIES = 200`（规则导入导出条目上限）。
- `MAX_CONFLICT_SITES = 200`：对齐同域 `HighlightHitResolver.MAX_HITS = 200`（检索命中保留上限）。

W19 三查结论：符号级 grep `Priority|优先级|Precedence|WhoWins`、近义名 `冲突|Conflict|覆盖|Override|生效|Effective|并列|Tie`、目录列举均未命中等价实现。既有 `HighlightMark.priority` 是五档标记间固定档位压制；`HighlightHitResolver` 是检索同起止候选去重取高档；均非「规则级多命中处按数值优先级 + 显式并列策略裁决」，不等价，故落码。

## 自检

- `python3 data_scripts/kotlin-syntax-lint.py <三件>` 末行原文：
  - `KOTLIN-LINT: PASS（1 个文件）`（HighlightPriorityState.kt）
  - `KOTLIN-LINT: PASS（1 个文件）`（HighlightPriorityResolver.kt）
  - `KOTLIN-LINT: PASS（1 个文件）`（HighlightPriorityResolverTest.kt）
- `python3 data_scripts/check-core-purity.py` 末行原文：`✓ core 纯净：878 个 .kt 无平台/androidx 与 ui 反向依赖`
- `python3 data_scripts/check-line-budget.py <三件>` 末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`
- `python3 /home/user/.doubao/agent_mode/workspace/check-top-level-dup.py --files <三件>` 末行原文：`TOP-LEVEL-DUP: PASS`；`--new-only` 末行原文：`PASS 新件无同包重名`
- 禁 import 扫描：两件主件零 import；测试仅 `org.junit.*`；无 `android.*` / `androidx.*` / `io.legado.app.ui.book.*`。

## 未验证项与交接

- 未编译、未跑单测：按 A 段禁令本地不跑 gradle / kotlinc，编译与单测红绿只由云端 CI 判定（待 B 段验证）。
- W22 分域冲突矩阵（既有件路径 / 本件口径 / 差异 / 建议裁决人）：
  - `HighlightRuleTransferMachine.kt`：规则导入导出校验（空名 / 正则 / 档位 / 重名合并 / 令牌摘要）。本件不做正则编译、不碰 JSON 与导出令牌，只消费已落库规则键、优先级、作用域、启用位。差异：入口阶段 vs 裁决阶段。建议 B 段接线时对齐规则键来源。
  - `HighlightSpanResolver.kt`：选区到区间的归一与边界合法性。本件不解析区间边界，`siteKey` 由外层定位后传入；区间越界责任仍归前者。建议 B 段确认 siteKey 编码口径（章节下标 + 起止偏移）。
  - `HighlightTagBinding.kt`：标签 / 笔记绑定共存与跨高亮复用冲突。本件不碰标签归类与笔记挂载。无口径重叠。
  - `HighlightMark.priority`：五档标记枚举间固定档位压制（1..5）。本件是规则级 Double 数值优先级 + 三档显式并列策略；两套优先级不互通。建议 B 段裁决规则生效后映射到哪一档 `HighlightMark`。
  - `HighlightHitResolver.kt`：检索结果同章同起止去重取高档。本件面向规则集在多命中处的裁决，不做查询匹配与摘要。无口径重叠。
- 边界留痕：命中处引用规则集内不存在的键时跳过该键（不拒绝）；该处无任何可参与规则时出空生效键结果，不回退默认规则。
- 未接 UI / ViewModel / 持久化：本件为纯逻辑内核，事件入口与状态订阅由外层接线。
