# core / core/pack 类清单（机检）

类 36 个，跨文件 18 个，其中简单类名在他处另有同名 2 个。

- `PackDiskPort` interface，`core/pack/PackDiskPort.kt:17`，文件 156 行 —— 数据包落盘接缝：下载临时件  暂存目录  正式目录  已装索引全部经此缝读写。 为什么单独成缝：安装器要做「写 .part → 校验 → 解
- `MemPackDisk` class，`core/pack/PackDiskPort.kt:56`，文件 156 行 —— 内存假实现：路径 → 字节数组表，供 core 单测注入；目录由文件路径前缀隐式推导。 为什么字节入表：追加  截断  改名三条落盘路径都要
- `InstallOutcome` sealed interface，`core/pack/PackInstaller.kt:11`，文件 149 行 —— 安装结论：整片落位完成  失败（带原因）。失败不影响编排器处理其它片。
- `PackInstaller` class，`core/pack/PackInstaller.kt:30`，文件 149 行 —— 原子落盘安装器：`.part` 校验 → 解包 staging → 成员核对 → rename 到正式目录。 断电  崩溃口径：正式目录只在
- `PackLayout` internal object，`core/pack/PackLayout.kt:13`，文件 33 行 —— 数据包落盘布局常量与路径拼装：下载器  校验器  安装器  索引四处共用同一套口径， 避免各处拼字符串出现 `.part`  `.stagi
- `PackSpec` data class，`core/pack/PackManifest.kt:17`，文件 247 行 —— 一片数据包的清单登记：与契约第四节「每片必备字段」一一对应。 @param packId 片唯一标识；落盘目录与清单索引都以它为准。 @pa
- `PackManifest` data class，`core/pack/PackManifest.kt:33`，文件 247 行 —— 数据包清单载入结果。 为什么保留 [parseError] 而不是失败抛异常：清单在首启可能尚未下发  被截断， 此时内核必须落空清单继续开
- `PackJson` internal object，`core/pack/PackManifest.kt:102`，文件 247 行 —— 最小 JSON 只读解析（纯 JDK），只覆盖清单用到的对象  数组  字符串  数字  布尔  null。 为什么本件独立实现：cored
- `Plan` data class，`core/pack/PackPlanner.kt:11`，文件 181 行 ⚠同名2处 —— 一批规划结论：本轮可下片 + 推迟片及原因 + 自动带上的依赖片。 @param downloads 本轮可下片，按清单原始次序；编排器逐片
- `DepOutcome` private data class，`core/pack/PackPlanner.kt:18`，文件 181 行 —— 依赖解析结果：是否被卡住 + 自动带上片的字节合计（用于扣本批预算）。 *
- `PackPlanner` class，`core/pack/PackPlanner.kt:31`，文件 181 行 —— 下载规划器：给定已装片集合、当前时机快照与用户选择，算出下一批可下片。 判定闸口按次序收口（前一道不过就不看后一道，原因不互相覆盖）： 已装
- `PackState` enum class，`core/pack/PackScheduler.kt:6`，文件 144 行 —— 单片进度状态机：排队 → 下载 → 校验 → 安装 → 完成  失败  取消。 *
- `PackProgress` data class，`core/pack/PackScheduler.kt:22`，文件 144 行 —— 不可变进度快照：编排器每推进一步发一份，UI 层只订阅不改内部状态。 @param downloaded 已落盘字节（下载期口径；校验  安
- `PackScheduler` class，`core/pack/PackScheduler.kt:38`，文件 144 行 —— 批次编排器：取 Planner 结论，逐片走「下载 → 校验 → 安装」链路，进度打成不可变快照回调。 故障隔离：单片失败只进失败表并记降级
- `PackSelection` data class，`core/pack/PackSelection.kt:17`，文件 37 行 —— 用户可选下载选择模型：下哪些片、哪些档位开不开、网络  充电开关，全部由用户显式表达。 核心口径：空 [chosen] 不等于「全选」——P
- `InstalledEntry` data class，`core/pack/PackStore.kt:11`，文件 236 行 —— 一条已装片索引记录：片标识 + 摘要 + 字节数 + 成员清单 + 落位时刻。 @param installedAt 落位时刻（epoch 
- `MemberStatus` sealed interface，`core/pack/PackStore.kt:26`，文件 236 行 —— 成员路径解析状态：在场可读  缺失（带所属片与可否补下标记）。 与 [io.legado.app.core.data.source.Asse
- `PackStore` class，`core/pack/PackStore.kt:49`，文件 236 行 —— 已装片索引：`packinstalled.json` 的内存镜像 + 持久化，兼成员路径反查与容量预估。 幂等口径：同片重复登记，摘要一致则
- `NetworkState` data class，`core/pack/PackTier.kt:9`，文件 84 行 ⚠同名2处 —— 网络时机快照：在线与否 + 是否 WiFi；由平台侧注入，内核不直读系统网络 API。 为什么单独成缝：调度策略要在纯 JVM 单测里被钉住
- `PowerState` data class，`core/pack/PackTier.kt:21`，文件 84 行 —— 电量时机快照：是否充电 + 电量百分比。 百分比越界由档位判定侧夹取，端口自身不校验，避免测试缝被迫复刻平台钳制逻辑。
- `PackTier` enum class，`core/pack/PackTier.kt:37`，文件 84 行 —— 数据包四档分层，与契约《数据包分层 60MiB》第三节 P0–P3 一一对应。 档位策略只回答「当前时机能不能下」，不回答「该不该下」（该不
- `VerifyResult` sealed interface，`core/pack/PackVerifier.kt:8`，文件 102 行 —— 校验结论：通过  失败（带原因）。失败件绝不进正式目录。
- `PackVerifier` class，`core/pack/PackVerifier.kt:31`，文件 102 行 —— 数据包校验器：字节数 → sha256 → 成员存在性，三道全过才放行。 为什么先比字节再比摘要：长度不对的流算摘要没有意义（截断  拼接错
- `DownloadOutcome` sealed interface，`core/pack/RangeDownloader.kt:9`，文件 181 行 —— 下载结论：完成  失败（带原因与尝试次数） 取消（断点保留，日后续传）。
- `RangeDownloader` class，`core/pack/RangeDownloader.kt:37`，文件 181 行 —— 断点续传下载器：按已落盘 .part 字节数发 Range 请求，失败指数退避重试，取消保断点。 续传口径：开场先量 .part 现有长度 
- `StorageGuard` class，`core/pack/StorageGuard.kt:11`，文件 59 行 —— 落盘前空间预检：按待落盘字节总量预留「×2 + 余量」。 为什么 ×2：下载期 .part 与解包期 staging 目录会短暂共存（正式 
- `Transport` interface，`core/pack/Transport.kt:16`，文件 30 行 —— 网络下载接缝：Range 续传只认这一组方法，core 不直引 OkHttp  平台下载器。 为什么单独成缝：下载内核要在纯 JVM 单测里
- `PackResolvedAsset` data class，`core/pack/wire/PackAssetResolver.kt:16`，文件 58 行 —— 包内解析结论：四级分级沿用 [ResolvedAsset]，Missing 额外带可补下片与档位。 @param delegate 底层解析
- `PackAssetResolver` class，`core/pack/wire/PackAssetResolver.kt:38`，文件 58 行 —— 包内解析器：在 [AssetResolver] 之上加一层「包内归属」标注，输出仍是四级 Healthy  Unlisted  Drifte
- `PackAssetSource` class，`core/pack/wire/PackAssetSource.kt:15`，文件 48 行 —— 包内优先资产源：先在已装片正式目录按成员路径取字节，未命中回落注入的内置源（P0 assets）。 为什么加这一层：解析层只认 [Asset
- `PackRef` data class，`core/pack/wire/PackPresenceIndex.kt:14`，文件 138 行 —— 一条归属引用：成员路径落在哪一片、该片档位。 @param packId 片标识；[tier] 取清单登记档位，清单未登记时为 null。
- `PackPresenceIndex` class，`core/pack/wire/PackPresenceIndex.kt:31`，文件 138 行 —— 成员路径在场  可补下反查索引：由 [PackStore] 已装索引 + [PackManifest] 清单反推，供 O(1) 查询。 为什
- `PackRemovalHooks` class，`core/pack/wire/PackRemovalHooks.kt:12`，文件 27 行 —— 卸载钩子：摘片后立刻清在场索引对应项，相关成员路径当轮查询即落 Missing，不留脏命中。 为什么独立成缝：卸载动作归 [PackStor
- `PackWired` data class，`core/pack/wire/PackWiring.kt:16`，文件 68 行 —— 装配产物：解析器 + 在场索引 + 卸载钩子，三处共享同一套索引与日志。 为什么一并带出：卸载链路必须拿到索引引用才能在摘片后清在场归属；只
- `PackWiring` object，`core/pack/wire/PackWiring.kt:29`，文件 68 行 —— 装配入口：把已装片索引  清单  内置源  降级日志接成一个 [PackAssetResolver]。 依赖缺失口径：任一依赖为 null 
- `AbsentAssetSource` private object，`core/pack/wire/PackWiring.kt:63`，文件 68 行 —— 全缺占位源：所有查询落空，供内置源未注入时兜底，不崩装配链。 *
