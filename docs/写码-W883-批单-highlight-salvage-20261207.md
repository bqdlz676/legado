FORMAT: v1.1
RECEIPT: W883 | 捞回 30 | 改契约 0 | 判废 0
判据① 文件::符号 — 新落文件数 30 ＝ 差集文件数 30；差集口径：`git ls-tree -r --name-only origin/wip/c-candidate-1203 -- app/src/main/java/io/legado/app/ui/highlight/` 减 `git ls-tree -r --name-only HEAD --` 同目录，旧分支 35 件、HEAD 5 件、差集 30 件；落盘 30 件，零缺失、零半截。
判据② 文件::符号 — 30 件 `package io.legado.app.ui.highlight` 与落盘目录 `app/src/main/java/io/legado/app/ui/highlight/` 逐件一致；与 HEAD 既有 5 件同包同口径，无包名漂移。
判据③ 文件::符号 — 30 件 `grep -c "TODO\|NotImplemented"` 全为 0；无 `notImplemented()` 占位、无 TODO 注释遗留。
判据④ 文件::符号 — 30 件零 `import android.`、零 `import androidx.`；本批全部为纯 Kotlin 逻辑类，无平台句柄；Compose 相关文件 0 件（无 Compose import、无 `@Composable`），无需例外标注。
判据⑤ 文件::符号 — import / 类型替换逐条清单：改动 0 条。核验记录：代码层未引用 HEAD 已不存在的类，无类型替换、无兼容层、无 `@Suppress("unused")` 兜底。现存外部 import 逐条列示如下，均与 HEAD 契约闭合：
  - `HighlightContrastChecker.kt:3` `import kotlin.math.max`
  - `HighlightContrastChecker.kt:4` `import kotlin.math.min`
  - `HighlightContrastChecker.kt:5` `import kotlin.math.pow`
  - `HighlightRuleTransferMachine.kt:3` `import java.security.MessageDigest`
  - `HighlightRuleTransferMachine.kt:4` `import java.util.regex.Pattern`
  - `HighlightMergePlanner.kt:3` `import io.legado.app.ui.highlight.HighlightMergeLimits.DEFAULT_GAP_TOLERANCE`（声明在本批 `HighlightMergeState.kt:27`，同包自引用，解析闭合）
  - `HighlightMergePlanner.kt:4` `import io.legado.app.ui.highlight.HighlightMergeLimits.MAX_INTERVAL_COUNT`（声明在本批 `HighlightMergeState.kt:33`）
  - `HighlightMergePlanner.kt:5` `import io.legado.app.ui.highlight.HighlightMergePlan.Merged`（声明在本批 `HighlightMergeState.kt:104`）
  - `HighlightMergePlanner.kt:6` `import io.legado.app.ui.highlight.HighlightMergePlan.Separate`（声明在本批 `HighlightMergeState.kt:117`）
  - 其余 27 件：零 import。
判据⑥ 文件::符号 — 本批一件未删、未只落一半；HEAD 既有 5 件逐字节比对 `HEAD:` 未改动：`HighlightGroupManageDialog.kt`、`HighlightRuleActivity.kt`、`HighlightRuleAdapter.kt`、`HighlightRuleViewModel.kt`、`edit/HighlightRuleEditDialog.kt`。
未验证: 编译+单测，待云端 CI

## 附录：捞回 30 件清单（相对路径，行数）

- `CrossPageHighlightMerger.kt`（154）
- `CrossPageHighlightState.kt`（129）
- `CrossPageOffsetResolver.kt`（128）
- `CrossPageOffsetState.kt`（108）
- `HighlightBlendCalculator.kt`（118）
- `HighlightBlendState.kt`（146）
- `HighlightBulkChangeState.kt`（181）
- `HighlightBulkRecolor.kt`（165）
- `HighlightContrastChecker.kt`（152）
- `HighlightContrastState.kt`（218）
- `HighlightHitResolver.kt`（193）
- `HighlightHitState.kt`（130）
- `HighlightMark.kt`（51）
- `HighlightMergePlanner.kt`（136）
- `HighlightMergeState.kt`（203）
- `HighlightPriorityResolver.kt`（200）
- `HighlightPriorityState.kt`（183）
- `HighlightRuleTransferMachine.kt`（213）
- `HighlightRuleTransferState.kt`（133）
- `HighlightSheetMachine.kt`（228）
- `HighlightSheetState.kt`（239）
- `HighlightSpanResolver.kt`（252）
- `HighlightStatsAggregator.kt`（122）
- `HighlightStatsState.kt`（131）
- `HighlightTagBinding.kt`（234）
- `HighlightTagBindState.kt`（122）
- `HighlightUndoMachine.kt`（216）
- `HighlightUndoState.kt`（157）
- `SelectionHandleMachine.kt`（251）
- `SelectionHandleState.kt`（156）

## 交接备注（非编译阻断）

- 本批为纯逻辑状态机 / 纯函数归约器集合：跨页续接、跨页片段合并、透明度叠算、批量换色、对比度校验、跨章检索命中、区间归并、规则优先级裁决、规则导入导出、Sheet 内容态、选区区间裁决、统计聚合、标签笔记绑定、撤销重做栈、选区手柄裁决。
- KDoc 注释中提及的 `core.annotate.HighlightLayerGrouping`、`ReaderSheetGuard`、`AnnotationMerger` 等均为分工边界说明，代码层不引用其符号；若后续接线件缺失，属外层接线缺口，不在本批编译闭合范围内。
- 旧分支对应测试件未在本批范围捞回；编译与单测结果以云端 CI 为准。
