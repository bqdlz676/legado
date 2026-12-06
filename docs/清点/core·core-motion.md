# core / core/motion 类清单（机检）

类 2 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `MotionTierPolicy` object，`core/motion/MotionTierPolicy.kt:18`，文件 222 行 —— 动效档位与降级策略（core 纯 JVM 内核 · 只算参数，不做动画）。 〔为什么需要本文件〕上层一次交互动效需要落到哪一档（完整  精简
- `MotionTierResult` sealed interface，`core/motion/MotionTierPolicy.kt:194`，文件 222 行 —— 判定结论封闭集合：两态穷尽，边界全部落类型，禁 null  静默降级  空白态。 - [Resolved]：档位已收口，带时长、弹簧开关、直
