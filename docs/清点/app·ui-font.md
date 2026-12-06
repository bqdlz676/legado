# app / ui/font 类清单（机检）

类 13 个，跨文件 9 个，其中简单类名在他处另有同名 1 个。

- `AndroidFontSource` internal class，`ui/font/AndroidFontSource.kt:15`，文件 32 行 —— [FontAssetSource] 的 Android 实现：从 [android.content.res.AssetManager] 读内
- `FontItem` data class，`ui/font/FontAdapter.kt:22`，文件 88 行 ⚠同名2处
- `FontAdapter` class，`ui/font/FontAdapter.kt:27`，文件 88 行
- `FontAssetSource` interface，`ui/font/FontAssetSource.kt:15`，文件 38 行 —— 资产读取缝：把 Android [android.content.res.AssetManager] 隔离在接口之后， 使注册表  缓存  
- `FontHandleLoader` interface，`ui/font/FontAssetSource.kt:33`，文件 38 行 —— 字体句柄构造缝：Android 侧把字节包成 [android.graphics.Typeface]； 单测侧用假句柄验证缓存与兜底编排。 
- `FontLoadResult` sealed interface，`ui/font/FontLoadResult.kt:12`，文件 57 行 —— 字体加载结果。五种状态覆盖切片-14 要求的全部兜底路径： 命中加载成功  子集缺失  超出体积红线被拒  资产损坏加载失败  （兜底取用见
- `FontRegistry` object，`ui/font/FontRegistry.kt:18`，文件 84 行 —— 字体注册表：角色 → 加载结果的进程级缓存与决策编排（纯 Kotlin，可在 JVM 单测跑通）。 编排顺序（每个角色只探一次，缺失  失败
- `FontLoadStrategy` enum class，`ui/font/FontRole.kt:24`，文件 153 行 —— 加载策略（对应切片-14 各行「加载策略」列）。 *
- `FontFallbackKind` enum class，`ui/font/FontRole.kt:39`，文件 153 行 —— 兜底字体族（内置子集缺失  加载失败  超体积时回落，不崩、不出空白态）。 *
- `FontRole` enum class，`ui/font/FontRole.kt:62`，文件 153 行 —— 字体角色契约。[candidateAssets] 按优先级排列，命中目录内第一个存在的文件即加载。 @param maxSubsetByte
- `FontSelectDialog` class，`ui/font/FontSelectDialog.kt:46`，文件 275 行 —— 字体选择对话框
- `InkFontLoader` object，`ui/font/InkFontLoader.kt:21`，文件 106 行 —— U9 字体系统 Android 收口（切片-14）。 职责： - 启动早期 [init] 预载正文  标题两个首屏角色（[FontLoadS
- `FontFallbackParams` object，`ui/font/contract/FontFallbackParams.kt:16`，文件 74 行 —— S-14 字体回退 · 契约层参数单源（平台无关层，纯数值与纯函数，不引用任何 Android  Compose 类型， 普通 JVM 单测
