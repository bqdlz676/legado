# app / ui2/reading 类清单（机检）

类 4 个，跨文件 3 个，其中简单类名在他处另有同名 1 个。

- `ReadingEvent` sealed interface，`ui2/reading/state/ReadingEvent.kt:9`，文件 26 行 —— 阅读页交互事件：中央点按切换工具栏  翻页  开目录  换肤。 事件只携带决策所需的最小数据，渲染层不回读界面状态。
- `ReadingUiState` sealed interface，`ui2/reading/state/ReadingUiState.kt:8`，文件 40 行 —— 阅读页四态契约：加载中  正文  空  错。 四态各有可见内容——空态必须带引导文案与可选动作，错误态必须带原因与重试标记，不许留空白页。 
- `EmptyReason` enum class，`ui2/reading/state/ReadingUiState.kt:39`，文件 40 行 ⚠同名2处 —— 空态成因：未选到书  章节无正文  被筛选条件过滤掉。 *
- `ReadingViewport` data class，`ui2/reading/state/ReadingViewport.kt:7`，文件 28 行 —— 阅读版心几何（px 语义）。[width][height] 为容器尺寸；横纵内边距；[lineSpacing] 行距倍率。 纯数值可单测；所
