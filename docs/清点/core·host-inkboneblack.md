# core / host/inkboneblack 类清单（机检）

类 7 个，跨文件 3 个，其中简单类名在他处另有同名 2 个。

- `InkboneblackHost` class，`core/host/inkboneblack/InkboneblackHost.kt:17`，文件 249 行 —— 骨黑墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，骨炭钳制、 哑黑深度折算与返灰判定收口在本类，接线侧只能发事件不能就地
- `BoneblackSpec` data class，`core/host/inkboneblack/InkboneblackModel.kt:14`，文件 73 行 ⚠同名2处 —— 骨黑墨规格（不可变，外部只读）。 @property boneCharG 骨炭量（g），钳到 [0, 100]（判据①）。 @propert
- `BoneblackState` data class，`core/host/inkboneblack/InkboneblackModel.kt:26`，文件 73 行 ⚠同名2处 —— 骨黑墨状态快照（不可变，外部只读）。 @property spec 当前骨黑墨规格；未设骨炭时骨炭恒 0、时长 0（判据⑥ Empty 口径
- `InkboneblackEvent` sealed interface，`core/host/inkboneblack/InkboneblackModel.kt:33`，文件 73 行 —— 事件封闭集合：骨黑墨发动作，墨色规则收口在 [InkboneblackHost]。 *
- `InkboneblackMark` enum class，`core/host/inkboneblack/InkboneblackModel.kt:46`，文件 73 行 —— 本包内收口标记：常规接受  越界钳制  返灰  同参幂等  空态拒入  非有限输入进 Failed。 *
- `InkboneblackStage` enum class，`core/host/inkboneblack/InkboneblackModel.kt:67`，文件 73 行 —— 宿主四态：Ready  Degraded（有 clamped  ashen） Empty（未设骨炭） Failed。 *
- `InkboneblackStats` data class，`core/host/inkboneblack/InkboneblackStats.kt:12`，文件 36 行 —— 骨黑墨统计只读快照（为什么这样做：累计计数与状态判定分离，Host 迁移不读统计； 适用条件：后续壳层接线观测打点只消费 [snapshot
