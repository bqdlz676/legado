# core / core/perf 类清单（机检）

类 2 个，跨文件 2 个，其中简单类名在他处另有同名 0 个。

- `FrameBudgetAllocator` object，`core/perf/FrameBudgetAllocator.kt:25`，文件 422 行 —— 帧预算分配纯函数内核（零平台依赖，可纯 JVM 单测）。 为什么归 core：每帧可用的毫秒预算如何在「粒子  笔画  排版  预取」等任务
- `SkyDegradeLadder` object，`core/perf/SkyDegradeLadder.kt:31`，文件 326 行 —— 星空「帧预算降级阶梯与恢复迟滞」纯 JVM 内核件（core 纯判定，零平台依赖）。 归属理由：星空整体降级（连续 3 帧超预算 → 关流星
