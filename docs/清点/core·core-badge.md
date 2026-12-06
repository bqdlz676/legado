# core / core/badge 类清单（机检）

类 10 个，跨文件 1 个，其中简单类名在他处另有同名 0 个。

- `BookStateBadge` object，`core/badge/BookStateBadge.kt:32`，文件 445 行 —— 书架「书籍状态角标」裁决与排布纯 JVM 内核件（A 段纯新增，只落本文件与对应单测）。 为什么存在：书架卡片上要挂哪几枚短角标（文件缺失 
- `BadgeCorner` enum class，`core/badge/BookStateBadge.kt:197`，文件 445 行 —— 角位枚举：封面四角。内核只记槽位标识；dp  px 坐标与叠放归视觉层。
- `BadgeTone` enum class，`core/badge/BookStateBadge.kt:214`，文件 445 行 —— 配色语义位：只取样板 P1 规格色板五槽。具体色值由视觉层令牌解析，内核不持裸色值。
- `BadgeDropReason` enum class，`core/badge/BookStateBadge.kt:234`，文件 445 行 —— 落选留痕原因：可回源解释该候选为何没进入选列表。
- `BadgeType` enum class，`core/badge/BookStateBadge.kt:255`，文件 445 行 —— 角标类型封闭集合：类型码  优先级  偏好角位  配色语义位  文案键  兜底文案一处定义。 @property code 类型码（接线层持
- `BookStateSnapshot` data class，`core/badge/BookStateBadge.kt:347`，文件 445 行 —— 书籍状态快照（不可变）：裁决的唯一输入面。字段语义以本件 KDoc 为准； 落库  网络层在此之上拼装，本件不反向依赖它们。 @param 
- `BadgeCapacity` data class，`core/badge/BookStateBadge.kt:364`，文件 445 行 —— 角标容量：同屏数量上限 + 可用角位集合。 @param maxCount 同封面允许悬挂的角标数；0 = 不挂角标（合格候选全部留痕）；<
- `BookBadge` data class，`core/badge/BookStateBadge.kt:390`，文件 445 行 —— 入选角标描述：内核输出面，视觉层只据此绘制，不反查状态字段。 @property type 角标类型（含类型码  优先级  偏好角位  配色
- `DroppedBadge` data class，`core/badge/BookStateBadge.kt:409`，文件 445 行 —— 落选候选留痕：合格但未入选（容量  角位不足），或被互斥规则抑制。 @property type 候选角标类型 @property prio
- `BadgeResult` sealed interface，`core/badge/BookStateBadge.kt:418`，文件 445 行 —— 裁决结果封闭集合：正常 [Ready] + 四个边界态。禁 `null`、禁抛异常、禁静默降级。
