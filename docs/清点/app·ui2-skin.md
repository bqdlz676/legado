# app / ui2/skin 类清单（机检）

类 8 个，跨文件 8 个，其中简单类名在他处另有同名 0 个。

- `SkinMissStats` class，`ui2/skin/compose/SkinMissStats.kt:13`，文件 32 行 —— 皮肤未命中计数的可合并单态（monoid）。 代数性质： - 单位元：[Zero] 满足 `Zero merge x == x`； - 结合
- `SkinMaterial` data class，`ui2/skin/model/SkinMaterial.kt:13`，文件 21 行 —— 纸面  织物质感参数，全部纯数值，零 Compose 依赖。 @property silkWeaveDensity 经纬线密度：0f 无纹理
- `SkinMotion` data class，`ui2/skin/model/SkinMotion.kt:16`，文件 53 行 —— 动效预算：弹簧参数、时长阶梯、粒子预算与降级阈值，纯数值可单测。 @property springStiffness 弹簧刚度，必须 ≥0。
- `SkinPalette` data class，`ui2/skin/model/SkinPalette.kt:19`，文件 98 行 —— 皮肤色板：全部以 0xAARRGGBB 的 [Long] 存放，不依赖 Compose Color， 保证可在纯 JVM 单测里计算、可序列
- `BuiltinSkins` object，`ui2/skin/spec/BuiltinSkins.kt:12`，文件 203 行 —— 三套内置皮肤：绢帛墨金（暗）、青瓷夜雨（暗）、宣纸素白（亮）。 每套 26 个色槽一个不缺，颜色取向见各属性 KDoc。
- `SkinRegistry` object，`ui2/skin/spec/SkinRegistry.kt:9`，文件 31 行 —— 内置皮肤注册表：查找失败回落 [default] 并记一次 miss，不崩。 miss 计数供灰度观测「未知皮肤 id」的调用面，测试与上层
- `SkinSpec` data class，`ui2/skin/spec/SkinSpec.kt:12`，文件 58 行 —— 一套皮肤的完整契约：色板  材质  动效  字体阶梯。 纯 Kotlin 数据类，零 Compose 依赖，便于单测、序列化与跨层传递。
- `SkinType` data class，`ui2/skin/spec/SkinType.kt:13`，文件 21 行 —— 字体阶梯：字族标识、字号缩放、行高、字距与字重。 @property fontFamilyRes 字族资源标识（资源名或样式 key，由渲染
