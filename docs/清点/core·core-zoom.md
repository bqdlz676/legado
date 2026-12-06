# core / core/zoom 类清单（机检）

类 2 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `PinchZoomResolver` object，`core/zoom/PinchZoomResolver.kt:19`，文件 399 行 —— 双指缩放档位求解器（core 纯 JVM 内核 · 只算数值，不做动画）。 〔为什么需要本文件〕阅读页  沙盘双指捏合时，上层只该拿到三件数
- `PinchZoomResult` sealed interface，`core/zoom/PinchZoomResolver.kt:338`，文件 399 行 —— 求解结论封闭集合：边界全部落类型，禁 null  静默降级  空白态。 - [Resolved]：正常收口，带连续系数、目标档、档位结论、焦
