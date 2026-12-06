# core / core/component 类清单（机检）

类 24 个，跨文件 5 个，其中简单类名在他处另有同名 1 个。

- `ComponentKind` enum class，`core/component/ComponentDescriptor.kt:24`，文件 163 行 —— 组件类型结构与能力契约（core 纯 JVM 内核 · 只描述结构与能力，不描述外观）。 〔为什么需要本文件〕切片-04 列了气泡  半屏 
- `ComponentDescriptor` data class，`core/component/ComponentDescriptor.kt:52`，文件 163 行 —— 单类组件的结构与能力描述（纯数据，不可变）。 @param kind 组件类型 @param slotNames 内容槽位名（顺序即渲染顺序
- `ComponentDescriptors` object，`core/component/ComponentDescriptor.kt:71`，文件 163 行 —— 六类组件的静态描述注册表（功能内核唯一来源）。 〔为什么集中在 object〕避免每类组件各自复制一份态  事件清单；新增组件类型必须在本对
- `ComponentFeedbackChain` object，`core/component/ComponentFeedbackChain.kt:24`，文件 386 行 —— 组件手势 → 反馈编排链（core 纯 JVM 内核 · 功能侧编排项，视觉接缝）。 〔为什么需要本文件〕既有 [ComponentStat
- `GestureKind` sealed interface，`core/component/ComponentFeedbackChain.kt:211`，文件 386 行 —— 手势事件封闭集合：编排链只认这五类原始手势，视觉层把平台指针事件翻译成这里的对象。 〔为什么用 sealed interface〕与 [Co
- `FeedbackEvent` data class，`core/component/ComponentFeedbackChain.kt:236`，文件 386 行 —— 原始手势事件：纯数据，不可变。 @param kind 事件类型 @param timestampMillis 事件时间戳（单调递增，单位毫
- `FeedbackThresholds` data class，`core/component/ComponentFeedbackChain.kt:248`，文件 386 行 —— 阈值集：判定点击  长按  拖拽的两条界值。 @param longPressDurationMillis 长按时长阈值（毫秒）：停留 ≥ 
- `ChainPhase` enum class，`core/component/ComponentFeedbackChain.kt:269`，文件 386 行 —— 链相位：反馈帧沿「静息 → 按压 → 拖拽  长按 → 释放 → 回弹」推进。 〔静息位〕[REST] 是链路起点基线档；正常链路上由按压帧
- `MotionTier` data class，`core/component/ComponentFeedbackChain.kt:298`，文件 386 行 —— 动效档位：只给数值与缓动名，不含任何动画实现。 @param durationMillis 该相位动效时长（毫秒）；0 表示跟手  无过渡 
- `FeedbackFrame` data class，`core/component/ComponentFeedbackChain.kt:313`，文件 386 行 —— 反馈帧：链路上某一相位在某时刻的一档动效数据。 @param phase 链相位 @param tier 该相位动效档位 @param at
- `GestureVerdict` enum class，`core/component/ComponentFeedbackChain.kt:324`，文件 386 行 —— 手势判定结论：一次收口只出一项；互斥时其余候选登记为抑制项。 @param priorityRank 优先级序号：号小优先（DRAG 最高，
- `SuppressedGesture` data class，`core/component/ComponentFeedbackChain.kt:341`，文件 386 行 —— 被抑制手势登记：互斥压下的候选及其原因。 @param verdict 被压下的手势判定 @param reason 压制原因（谁压过谁、优
- `FeedbackChainResult` sealed interface，`core/component/ComponentFeedbackChain.kt:354`，文件 386 行 —— 编排结果封闭集合：四态穷尽，边界全部落类型，禁 null 兜底。 - [Chained]：单手势收口，帧序列完整； - [Conflict]
- `DefaultFeedbackTiers` object，`core/component/ComponentFeedbackChain.kt:374`，文件 386 行 —— 档位表内置默认件：视觉层未自定义时可直接取用；表内数值是档位，不是实现。 *
- `ComponentInteractionContract` interface，`core/component/ComponentInteractionContract.kt:27`，文件 156 行 —— U1 组件交互契约（core 纯 JVM 内核 · 功能侧冻结项，视觉接缝）。 〔边界口径〕与 [io.legado.app.core.ho
- `ComponentState` enum class，`core/component/ComponentStateMachine.kt:27`，文件 206 行 —— 组件七态状态机（core 纯 JVM 内核 · 功能侧冻结项，视觉接缝）。 〔为什么需要本文件〕切片-04:9-10 原文列「默认  悬浮 
- `ComponentEvent` sealed interface，`core/component/ComponentStateMachine.kt:57`，文件 206 行 —— 状态迁移事件封闭集合；迁移器只认本集合，视觉侧把手势  业务回调翻译成这里的对象。 〔为什么用 sealed interface〕与 [io
- `TransitionResult` data class，`core/component/ComponentStateMachine.kt:100`，文件 206 行 ⚠同名2处 —— 迁移结果：下一态 + 是否合法 + 非法原因。 @param next 迁移后的状态；非法迁移时保持 [reduce] 入参原态（不就地改写
- `ComponentStateMachine` object，`core/component/ComponentStateMachine.kt:126`，文件 206 行 —— 组件七态迁移器（纯函数，归功能侧）。 迁移表（态 × 事件 → 态；未列组合一律非法拦截）： - DEFAULT --EnterHover-
- `ForceLayout2` object，`core/component/ForceLayout2.kt:27`，文件 245 行 —— FU-126 力导向布局计算（Fruchterman-Reingold 简化版，纯 JVM 不涉渲染；对照组 2 号件）： 输入节点  边 
- `FNode2` data class，`core/component/ForceLayout2.kt:229`，文件 245 行 —— 节点输入：身份键；坐标由本件按圆周初值与迭代算出，调用方不给起点。 *
- `FEdge2` data class，`core/component/ForceLayout2.kt:238`，文件 245 行 —— 关系边输入（2 号对照形）。 @param a 端点节点 id。 @param b 端点节点 id。 @param weight 边权重；重
- `FPoint2` data class，`core/component/ForceLayout2.kt:241`，文件 245 行 —— 布局后的节点坐标（不可变纯数据，2 号对照形）。 *
- `AggEdge2` internal data class，`core/component/ForceLayout2.kt:244`，文件 245 行 —— 汇总后的内部边：键已规整，权重已累加；不外露给调用方。 *
