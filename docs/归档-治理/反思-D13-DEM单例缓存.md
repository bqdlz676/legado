# 反思 · D13 DEM 单例缓存

1. **做了什么**：在 `ui/map/sandbox` 新增纯 JVM `DemTerrainCache`（单飞 + 订阅 + 清理），把 `DemTerrainLoader` 改成只读缓存 + `Dispatchers.Default` 后台解码，沙盘 / 回放两处改 DisposableEffect 订阅式接线；基线 HEAD `4493d43`，改动未提交。
2. **踩的坑 / 教训**：订阅式接线最容易漏的是「触发解码」和「读缓存」分开——组合期只许 `peek`，`load` 触发必须落进 `DisposableEffect`；其次是失败缓存不能造一个 `degraded=true` 的真值实例，否则 `ReplayGround.isDegraded` 会把「全局曾失败」误读成本次退化。
3. **我可能判断错的地方**：`onTrimMemory` 档位取 `TRIM_MEMORY_BACKGROUND` 以上才清，偏保守；若系统在更低档位就施压，常驻约 4.0 MiB 的网格（1024×1024 `IntArray`）可能留得偏久，真机内存表现未验证。后台解码未压线程优先级，与首帧的 CPU 竞争幅度是推断，没实测。
4. **遗留未决项**：回放导演随高程键重建会丢告警台账等帧状态；域外 crossing/globe 栅格是否同类重复解码未排查；单测未在本地编译链实跑，真值待云端 CI。
5. **给下任的提醒**：动这块前先回仓库复核 `docs/路线-D13-DEM单例缓存.md` §三判据与 `ReplayGround.isDegraded` 口径；`decodeOverride` 是测试桩不是生产入口；不要把缓存层引到 Android / Compose 类型，保持纯 JVM 可压测。
