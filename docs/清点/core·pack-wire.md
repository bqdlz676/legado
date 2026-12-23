# core / pack/wire 类清单（机检）

类 9 个，跨文件 5 个，其中简单类名在他处另有同名 0 个。

- `PackResolvedAsset` data class，`core/pack/wire/PackAssetResolver.kt:16`，文件 58 行 —— 包内解析结论：四级分级沿用 [ResolvedAsset]，Missing 额外带可补下片与档位。 @param delegate 底层解析
- `PackAssetResolver` class，`core/pack/wire/PackAssetResolver.kt:38`，文件 58 行 —— 包内解析器：在 [AssetResolver] 之上加一层「包内归属」标注，输出仍是四级 Healthy  Unlisted  Drifte
- `PackAssetSource` class，`core/pack/wire/PackAssetSource.kt:15`，文件 48 行 —— 包内优先资产源：先在已装片正式目录按成员路径取字节，未命中回落注入的内置源（P0 assets）。 为什么加这一层：解析层只认 [Asset
- `PackRef` data class，`core/pack/wire/PackPresenceIndex.kt:14`，文件 138 行 —— 一条归属引用：成员路径落在哪一片、该片档位。 @param packId 片标识；[tier] 取清单登记档位，清单未登记时为 null。
- `PackPresenceIndex` class，`core/pack/wire/PackPresenceIndex.kt:31`，文件 138 行 —— 成员路径在场  可补下反查索引：由 [PackStore] 已装索引 + [PackManifest] 清单反推，供 O(1) 查询。 为什
- `PackRemovalHooks` class，`core/pack/wire/PackRemovalHooks.kt:12`，文件 27 行 —— 卸载钩子：摘片后立刻清在场索引对应项，相关成员路径当轮查询即落 Missing，不留脏命中。 为什么独立成缝：卸载动作归 [PackStor
- `PackWired` data class，`core/pack/wire/PackWiring.kt:16`，文件 68 行 —— 装配产物：解析器 + 在场索引 + 卸载钩子，三处共享同一套索引与日志。 为什么一并带出：卸载链路必须拿到索引引用才能在摘片后清在场归属；只
- `PackWiring` object，`core/pack/wire/PackWiring.kt:29`，文件 68 行 —— 装配入口：把已装片索引  清单  内置源  降级日志接成一个 [PackAssetResolver]。 依赖缺失口径：任一依赖为 null 
- `AbsentAssetSource` private object，`core/pack/wire/PackWiring.kt:63`，文件 68 行 —— 全缺占位源：所有查询落空，供内置源未注入时兜底，不崩装配链。 *
