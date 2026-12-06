# core / host/bookendshade 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `BookendshadeHost` class，`core/host/bookendshade/BookendshadeHost.kt:22`，文件 172 行 —— 书挡阴影状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，衰减与限额规则 收口在本类，接线侧只能发事件不能就地改状态；适用条件
- `ShadeSpec` data class，`core/host/bookendshade/BookendshadeModel.kt:14`，文件 62 行 ⚠同名2处 —— 单条端侧阴影（不可变，外部只读）。 @property index 所属书本在书架序列中的序号（判据④升序排序）。 @property in
- `ShadeState` data class，`core/host/bookendshade/BookendshadeModel.kt:25`，文件 62 行 ⚠同名2处 —— 书挡阴影状态快照（不可变，外部只读）。 @property shades 参与阴影的书本条目序列；强度为 0 的条目不进入列表。 @prop
- `BookendshadeEvent` sealed interface，`core/host/bookendshade/BookendshadeModel.kt:31`，文件 62 行 —— 事件封闭集合：书架侧发动作，衰减与限额规则收口在 [BookendshadeHost]。 *
- `ShadeMark` enum class，`core/host/bookendshade/BookendshadeModel.kt:41`，文件 62 行 —— 本包内收口标记：常规接受  越界钳制  超量限额  无书拒入。 *
- `ShadeStage` enum class，`core/host/bookendshade/BookendshadeModel.kt:56`，文件 62 行 —— 宿主四态：Ready  Degraded（有 clamped  limited） Empty（无书） Failed。 *
- `BookendshadeStats` data class，`core/host/bookendshade/BookendshadeStats.kt:12`，文件 34 行 —— 书挡阴影统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapsho
