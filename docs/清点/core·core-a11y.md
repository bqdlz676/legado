# core / core/a11y 类清单（机检）

类 12 个，跨文件 1 个，其中简单类名在他处另有同名 1 个。

- `ReadingFocusOrder` object，`core/a11y/ReadingFocusOrder.kt:27`，文件 439 行 —— 阅读页无障碍朗读焦点顺序与语义角色规划内核（纯 JVM、确定性规则；零平台依赖、零时钟、零网络）。 为什么归 core：给定一页已排版元素（
- `FocusElementType` enum class，`core/a11y/ReadingFocusOrder.kt:335`，文件 439 行 —— 阅读页元素类型：八类，覆盖正文流、注、媒体与浮层。 CHAPTER_HEADING 标题  BODY_PARAGRAPH 正文  ANNOT
- `FocusRole` enum class，`core/a11y/ReadingFocusOrder.kt:341`，文件 439 行 —— 读屏语义角色：六类，对齐无障碍惯例（标题  段落  注  按钮  图  列表）。 *
- `NoteKind` enum class，`core/a11y/ReadingFocusOrder.kt:344`，文件 439 行 ⚠同名3处 —— 注子类：批注与脚注朗读前缀与上层处置不同，单列保留。 *
- `SkipReason` enum class，`core/a11y/ReadingFocusOrder.kt:347`，文件 439 行 —— 跳过原因：装饰性  重复 id  不可交互浮层；三类互斥，落跳过清单留痕。 *
- `ReadingDirection` enum class，`core/a11y/ReadingFocusOrder.kt:350`，文件 439 行 —— 排版方向：决定视觉主轴；默认横排。 *
- `VisualPoint` data class，`core/a11y/ReadingFocusOrder.kt:353`，文件 439 行 —— 视觉坐标（不可变；x 向右增、y 向下增；单位由上游排版层定义）。 *
- `FocusElement` data class，`core/a11y/ReadingFocusOrder.kt:363`，文件 439 行 —— 阅读页输入元素（不可变）。 @param id 唯一标识；重复 id 仅首现保留。@param type 决定默认角色与朗读前缀。 @par
- `FocusItem` data class，`core/a11y/ReadingFocusOrder.kt:383`，文件 439 行 —— 输出焦点项（不可变；已在最终朗读序中）。 @param elementId 对应输入 id；合并项为首项 id，子项见 [mergedIds
- `SkippedItem` data class，`core/a11y/ReadingFocusOrder.kt:398`，文件 439 行 —— 跳过项（不可变；被剔除但留痕，便于接线层核对焦点树完整性）。 @param reason 跳过类别；[detail] 为中文短句原因，可直接
- `FocusGroup` data class，`core/a11y/ReadingFocusOrder.kt:406`，文件 439 行 —— 就近归组：锚点 + 组内注清单；组内朗读序为锚点先、注紧随。 *
- `FocusOrder` sealed class，`core/a11y/ReadingFocusOrder.kt:417`，文件 439 行 —— 焦点规划封闭结果：就绪  空输入  全跳过 三态互斥，禁 `null`。 视觉高亮、焦点寻迹手势、语音合成不在本件；由后置皮肤  接线层按结
