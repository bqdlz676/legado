# 写码 · 书库「下一本读什么」候选打分与去重（A 段写码期）

守则回执指纹（派单给定，sha256 前 12 位）：`docs/机制-总控必读.md=230aaa24f12b；docs/机制-子代理必读.md=f1f7638ec00a；docs/机制-验收代理必读.md=aed62135458c；docs/机制-文档子代理必读.md=1ff00f6633c3；docs/规范-工作模范样板.md=d32f4f7bab54`

## 交付

- `core/src/main/java/io/legado/app/core/recommend/NextReadSuggester.kt`（448 行）：书库候选打分与去重纯函数内核。输入候选书集合 + 口味画像 + 现在时刻，输出 Top-N 建议（总分 / 分项明细 / 理由码 / 名次）与剔除明细；纯 Kotlin 标准库，零平台依赖，时间只从 `now` 入参取，不读系统时钟、不碰网络、不改入参。
- `core/src/test/java/io/legado/app/core/recommend/NextReadSuggesterTest.kt`（345 行）：21 个 `@Test`，无 `@Ignore`、无空断言；断言落到具体分项得分、名次、入选 / 剔除与稳定序。
- 撞车三查（W19）：① 符号名 `NextReadSuggester` 在 `core/src/main/java` 除本新件外 0 命中；② 近义名「推荐 / recommend / 下一本 / NextRead」仅命中 `campaign/SiegeReliefContract.kt`（`recommendedGarrison` 留守兵力建议）与 `campaign/ScoutIntelContract.kt`（`recommendRecon` 侦察建议），语义均为战役推演，与书库推荐不同域；③ `core/.../core` 下原先无 `recommend` 目录，本次新建。
- 权重与阈值（规格切片无推荐打分条文，逐条为兜底 + 理由；已全仓 grep `docs/落文-规格切片/` 确认无「推荐 / 下一本 / 候选打分 / 口味画像」对应条文）：
  - `DEFAULT_TOP_N=10`：兜底，书架首屏建议位一档容量；`topN≤0` 回退本值。
  - `AUTHOR_MATCH_BONUS=18.0`：兜底，作者口味是最强长期信号，权重高于单标签。
  - `TAG_MATCH_PER_WEIGHT=12.0`：兜底，单标签基础分乘画像权重；`TAG_MATCH_CAP=20.0` 封顶，防多标签堆分压过作者 / 续读信号。
  - `SERIES_CONTINUATION_BONUS=10.0`：兜底，系列连续性强预期但弱于在读续读；`SERIES_NAME_PRESENT_BONUS=2.0` 为卷序缺失时的归属提示分。
  - `CONTINUE_READING_BONUS=14.0`、`CONTINUE_PROGRESS_RATIO=0.5`：兜底，续读分一半基础、一半按进度线性加权，避免刚翻两页与快读完同分。
  - `ABANDONED_PENALTY=-30.0`：兜底强降权；`RECENT_FINISHED_PENALTY=-12.0`：兜底短期重复推荐降权。
  - `DECAY_MAX_BONUS=8.0`、`DECAY_HALF_LIFE_DAYS=14`：兜底，新鲜度为辅助信号，14 天为两周阅读周期半衰期；`NEVER_OPENED_BONUS=1.0` 为从未打开的中性起点分。
- 自检（两道真跑，末行原文照贴）：
  - `KOTLIN-LINT: PASS（2 个文件）`
  - `✓ core 纯净：467 个 .kt 无平台/androidx 与 ui 反向依赖`（467 为 `check-core-purity.py` 末行实测值）。

## 边界与兜底

- 候选为空：落 `SuggestOutcome.EmptyPool`，不产建议、不抛异常。
- 画像为空（冷启动）：`Success.coldStart=true`，作者 / 标签 / 系列信号归零，只保留续读与新鲜度基线；理由码落 `COLD_START`。
- 全已读完：落 `AllFinished`，带回全部剔除明细（原因 `Finished`）。
- 全已弃：落 `AllAbandoned`，不进常规 Top-N，仅带回强降权后的低优先序明细交接线层决定是否召回。
- 同分并列：总分降序后按入参原序号升序、再按 id 字典序升序，stdlib 稳定排序兜底，同输入同输出。
- 系列卷序缺失（`seriesVolume=null`）：不判续作，只享 `SERIES_NAME_PRESENT_BONUS` 归属小额分；任一卷序缺失都不触发续作加分。
- 进度越界（>1 / <0 / NaN）：夹紧到 0..1（NaN 按 0.0），被夹紧条目 id 登记到 `clampedProgressIds`，不拒绝候选。
- 10 万级候选：单遍 O(N) 打分 + 一次 O(N log N) 排序，无嵌套回溯；单测以 100_000 条规模验证出榜与两次排序一致。
- id 重复：保留首次出现，后续副本记入 `duplicatedIds`；空白 / 纯空白 id 落 `RejectReason.InvalidId` 剔除；剔除后池空落 `EmptyPool`。
- 近期读完列表命中：落 `RejectReason.RecentlyFinished` 剔除，短期不重复推荐。
- 标签权重越界（<0 / >1 / 非有限）：夹紧 0..1，非有限按 0.0，不抛异常。
- 时钟偏斜：`lastOpenedAt` 晚于 `now` 时天数按 0 处理；`lastOpenedAt≤0` 视为从未打开。
- 降级语义：所有边界均落封闭 `SuggestOutcome` / `RejectReason` 分支，禁 `null` 兜底、禁静默降级、禁空白态。

## 交接与未验证项

- 未本地编译（禁本地编译红线：未跑 gradlew / gradle / javac / kotlinc / 单测）；编译与单测绿红待云端 CI 验证，本单结论级别 L0 写码自检。
- `wordCount`（页数 / 字数）与 `hasCover`（封面有无）本版暂不进打分：缺可靠长度口径，避免与进度重复计权；封面按书架口径「书名就是封面」不罚分。后续若接长度 / 封面信号，在常量区追加分项并补单测。
- 本内核只出打分排序结果；画像采集、书架入库、系列关系外部补全、推荐位交互归接线层；`recentlyFinishedIds` 只收 id，其系列名需接线层回填后才能做跨书系列续作判断。
- 冲突矩阵（W22，既有件语义不同，未复用未改）：`core/shelf/ShelfOrderPolicy.kt` 为书架分组排序策略；`core/sort/ShelfSortPlanner.kt` 为六键书架排序；`core/stats/WeeklyReadingAccumulator.kt` 为周阅读累计；`core/sync/ProgressMergePolicy.kt` 为进度合并；`campaign/` 两件为战役兵力 / 侦察建议。本件是书库候选打分去重，输入输出与上述各件不咬合，无重复实现。
- 无跨模块改动；未碰 `core/shelf`、`core/sort`、`core/stats`、`core/sync` 等既有目录；main 侧 import 仅 `kotlin.math.pow`，测试侧仅 junit 与同包类型。
- 未验证项：10 万级规模的真机耗时未测（沙箱禁跑单测）；衰减曲线在跨天 / 跨月边界的取值只做了 14 天半衰期单点断言；理由码文案为码值标签，最终面向用户的话术归交互层。
