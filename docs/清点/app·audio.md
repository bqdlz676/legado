# app / audio 类清单（机检）

类 5 个，跨文件 4 个，其中简单类名在他处另有同名 0 个。

- `InkSoundPool` object，`audio/InkSoundPool.kt:19`，文件 151 行 —— D27 全 App 响应音效全局单例（InkSoundPool）。 契约：docs落文-模块契约索引.md:222；实现骨架 docs落文-
- `SfxAssetStatus` enum class，`audio/SfxAssetEntry.kt:10`，文件 47 行 —— D27 音效资产登记状态（对齐 D26 `BgmAssetStatus` 同族口径）。 [PLACEHOLDER]：占位条目，真实素材未入库
- `SfxAssetEntry` data class，`audio/SfxAssetEntry.kt:32`，文件 47 行 —— 单条音效资产登记条目（机读清单条目；字段面对齐 D26 `BgmAssetEntry`）。 字段对照 docs路线-D27-全App音效.m
- `SfxAssetKeys` object，`audio/SfxAssetKeys.kt:17`，文件 86 行 —— D27 全 App 响应音效资产键位常量。 键位表对照 docs落文-规格切片切片-23-全App音效.md:15 至 :28（14 行触发
- `SfxAssetRegistry` object，`audio/SfxAssetRegistry.kt:15`，文件 179 行 —— D27 全 App 响应音效资产注册表（批 01 · 占位期）。 十四行条目对照 docs落文-规格切片切片-23-全App音效.md:15
