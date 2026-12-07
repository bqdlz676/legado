# 写码-W679-批单-progressbar-20261206

范围：`core/src/main/java/io/legado/app/core/progressbar/{tick,fill,hover}` 三包 12 件主代码 + 3 件 JUnit 测试；纯 Kotlin 标准库 + org.junit，零平台依赖；只新增，未改既有文件，未 git 写，未本地编译，未联网。缺口出处：docs/清点-功能面总账-20261207复算.md（阅读页面 945/3935）。

## 1 产出
- tick（刻度密度自适应 / 章界强制刻度 / 刻度去重）：`TickMark`、`TickDensity`、`TickReport`、`TickPlanner`；测试 `TickPlannerTest` 30 断言调用点。
- fill（已读未读分段填充 / 跨卷溢出钳制 / 空书回空态）：`FillSegment`（含 `FillKind`/`ChapterLen`）、`FillPolicy`、`FillReport`、`FillComposer`；测试 `FillComposerTest` 33 断言调用点。
- hover（悬停位置到章名反查 / 二分定位 / 越界回最近章）：`ChapterRef`、`HoverPolicy`、`HoverReport`、`HoverResolver`；测试 `HoverResolverTest` 31 断言调用点。
- 主代码 12 件共 746 行；测试 3 件共 420 行；断言合计 94 调用点（按实际调用点计，不算 import 行）。

## 2 判据锚点
- 判据① 刻度密度自适应 → tick/TickPlanner.kt:85（等距稀疏化）；判据② 章界强制刻度 → tick/TickPlanner.kt:85 与 TickMark.kt:12；判据③ 刻度去重 → tick/TickPlanner.kt:73。
- 判据④ 已读/未读分段 → fill/FillComposer.kt:119（splitByFraction）；判据⑤ 跨卷溢出钳制 → fill/FillComposer.kt:78、97、109；判据⑥ 空书回空态 → fill/FillComposer.kt:61。
- 判据⑦ 悬停反查 → hover/HoverResolver.kt:44；判据⑧ 二分定位 → hover/HoverResolver.kt:128（binarySearchLastStart）；判据⑨ 越界回最近章 → hover/HoverResolver.kt:75、111。
- 边界用例：空表 / 空章 / 贴边 / 章间空隙 / 未排序参照，均在三件测试内有对应用例。

## 3 口径冻结
- 位置一律归一化闭区间 [0f,1f]；区间半开 [start,end)；浮点比较走策略阈值（minGap 1e-4f、容差 1e-6f），不做 == 精确比较，阈值理由见各策略件 KDoc。
- 时刻一律 nowMs:Long 入参，报告件带回 nowMs 字段；本层不读系统钟、不引日志 / 随机 / 协程 / java.io / java.time / android。
- 去重保留先现者；强制刻度在稀疏化中优先保留（开关可关）；越界落点钳制留痕，不静默丢弃。
- 空书（无章节或总字数 <=0）出空段清单，不碰除零；空隙 / 越界回退最近章并标记 fallback。

## 4 二阶三阶影响与未验证项
- 三件只出刻度清单、填充段、反查身份与留痕；视图落位、拖拽交互、持久化回显归接线层另单。
- 刻度按归一化坐标等距抽样，不做字号自适应与长章名单独排版；跨语言文案截断留待排版单。
- 编译与单测运行待云端 CI：本地禁编译（gradlew/gradle/javac/kotlinc 未跑），类型解析与期望值待测试轮验。

DUP: 新包 FQN 全在 `io.legado.app.core.progressbar.*`；与既有 `io.legado.app.core.text.layout.running`（RunningBand/HanPage/Reserve/RunningStats/Slice/RunningSlot）、`io.legado.app.core.text.layout.indexflow`（Item/Balance/Columnize/Continue/IndexFlowStats）同概念件按 FQN 隔离，新包不 import、不引用既有两包，反向亦不引用。

RECEIPT: W679 | 新建 12 | 测试 94 断言 | 判废 0 | 对照组 0
CI: 待云端（本地禁编译）
OUT: docs/写码-W679-批单-progressbar-20261206.md
