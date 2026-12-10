# 红点 · 性能域（只追加，只有本域能写）

> 一条一行：编号、路径:行号、报错/事实原文片段、run 标识。修好不删行，追加「R-xxx 已修 ｜ sha ｜ 谁修的」。
> 这里是**性能域观察到的红点**，不等于 CI 编译红；编译红以 18 棒的 `docs/红点清单.md` 为准。

- R-P01 ｜ `app/src/main/java/io/legado/app/ui/book/read/ink/InkTokens.kt:264` ｜ `const val CHAPTER_CACHE_RADIUS: Int = 3` 全仓仅有定义、无任何读取点 → 「前后各 3 章缓存」是死常量，60MB 档无驱逐 ｜ 观察：`rg CHAPTER_CACHE_RADIUS app/src/main/java/io/legado/app` 只命中定义行 ｜ 归属 21 棒
- R-P02 ｜ `app/src/main/java/io/legado/app/ui/map/globe/render/DrawBudget.kt:9-11` ｜ 原文「红线：手机端 ≤15 draw call；LOD0 ≤10，LOD1 ≤14，LOD2≤18」按 **pass 计数**，而 `host/EarthGlobePass.kt:42-203` 按**图元**画（900 星 + 96 道相段 ≈ 1173 次）→ 预算永远绿 ｜ 观察：`GlobeHostBenchTest.kt:113-132` 用 10 个 pass 名断言合格 ｜ 归属 24 棒 / 主控裁口径
- R-P03 ｜ `app/src/main/java/io/legado/app/ui/perf/PerfProbe.kt` ｜ 无宿主：`enabled` 目前只由单测打开，`onDraw` 未接入（接入点在 21/24 棒域）→ 真机 0 份样本 ｜ 观察：`rg "PerfProbe.enabled = true" app/src/main` 零命中
- R-P04 ｜ `app/src/main/java/io/legado/app/App.kt:81-100` ｜ 主线程九项同步调用无任何打点，冷启 1.2s 红线目前不可判定 ｜ 观察：`rg "AppStartupTrace.mark" app/src/main` 零命中（类已就位，宿主未接）
