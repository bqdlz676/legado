# app / ui/tool 类清单（机检）

类 5 个，跨文件 3 个，其中简单类名在他处另有同名 0 个。

- `MarxActivity` class，`ui/tool/marx/MarxActivity.kt:40`，文件 201 行 —— D18 马克思研究工具 · 三 Tab 宿主（生平  概念  行迹）。 入口：发现页「马克思」卡片点击跳转本页；数据快照由 [MarxTop
- `AssetMarxHeroSource` class，`ui/tool/marx/MarxHeroSource.kt:18`，文件 51 行 —— 发现页马克思卡片的真实资产端口实现。 读取 `assetstopicsmarx` schema v2 快照（core 归一窗口 + 概念表 
- `PersonSpan` data class，`ui/tool/marx/MarxTopicData.kt:17`，文件 185 行 —— 人物生卒区间；出生  终年缺考为 null。 *
- `MarxConceptView` data class，`ui/tool/marx/MarxTopicData.kt:33`，文件 185 行 —— 概念地图展示条目。 @param id 概念锚点（回源 concepts.id；链关系 prevnext 同口径） @param label
- `MarxTopicData` data class，`ui/tool/marx/MarxTopicData.kt:53`，文件 185 行 —— 主题数据快照：core 内核门面 + 概念视图表 + 人物生卒表。 @param entryPoint core 归一后的时间轴  行迹门面
