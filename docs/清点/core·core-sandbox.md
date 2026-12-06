# core / core/sandbox 类清单（机检）

类 7 个，跨文件 1 个，其中简单类名在他处另有同名 3 个。

- `TerrainGrid` class，`core/sandbox/TerrainHeightSampler.kt:33`，文件 365 行 ⚠同名2处 —— 规则网格高度快照（不可变）。为什么存在：把宽高与行优先扁平数组绑成一个不可变值， 采样  抽稀  分块三条管线共用同一份快照，避免各处重复传
- `SampleResult` sealed interface，`core/sandbox/TerrainHeightSampler.kt:50`，文件 365 行 ⚠同名2处 —— 双线性采样结果（恒非 null，四态之外不抛异常、不返 `null`）。
- `LodResult` sealed interface，`core/sandbox/TerrainHeightSampler.kt:74`，文件 365 行 —— LOD 抽稀结果（恒非 null）。为什么独立于采样结果：抽稀除网格  数据边界外，还有 「步长参数非法」与「抽稀后过小」两条采样管线不存在
- `Tile` data class，`core/sandbox/TerrainHeightSampler.kt:107`，文件 365 行 ⚠同名2处 —— 单块统计快照。为什么存在：供后续视锥  高度剔除按块跳过不可见区域，块内只留 极差与格子数，不保留原始高度，控制剔除索引体积。 @param
- `TilingResult` sealed interface，`core/sandbox/TerrainHeightSampler.kt:119`，文件 365 行 —— 分块索引结果（恒非 null）。
- `TerrainHeightSampler` object，`core/sandbox/TerrainHeightSampler.kt:148`，文件 365 行 —— 采样  抽稀  分块三条纯函数管线的统一入口。为什么做成无状态 object：管线不持有 缓存、不读时钟、不依赖平台类型，同一输入永远得到同
- `GridCheck` private sealed interface，`core/sandbox/TerrainHeightSampler.kt:360`，文件 365 行 —— 网格校验内部分型；为什么私有：结构  数据边界只在三条管线入口之间复用，对外仍暴露各自 sealed。 *
