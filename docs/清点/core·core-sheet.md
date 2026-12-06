# core / core/sheet 类清单（机检）

类 4 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `SheetHeightSnapper` object，`core/sheet/SheetHeightSnapper.kt:17`，文件 245 行 —— 半屏卡片三档高度吸附器（core 纯 JVM 功能模块）。 为什么存在：跟手拖拽与抛掷手势归视觉层，松手后落在哪一档（低  中  高  全屏
- `SheetTier` enum class，`core/sheet/SheetHeightSnapper.kt:161`，文件 245 行 —— 吸附档位：低  中  高  全屏 四档。 @param fraction 该档目标高度占屏比例；集中定义于本枚举，规格未给三档数字时按任务缺
- `SnapRequest` data class，`core/sheet/SheetHeightSnapper.kt:186`，文件 245 行 —— 吸附输入请求：屏高、当前高、拖动增量、抛掷速度、内容预估行高集合全部由调用方折算成 px 传入。 @param screenHeight 屏
- `SnapOutcome` sealed interface，`core/sheet/SheetHeightSnapper.kt:202`，文件 245 行 —— 吸附结论封闭集合：合法吸附 [Snapped] 与五类边界态一一对应； 禁 null、禁静默降级、禁空白态，非法输入必须落在下列某一 sea
