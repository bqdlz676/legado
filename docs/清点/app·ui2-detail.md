# app / ui2/detail 类清单（机检）

类 8 个，跨文件 7 个，其中简单类名在他处另有同名 1 个。

- `EmptyKind` enum class，`ui2/detail/skeleton/DetailEmpty.kt:22`，文件 112 行 ⚠同名2处 —— 空态成因三类：书已被删  字段缺失  尚未同步；文案映射全分支，不留默认空串。 *
- `ErrorKind` enum class，`ui2/detail/skeleton/DetailError.kt:23`，文件 141 行 —— 失败成因两类：断网  解析失败；离线缓存入口仅对断网态开放。 *
- `DetailMotion` object，`ui2/detail/skeleton/DetailMotion.kt:21`，文件 36 行 —— 详情页入场  退场动效档：淡入 + 竖向滑入，退场对称淡出 + 竖向滑出。 时长写死 [DURATION_MS]（240ms），不读皮肤 `
- `ReadStatus` enum class，`ui2/detail/state/BookDetail.kt:7`，文件 48 行 —— 阅读状态：未读  在读  已读完。 纯枚举，零 Compose 依赖，文案由 [readStatusLabel] 统一映射，避免 UI 层散
- `BookDetail` data class，`ui2/detail/state/BookDetail.kt:17`，文件 48 行 —— 书籍详情的展示模型：名字、作者、封面地址、简介、标签、字数、章节数、最近读到的章节、阅读状态。 @param coverUrl 封面远程地址
- `DetailAction` sealed interface，`ui2/detail/state/DetailAction.kt:7`，文件 59 行 —— 详情页可派发动作：阅读  续读  入架  出架  分享  编辑信息。 全部为单例事件，不携带载荷；具体跳转由上层接线层消费。
- `DetailStats` data class，`ui2/detail/state/DetailStats.kt:7`，文件 21 行 —— 详情页附属阅读统计：打开次数 [opens]、累计阅读分钟 [readMinutes]。 负值在汇总时按 0 兜底，不抛异常；纯数据类可在 
- `DetailUiState` sealed interface，`ui2/detail/state/DetailUiState.kt:10`，文件 42 行 —— 书籍详情页四态契约：加载中  就绪  空  失败。 四态各自实现 [headline]（屏上可见的主文案，永不返回空串）与 [canRetr
