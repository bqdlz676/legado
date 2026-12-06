# app / help/audio 类清单（机检）

类 14 个，跨文件 9 个，其中简单类名在他处另有同名 0 个。

- `CachedAudio` internal data class，`help/audio/AudioCacheManager.kt:36`，文件 424 行
- `AudioCacheManager` object，`help/audio/AudioCacheManager.kt:41`，文件 424 行
- `AudioCachePolicy` object，`help/audio/AudioCachePolicy.kt:9`，文件 154 行
- `CachedAudioFile` internal data class，`help/audio/AudioCachePolicy.kt:131`，文件 154 行
- `AudioCacheMetadata` internal object，`help/audio/AudioCachePolicy.kt:137`，文件 154 行
- `BgmAssetStatus` enum class，`help/audio/bgm/BgmAssetEntry.kt:10`，文件 49 行 —— D26 推演 BGM 资产登记状态。 [PLACEHOLDER]：占位条目，真实素材未入库，非 CC0 成品资产，不计入授权成品计数 （do
- `BgmAssetEntry` data class，`help/audio/bgm/BgmAssetEntry.kt:33`，文件 49 行 —— 单段 BGM 资产登记条目（机读清单条目）。 字段对齐 docs路线-D26-推演BGM.md:137 与 docs路线-D26-推演BGM
- `BgmAssetKeys` object，`help/audio/bgm/BgmAssetKeys.kt:11`，文件 36 行 —— D26 推演 BGM 五段资产键位常量。 五段片段表：docs落文-规格切片切片-22-推演BGM.md:39 至 docs落文-规格切片切
- `BgmAssetRegistry` object，`help/audio/bgm/BgmAssetRegistry.kt:11`，文件 81 行 —— D26 推演 BGM 资产注册表（批 1 · 占位期）。 五段条目对照 docs落文-规格切片切片-22-推演BGM.md:39 至 :43
- `BgmController` object，`help/audio/bgm/BgmController.kt:19`，文件 189 行 —— D26 推演 BGM 控制器 · 批 2 链路接线（六路径切轨；不挂真实资产、不接沙盘 UI）。 范围依据：docs路线-D26-推演BGM
- `BgmPhase` enum class，`help/audio/bgm/BgmPhase.kt:12`，文件 31 行 —— D26 推演 BGM 阶段六路径。 语义锁死自规格表：docs落文-规格切片切片-22-推演BGM.md:17 至 docs落文-规格切片切
- `BgmWarningSink` interface，`help/audio/bgm/BgmPlaceholderPool.kt:9`，文件 60 行 —— BGM 降级告警口（可注入测试桩）。 为什么独立接口：仓内 AppLog 依赖 appCtx  EventBus  android.util
- `BgmPlaceholderPool` class，`help/audio/bgm/BgmPlaceholderPool.kt:30`，文件 60 行 —— D26 推演 BGM 占位池（批 1 · 不挂真实资产、不实例化任何播放通道）。 实现 [BgmController.BgmPool]：五键
- `BgmSwitch` enum class，`help/audio/bgm/BgmSwitch.kt:11`，文件 33 行 —— D26 推演 BGM 三态开关。 三态口径：docs落文-规格切片切片-22-推演BGM.md:70—— 🔊 BGM 开（默认） 🔈 BGM
