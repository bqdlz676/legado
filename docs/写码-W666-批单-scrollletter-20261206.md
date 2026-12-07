# 写码批单 W666 · 卷轴书信（横轴行程 / 落款印章 / 装订分栏）

## 一、缺口与口径
- 缺口出处：`docs/清点-功能面总账-20261207复算.md` 表内「摘录卡片」面（2/165）与「注音夹批」面（22/1443）遗留的卷轴书信类排版决策，本单补强落包。
- 批号 W666：3 子包 × 4 件 main = 12，另 3 件 test，全新建；未改 / 删任何既有源码。
- 口径：axis 按注入毫秒戳推演进度 / 曲线占比 / 回弹衰减；seal 按落款字数算避让宽，重叠或超宽下移一行；threadbind 均分栏宽并按奇偶页镜像装订侧。空序列 / 非法几何各走占位或数据不足分支，不崩、不猜默认兜底。

## 二、落盘清单（15 件）
- axis（4 main）：`core/.../core/scrollletter/axis/` — `ScrollAxisSpec.kt`（行程 / 时长 / 回弹规格 + 常量）、`ScrollAxisCurve.kt`（三预设速率曲线纯函数）、`ScrollAxisRebound.kt`（回弹衰减 + 相位枚举）、`ScrollAxisLayout.kt`（门面 + 快照 + 封闭结果）。
- seal（4 main）：`core/.../core/scrollletter/seal/` — `SealSpec.kt`（输入规格 + 常量）、`SealAvoidance.kt`（字数避让宽 + 重叠判定）、`SealModels.kt`（落位带 + 快照 + 三态结果）、`SealPlanner.kt`（避让下移门面）。
- threadbind（4 main）：`core/.../core/scrollletter/threadbind/` — `ThreadBindSpec.kt`（规格 + 页别枚举 + 常量）、`ThreadBindColumns.kt`（均分栏宽 + 栏槽）、`ThreadBindMirror.kt`（装订侧 / 版心边距镜像）、`ThreadBindPlanner.kt`（门面 + 快照 + 封闭结果）。
- test（3 件）：`core/src/test/java/io/legado/app/core/scrollletter/` — `AxisTest.kt`（23 断言）、`SealTest.kt`（21 断言）、`ThreadBindTest.kt`（23 断言）。

## 三、规则自检
- 纯度：main 件无 android / androidx / java.io / java.time / coroutines / 日志 / 随机 / 系统钟；时间一律 `nowMs: Long` + `startMs: Long` 入参注入；浮点容差 1e-6f 已在常量注释说明适用条件。
- 测试：只用 `org.junit.Test` + `Assert.*`；每包断言 ≥11（实计 23 / 21 / 23），按实际调用点计数，不算 import 行。
- 确定性：同输入两次推演逐位一致，三包各有对应确定性用例；无随机、无系统钟读取。
- 注释：每条规则附简短「为什么 / 适用条件」注释；模型与分支分件，便于单测反例回源。

## 四、边界兜底
- axis：行程 / 时长非正、回弹负或超 25% 行程比例、时钟回拨，各走数据不足；未到端不叠加回弹，回弹窗口结束过冲归零。
- seal：空序列落占位态；版心宽 / 行高非正、锚点负、印面边长非正、单枚超版心各走数据不足；同行排不下或重叠整枚下移，不叠印。
- threadbind：页宽非正、边距 / 栏距负、栏数 <1、边距吃掉版心、单栏宽非正各走数据不足；偶数页装订边距翻到右侧。

## DUP（同名 / 近名 FQN 隔离）
- `scrollletter.axis.ScrollAxisCurve` ≠ `motion.curve.EaseCurve`（展开曲线近名；卷轴行程曲线 ≠ 通用缓动曲线）。
- `scrollletter.axis.ScrollAxisRebound` ≠ `motion.spring.SpringRest`（到端回弹近名；卷轴回弹衰减 ≠ 弹簧静止求解）。
- `scrollletter.seal.SealBand` ≠ `compute.card.watermark.sign.SignatureBand`（印章带近名；避让落位带 ≠ 签名水印带）。
- `scrollletter.seal.SealPlanner` ≠ `compute.card.watermark.sign.SignatureLayouts`（印章排布近名；避让门面 ≠ 签名水印布局）。
- `scrollletter.threadbind.ThreadBindColumns` ≠ `exportlayout.column.ColumnPlanner`（分栏近名；装订分栏 ≠ 导出分栏规划）。
- `scrollletter.threadbind.ThreadBindSlot` ≠ `exportlayout.column.ExportColumnSlot`（栏槽近名；装订栏槽 ≠ 导出栏槽）。
- `scrollletter.threadbind.ThreadBindMirror` ≠ `exportlayout.folio.FolioSheet`（奇偶页近名；镜像方向判定 ≠ 书页纸面模型）。

## RECEIPT / CI / OUT
- RECEIPT：W666 | 新建 15 | 测试 67 断言 | 判废 0 | 对照组 0
- CI：禁本地编译（未跑 gradlew / gradle / javac / kotlinc）；待云端 CI 回绿，单测随 CI 跑。
- OUT：15 个源码件 + 本批单；无 APK、无本地构建产物；未做任何 git 写操作。
