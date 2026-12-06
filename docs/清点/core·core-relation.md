# core / core/relation 类清单（机检）

类 8 个，跨文件 1 个，其中简单类名在他处另有同名 3 个。

- `ForceLayoutStepper` object，`core/relation/ForceLayoutStepper.kt:22`，文件 324 行 —— 关系图力导向迭代步进器：给定节点、连边与初始坐标，跑调用方指定步数的力导向迭代， 输出新坐标与是否已收敛的标记；只算坐标，不绘制任何节点与连
- `ForceNode` data class，`core/relation/ForceLayoutStepper.kt:230`，文件 324 行 ⚠同名2处 —— 节点输入：id 身份 + 初始二维坐标；不可变，坐标由调用方给定（本层不造随机起点）。 *
- `ForceEdge` data class，`core/relation/ForceLayoutStepper.kt:237`，文件 324 行 ⚠同名2处 —— 关系边输入：两端用节点 id 关联；悬空由入口校验拒绝，不把 id 解析下沉到迭代循环。 *
- `ForceBounds` data class，`core/relation/ForceLayoutStepper.kt:243`，文件 324 行 —— 画布边界矩形：节点坐标被钳入该矩形，孤立点不得飞出画布。 *
- `ForcePoint` data class，`core/relation/ForceLayoutStepper.kt:255`，文件 324 行 —— 布局后的节点坐标：clamped 留痕表示本步是否被边界矩形钳位过。 *
- `ForceLayoutConfig` data class，`core/relation/ForceLayoutStepper.kt:266`，文件 324 行 —— 力参数与阈值集中配置。阈值  系数全部钉在这一处，函数体内不散落魔法数； 改调参只动本类，不碰迭代逻辑。
- `ForceLayoutResult` sealed class，`core/relation/ForceLayoutStepper.kt:291`，文件 324 行 —— 布局结果（sealed）：合法出口与五类拒入出口一一对应，禁 null、禁裸抛。 *
- `RejectionReason` enum class，`core/relation/ForceLayoutStepper.kt:308`，文件 324 行 ⚠同名2处 —— 拒入原因枚举（纯 JVM，无平台类型）。 *
