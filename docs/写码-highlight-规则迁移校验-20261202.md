# WB18 高亮规则迁移校验 · 写码回执（2026-12-02）

## 交付

新增三件纯 Kotlin（未碰 JSON 解析器，只做模型与校验；无 android/androidx/ui 反向 import）：

1. `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferState.kt`
   物理 133 / 有效 56 行。规则条目模型（规则名、正则、五档标记下标、启用位）、非法条目（带行号+原因+原始载荷）、失败原因枚举，以及八态 sealed：空闲 / 待导入 / 校验中 / 部分合法 / 全部非法 / 导出就绪 / 超量拒绝 / 失败。
2. `app/src/main/java/io/legado/app/ui/highlight/HighlightRuleTransferMachine.kt`
   物理 213 / 有效 150 行。纯函数状态机：导入逐条校验（正则编译、档位越界、空名、重名先见者保留合并）、非法条目带行号；导出生成确定性 SHA-256 前缀令牌并复核条目数与摘要；超量整批拒绝；同输入重复调用幂等。
3. `app/src/test/java/io/legado/app/ui/highlight/HighlightRuleTransferMachineTest.kt`
   物理 323 / 有效 248 行，18 个 `@Test`。

### 预算（W20b）

- R 值：主件 R=6（公开入口 6：idle / receiveRaw / startValidation / validateImport / issueExport / verifyExport；sealed 分支 8；私有不变量 2），标准件档。
- 实测：主件有效 150 行（低于标准件 300 下限——职责收敛为逐条校验+摘要，无可再拆模块，不压注释凑行）；单测有效 248 行（200–420 档内）；合计有效 454，未触硬顶 900。

### 常量锚点（W21）

- 档位范围 0..MARK_COUNT-1：锚 `app/src/main/java/io/legado/app/ui/highlight/HighlightMark.kt:45`（`MARK_COUNT = 5`，五档唯一事实源）。
- `MAX_ENTRIES = 200`：兜底。规格切片未单列规则条数上限；取值理由：覆盖常用分组量级，超出整批拒绝，避免贴入超大文本拖垮校验与导出载荷。
- `TOKEN_LENGTH = 16`：兜底。规格未单列导出口令长度；取值理由：16 位十六进制 = 64-bit 摘要前缀，足以绑定条目集合与条目数，又不在分享口令中过长。

## 自检

机检命令与末行原文：

- `python3 data_scripts/kotlin-syntax-lint.py <每个新增 .kt>`（三件各跑一次，rc=0）：
  - `KOTLIN-LINT: PASS（1 个文件）`
- `python3 data_scripts/check-core-purity.py`（无参全量）：
  - `✓ core 纯净：657 个 .kt 无平台/androidx 与 ui 反向依赖`

禁项复核：三件无 `import android.*` / `androidx.*` / `io.legado.app.ui.*`；无 `@Ignore`；未删既有测试；未改同包既有文件（含 WB01 `HighlightMark.kt` / `HighlightSpanResolver.kt`）。

## 未验证项与交接

- 未本地编译、单测未执行（禁本地编译红线）；编译与单测红绿只认云端 CI，本单不声称通过。
- 本单只做模型与校验：JSON 解析、落库写入、UI 提示均留待外层接线；对应问题背景 `docs/问题清单.md:119` C2R3（导出口令未接）、`:120` C2R4（导入 JSON 不可编辑）尚未在本单接通。
- W22 同义实现冲突矩阵：

| 既有件 | 既有口径 | 本件口径 | 逐项差异 | 建议裁决 |
| --- | --- | --- | --- | --- |
| `app/src/main/java/io/legado/app/ui/association/ImportHighlightRuleViewModel.kt:33,96,115`（parseHighlightRuleFile / validateHighlightRuleFile / compareImported） | 导入即 GSON 反序列化为 Room 实体，按 UUID 去重，`isValid()` 失败整抛异常 | 纯模型逐条校验：空名 / 档位越界 / 正则编译 / 重名合并；非法条目带行号逐条带回；另出导出令牌与复核 | 去重键不同：既有按 UUID，本件按规则名（trim+lowercase）；失败模型不同：既有抛异常中断，本件部分合法可迁入；本件不依赖实体与 JSON 库 | B 段接线时以本件作校验前置，既有 ViewModel 保留落库前后比较；双口径取舍由调度层 / B 段裁决 |
| `app/src/main/java/io/legado/app/data/entities/HighlightRule.kt:71`（`isValid()`） | 实体级校验：空 pattern 判否、正则编译 | 本件额外覆盖空规则名、五档档位越界、重名合并；不引用实体类型 | 互补不冲突：既有是落库前第二道校验，本件是迁移入口校验 | 建议保留两道，不合并；是否在实体侧补档位/重名校验留 B 段 |

- 越界登记：未改 `data_scripts/gen-acceptance-cards.py` 与任何 assets；A 线遗留改动未碰。
