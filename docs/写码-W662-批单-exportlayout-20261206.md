# 写码-W662-批单-exportlayout-20261206

缺口出处：docs/清点-功能面总账-20261207复算.md（阅读页面 945/3935、缓存面 98/4095）。
红线：纯 JVM；禁 android/androidx/java.io/java.time/kotlinx.coroutines/日志/随机/系统钟；时间一律 nowMs:Long 入参；测试只用 org.junit.Test + org.junit.Assert.*；只新增不改既有；禁本地编译、禁 git 写。

## 1 产出
- 根包 core/src/main/java/io/legado/app/core/exportlayout/，测试 core/src/test/java/io/legado/app/core/exportlayout/。
- 三包 × 4 生产件 = 12 件 + 3 测试件，共 15 文件、887 行；无撞名（git ls-files 只读查重为空）。
- column：ExportPara.kt（段模型+模式）、ExportColumnSlot.kt（栏槽+回执）、ColumnTrace.kt（留痕族）、ColumnPlanner.kt（单双栏切分/栏高均衡/拆段降级留痕）。
- folio：FolioSpec.kt（规格+对齐/侧别枚举）、FolioMark.kt（单页占位+整册回执）、FolioTrace.kt（留痕族）、FolioComposer.kt（页眉页脚占位/奇偶对齐/首页免页眉）。
- paging：ExportLine.kt（行模型+页模型）、PagingTrace.kt（留痕族）、PagingPlan.kt（回执）、PagingEngine.kt（按行分页/孤行回收/末页填充）。
- 断言调用点（不含 import 行）：column 27、folio 22、paging 22，均 ≥11。

## 2 判据锚点
- 判据①容量非法→column/ColumnPlanner.kt:31；folio/FolioComposer.kt:20；paging/PagingEngine.kt:28。
- 判据②空输入→column/ColumnPlanner.kt:43；folio/FolioComposer.kt:29；paging/PagingEngine.kt:39。
- 判据③整段不跨栏/均衡选点→column/ColumnPlanner.kt:86；降级拆段留痕 :101/:135。
- 判据④首页免页眉→folio/FolioComposer.kt:50-52；奇偶对齐落位 :62。
- 判据⑤孤行回收→paging/PagingEngine.kt:75；末页填充 :92。
- 判据⑥留痕 sealed 族：column/ColumnTrace.kt、folio/FolioTrace.kt、paging/PagingTrace.kt。
- 边界测试：column/ColumnPlannerTest.kt:16,25；folio/FolioComposerTest.kt:29,38；paging/PagingEngineTest.kt:23,32,62,77。

## 3 未验证项
编译与单测待云端 CI；本地禁跑 gradlew/gradle/javac/kotlinc。测试框架 org.junit 已核；未跑语法闸（建表超时，按提速令删除）。
兜底拆行路径不掌握行内字数，字数守恒仅在非兜底路径保证（ColumnPlanner.kt:129 注释）。

## DUP 隔离（同概念件按 FQN 隔离，互不引用；本包未 import 下列任何件）
- text.layout.column.*（ColumnSpec/SpanSplit/ColumnBox/ColumnOrder/ColumnStats）
- text.layout.pagenum.*（Sequence/PageEntry/Segment/SequenceMode/Style/HanNumber/Roman/PageNumStats）
- text.layout.running.*（RunningBand/HanPage/Reserve/RunningStats/Slice）
- text.layout.orphan.*（Widow/WidowResult/Paragraph/WidowStatus/OrphanSpec/OrphanStats/WidowLine/WidowTail/Decide）
- text.layout.paginate.*（Paginator/PaginationResult/PageBox/PagedInput/FlowMapping/PaginationStats）
- readingdeepen.balance.*（BalancePlanner/BalancePlan/BalanceTrace/LineSlot）
- readingdeepen.widow.*（WidowSqueezer/WidowLine/WidowReport/WidowTrace）
- readingdeepen.wrap.*（WrapResolver/Kinsoku/BreakKind/WrapTrace）
- 新包 FQN 根：io.legado.app.core.exportlayout.{column,folio,paging}.*。

RECEIPT: W662 | 新建 15（生产 12 + 测试 3）| 断言 71 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W662-批单-exportlayout-20261206.md
