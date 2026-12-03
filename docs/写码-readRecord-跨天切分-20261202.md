# 写码-readRecord-阅读时长跨天切分与丢弃判定（WB299）

- ANCHOR-ACK 1：WB299 写码-readRecord-阅读时长跨天切分与丢弃判定（纯 Kotlin 状态机 + 单测）。
- ANCHOR-ACK 2：仓库 `/home/user/Doubao/chats/38458037797886210/落文`，分支 `wip/b-20261202`，目标目录 `app/src/main/java/io/legado/app/ui/readRecord/`。
- ANCHOR-ACK 3：首步 `cd 仓库 && python3 data_scripts/check-phase.py`，末行 `PHASE: A（A 段）｜必读 4 件齐=Y｜本段禁用件=docs/机制-子代理必读.md`。

## 交付

- 主件一：`app/src/main/java/io/legado/app/ui/readRecord/ReadDurationState.kt`（73 行）。封闭结果态：`ReadDurationRejectReason` 拒绝枚举、`ReadDurationSegment` 日段纯数据、顶层 `sealed interface ReadDurationState`（`Split` / `Rejected` 两分支），禁 `null`、禁静默兜底。
- 主件二：`app/src/main/java/io/legado/app/ui/readRecord/ReadDurationSplitter.kt`（140 行）。纯函数内核 `split(startedAtMs: Long?, endedAtMs: Long, zoneOffsetMinutes: Int): ReadDurationState`：校验边界 → 按本地自然日切段 → 单段上限截断；不读系统时钟、不引日期库、不持可变状态，毫秒一律 Long。
- 单测：`app/src/test/java/io/legado/app/ui/readRecord/ReadDurationSplitterTest.kt`（241 行，20 个 `@Test`）。
- 常量锚点：`DAY_MS` 锚定 `core/src/main/java/io/legado/app/core/stats/WeeklyReadingAccumulator.kt:146`；偏移区间 [-720, 840] 锚定 `WeeklyReadingAccumulator.kt:153` 与 `WeeklyReadingAccumulator.kt:156`；单段上限 30 分钟兜底，口径参照 `core/src/main/java/io/legado/app/core/stats/EffectiveReadingAttributor.kt:167`（`DEFAULT_SINGLE_INTERVAL_CAP_MS`），日长参照 `EffectiveReadingAttributor.kt:154`。
- W19 三查结论（不等价，落码）：
  - `core/src/main/java/io/legado/app/core/compute/ReadingStatsAggregator.kt:321` 的 `splitByDay` 面向批次会话做日/周/月汇总，Double 时间戳、带章节与字数分摊；挂机超阈整段剔除，不做单段截断；无偏移分钟入参。与本件单区间纯切分不等价。
  - `core/src/main/java/io/legado/app/core/stats/EffectiveReadingAttributor.kt` 私有 `splitAtMidnight` + 上限截断已覆盖零点拆分与超阈裁剪，但输入是事件流、无缺开始时间戳拒绝、无偏移越界校验；其切段为私有内部实现，不可被本件复用。
  - `core/src/main/java/io/legado/app/core/stats/WeeklyReadingAccumulator.kt` 只按自然周累计标量时长，不做区间切段。
- W22 冲突矩阵（交 B 段裁决，未静默并存）：

| 既有件 | 既有口径 | 本件口径 | 差异点 | 建议裁决人 |
| --- | --- | --- | --- | --- |
| EffectiveReadingAttributor | 事件流 → 有效区间，私有零点拆分 + 单片截断 | 单闭合计时区间 → 日段列表，显式偏移校验 | 输入形态、缺开始拒绝、偏移越界校验不同；截断/拆分原语双轨 | B 段接线时决定 Attributor 是否复用本件原语 |
| ReadingStatsAggregator | 批次会话日/周/月汇总，挂机整段剔除 | 单区间切段 + 超阈截断留痕 | 汇总层 vs 切段层；时间戳类型 Double vs Long | 维持分层，不合并 |
| WeeklyReadingAccumulator | 标量时长自然周累计 | 不做累计，只出日段 | 职责不重叠；偏移区间口径被本件锚定复用 | 无需改动 |

## 自检

- 语法预检末行原文：`KOTLIN-LINT: PASS（3 个文件）`。
- core 纯净度末行原文：`✓ core 纯净：997 个 .kt 无平台/androidx 与 ui 反向依赖`。
- 行数预算末行原文：`LINE-BUDGET: DONE（3 件，超档 0；只报不拦，档位以派单 R 为准）`（State 轻件有效 25、Splitter 轻件有效 79、测试有效 181，均 IN-BAND）。
- 同包顶层重名：`--files` 模式末行 `TOP-LEVEL-DUP: PASS`；`--new-only` 模式末行 `TOP-LEVEL-DUP: PASS`（`PASS 新件无同包重名`）。
- 禁项扫描（`grep -nE "import android|import androidx|import io.legado.app.ui|@Ignore|assertTrue\\(true\\)"`，三件）：0 命中（grep 退出码 1）。
- `grep -c '@Test'` 单测文件：20。
- 未跑 gradle / javac / kotlinc，未执行单测；未做任何 git 写操作（`git status --porcelain` 仅只读一次）。

## 未验证项与交接

- 二阶影响：落库层写阅读记录时，必须以本件 `Split.segments` 的日段归日档，禁止再按会话起始日整段归集；截断余量 `truncatedMs` 需在统计口径中显式留痕，不能并入有效时长。三阶影响：多端同步 / 历史回填接入时，偏移分钟协议须与设备上报层一致（分钟、不带秒）；周累计侧继续复用 `WeeklyReadingAccumulator` 既有偏移区间口径。
- 反例边界：结束早于开始判时钟回拨整段丢弃；起止同毫秒判零时长；开始时间戳为 `null` 判缺开始；偏移 -721 / +841 判非法，-720 / +840 本身合法；恰落零点只出一段、不产生零长段；跨多日逐日成段；负时刻（1970 前）整段拒绝。六类边界均走 sealed 分支，无 `null` 兜底。
- 认知成本：主链路只有「校验 → 日界切段 → 上限截断」一步；sealed 两分支对应成功 / 拒绝，拒绝原因枚举五类；阈值与原因串集中在 `ReadDurationSplitter` 对象内，接手者读公开 KDoc 即可判断常量能否调整。
- 未验证项：本件与单测均未本地编译、未执行（A 段禁令）；类型可编译性、断言真值、切段边界与周累计侧的接线一致性，留待云端 CI 与 B 段验收代理把关。
- 说明：任务书所附必读件指纹前缀与仓内当前文件 `git hash-object` 前缀不一致（派单快照早于文件后续更新），`check-phase.py` 存在性闸已通过（必读 4 件齐=Y）；已按仓内现行三件正文执行 W19/W20b/W21/W22。
