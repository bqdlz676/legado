# app / help/chrono 类清单（机检）

类 5 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `ChronoPlaces` object，`help/chrono/ChronoPlaces.kt:20`，文件 181 行 —— 地名时空本体在 C1 侧的置信度闸（纯 Kotlin 内核，不依赖 Android Context  Assets）。 为什么需要这一层：D
- `Chronology` object，`help/chrono/Chronology.kt:24`，文件 559 行 —— 纪年 · 干支 · 朝代图层 · 同年多政权对照（C1 时空锚定引擎，纯逻辑内核）。 职责边界：本类只做「文本 → 候选年代  公元年 → 
- `ContextAnchor` object，`help/chrono/ContextAnchor.kt:21`，文件 369 行 —— ContextAnchor —— 纪年、字词、地名、人物四模块之间唯一的共享状态， 也是全 app 唯一的名称消歧入口（[resolve]）
- `Pauser` object，`help/chrono/Pauser.kt:14`，文件 110 行 —— 断句层（TTS 停顿，契约 §四）。 优先级（高 → 低）： 典故词前后 200ms > 人名后 200ms > 地名前后 150ms > 
- `SourceChannel` enum class，`help/chrono/SourceChannel.kt:14`，文件 32 行 —— 三源交叉渠道（切片-05 §「坐标可信度分层」）。 为什么单独枚举：置信度闸要数「去重后的学术渠道个数」，渠道必须先归类成有限集合， 不能拿
