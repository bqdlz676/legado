# app / ui/card 类清单（机检）

类 15 个，跨文件 11 个，其中简单类名在他处另有同名 2 个。

- `BattleCardData` data class，`ui/card/BattleCard.kt:54`，文件 267 行 —— 战役横卡数据模型。 @param title 战役名，标题横排 16sp 墨色 Bold；适用：卡内最高一级文字。 @param subti
- `BookCardMenuAction` enum class，`ui/card/BookCard.kt:54`，文件 274 行 —— 长按菜单三动作（规格：置顶  导出批注  删除，竖排三行）；菜单 UI 由宿主半屏 Sheet 渲染，本卡只回传枚举。 *
- `CardState` enum class，`ui/card/CardBase.kt:53`，文件 269 行 —— 卡片交互五态（切片-25 验收判据 5：默认  悬浮  点击  骨架屏  禁用，全部在基座内实现）。 - [Default]：纸白底 + 暖
- `CardVisual` private data class，`ui/card/CardBase.kt:56`，文件 269 行 —— 单态解析出的可视参数；阴影色  底色按态直接选定，数值量（elevation  lift）再走 spring 插值。 *
- `CardTokens` object，`ui/card/CardTokens.kt:33`，文件 159 行 —— 落文 · 卡片基座 Token 唯一来源（切片-25「通用卡片 Token」表逐字落地）。 为什么收口到本对象：验收判据 2 要求纸白  三
- `ClassicBook` data class，`ui/card/ClassicCard.kt:44`，文件 218 行 ⚠同名2处 —— 典籍竖卡数据模型。 @param title 书名；适用：竖排主标题，墨色 Bold。 @param dynasty 朝代；适用：竖排次级标
- `EmptyKind` enum class，`ui/card/EmptyStateCard.kt:45`，文件 305 行 ⚠同名2处 —— 空状态卡变体（切片-25「十一、空状态卡」三分支逐字落地，口径已按规格原文纠正）。 - [EmptyShelf]：暖金实心点 32dp 居中
- `SearchResultCardData` data class，`ui/card/SearchResultCard.kt:49`，文件 214 行 —— 搜索结果卡数据模型。 @param title 书名；适用：首行主标题，14sp 墨色，命中片段朱砂高亮。 @param author 作者
- `ShareBg` enum class，`ui/card/ShareCard.kt:51`，文件 342 行 —— 分享卡四套可选底色；顺序对应规格「纸白  暗色  护眼  宣纸纹理」，调用方按用户选择传入。 *
- `SourceLicense` data class，`ui/card/SourceLicense.kt:20`，文件 30 行 —— 出处许可模型（FU-403 落地类型，Q-855）。 背景：仓内当前 0 条马恩  党史条目、0 份可回灌种子（`docs研究-D18D19
- `TopicCardData` data class，`ui/card/TopicCard.kt:52`，文件 255 行 —— 专题横条卡数据模型。 @param title 专题名；适用：竖排主标题，墨色 Bold 14sp。 @param preview 代表典故
- `HeroKind` enum class，`ui/card/TopicMarxCard.kt:40`，文件 388 行 —— 发现页主题卡两类（切片-25 五「马克思党史卡片」）。 [Marx] 马克思人物卡  [Cpc] 党史卡：规格明确两卡**同尺寸、同布局**
- `HeroSlotState` internal enum class，`ui/card/TopicMarxCard.kt:54`，文件 388 行 —— 卡片槽位渲染态：FILLED 有值渲染条目；PENDING 无数据，统一走待核空态文案，不留白、不占位假数据。 *
- `HeroSlot` internal data class，`ui/card/TopicMarxCard.kt:62`，文件 388 行 —— 条目槽位解析结果。 @param state 有值  待核 @param lines 已清洗（去首尾空白、剔空白项）的条目；PENDING 
- `HeroLicenseSlot` internal data class，`ui/card/TopicMarxCard.kt:84`，文件 388 行 —— 出处许可槽位解析结果；许可对象为 null 或来源名空白 → PENDING。 @param sourceName 来源名；PENDING 
