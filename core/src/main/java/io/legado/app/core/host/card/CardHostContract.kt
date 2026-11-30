package io.legado.app.core.host.card

/**
 * D29 卡片功能单元 · 交互契约（功能侧冻结项，视觉接缝）。
 *
 * 〔边界口径〕与 [io.legado.app.core.host.ReadingHost] /
 * [io.legado.app.core.host.SheetHostContract] 同一纪律：本契约只声明卡片暴露的字段快照
 * [CardContent]、交互状态 [CardHostState]、用户输入翻译出的动作 [CardHostAction]、迁移规则
 * [Contract]；配色 / 圆角 / 阴影层级 / 间距 / 颗粒 / 字体 / 动效曲线一律归视觉侧，外观槽位
 * 声明见 [CardAppearanceProvider]。core 不持有任何具体色值，也不 import 任何
 * `android.*` / `io.legado.app.ui.*` 类型（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔字段从哪来〕字段与回调逐条对照既有 `app/src/main/java/io/legado/app/ui/card/` 下 12 张
 * 卡片：标题 / 副标题 / 角标 / 封面引用 / 元信息行为通用槽位；变体专属数据（进度比例、阶段数、
 * 开关态、在线标记、排版方向等）进 [CardContent.extras] 键值表，core 不解释取值。
 * 字段与回调的逐条零丢失对照见实现报告第三节。
 */
interface CardHostContract {

    /**
     * 卡片内容快照：纯数据，不携带平台位图 / 字体 / 颜色类型。
     *
     * @param title 主标题（书名 / 条目名 / 类别名 / 专题名等最高一级文字）
     * @param subtitle 副标题（一句题注 / 描述 / 引文 / 出处等次级长文）
     * @param badge 角标（在线标签 / 当前值 / 阶段计数等短标注）；null = 不占角标槽
     * @param coverRef 封面引用：不持有位图，只存引用标识（资源 key / 路径 / uri 串）；null = 无封面
     * @param metaLines 元信息行（作者 / 朝代 / 年份 / 字数 / 国别封号 / 关系等）；顺序即渲染顺序
     * @param extras 变体专属键值透传（进度、阶段数、开关态、在线标记、排版方向等）；core 不解释取值
     */
    data class CardContent(
        val title: String,
        val subtitle: String,
        val badge: String?,
        val coverRef: String?,
        val metaLines: List<String>,
        val extras: Map<String, String> = emptyMap(),
    )

    /**
     * 交互 / 降级态；取值语义对照旧 `CardState` 五态与 B18 契约六态映射，不含任何视觉档位数值。
     * [Idle] 常态；[Pressing] 按压瞬时；[Selected] 点击选中；[Loading] 骨架加载；
     * [Empty] 空态（允许事件）；[Offline] 离线降级（禁点不压淡）；[Disabled] 禁用终态（禁点压淡）。
     */
    enum class CardInteraction { Idle, Pressing, Selected, Loading, Empty, Offline, Disabled }

    /** 空态变体（镜像旧 `EmptyStateCard.EmptyKind`）；仅参与降级态纯函数映射，不携带图标 / 文案。 */
    enum class EmptyVariant { EmptyShelf, NotFound, Offline }

    /**
     * 长按菜单动作（镜像旧 `BookCard.BookCardMenuAction`）。
     * 菜单项 UI 由宿主半屏 Sheet 渲染，core 只回传枚举，不持有菜单布局。
     */
    enum class MenuAction { Pin, ExportAnnotation, Delete }

    /**
     * 交互状态快照：不可变，视觉侧只读它来画，不得就地改状态。
     *
     * @param content 内容槽位快照；任何迁移都不得改写其字段
     * @param interaction 当前交互 / 降级态
     * @param selected 是否已选中（点击迁移结果）
     * @param expanded 是否展开（长按迁移结果；展开中返回键吞并收起）
     * @param visible 是否展示（浮层气泡可见性；false 时宿主不挂命中层）
     * @param slots 列表场景内容槽顺序标识；迁移全程不重排、不丢槽（同 SheetHostContract §5.4 口径）
     */
    data class CardHostState(
        val content: CardContent,
        val interaction: CardInteraction,
        val selected: Boolean,
        val expanded: Boolean,
        val visible: Boolean,
        val slots: List<String>,
    ) {
        companion object {
            /** 常规初始态：未选中、未展开、可见、空闲；slots 为列表内容槽顺序标识，缺省为空。 */
            fun initial(content: CardContent, slots: List<String> = emptyList()): CardHostState =
                CardHostState(
                    content = content,
                    interaction = CardInteraction.Idle,
                    selected = false,
                    expanded = false,
                    visible = true,
                    slots = slots,
                )
        }
    }

    /** 用户输入被视觉侧翻译出的动作；迁移器只认这一封闭集合。 */
    sealed interface CardHostAction {
        /** 整卡点击（旧各卡 `onClick`）；迁移结果为选中。 */
        data object Tap : CardHostAction

        /** 长按（旧 `onLongPressMenu`）；迁移结果为展开，菜单动作枚举由宿主随后解析。 */
        data object LongPress : CardHostAction

        /** 按压开始：按压瞬时反馈时序，不改变选中 / 展开结论。 */
        data object PressStart : CardHostAction

        /** 按压松开：退出按压瞬时态，回到选中或空闲。 */
        data object PressRelease : CardHostAction

        /** 系统返回键；展开态吞并并收起，收起态交还宿主返回栈。 */
        data object BackPressed : CardHostAction

        /** 右滑删除（旧 `onSwipeDelete`）；位移阈值语义见 [Contract.SWIPE_DELETE_THRESHOLD_DP]。 */
        data object SwipeDelete : CardHostAction

        /** 卡内次级入口点击（旧 `onDetailClick`，如「进人物详情」）。 */
        data object DetailTap : CardHostAction

        /** 空态行动按钮点击（旧 `onAction`）。 */
        data object ActionTap : CardHostAction

        /** 浮层外部消失请求（旧 `onDismissRequest`）；遮罩检测由宿主完成。 */
        data object DismissRequest : CardHostAction

        /** 开关行状态回写（旧 `onCheckedChange`）；payload 即新开关值，core 不持久化。 */
        data class ToggleChecked(val checked: Boolean) : CardHostAction

        /** 外部显式设置浮层可见性（旧 `visible` 入参）。 */
        data class SetVisible(val visible: Boolean) : CardHostAction

        /** 外部数据层推入降级态（加载 / 空 / 离线 / 禁用）；视觉侧不得自行改迁移规则。 */
        data class ApplyInteraction(val next: CardInteraction) : CardHostAction
    }

    /**
     * 迁移结果：下一个快照 + 返回键是否被吞并。
     * @param next 迁移后的状态快照
     * @param consumeBack true = 返回键被本卡片吞并（不再上溯宿主）；false = 未吞并，宿主继续处理返回栈
     */
    data class ReduceResult(
        val next: CardHostState,
        val consumeBack: Boolean,
    )

    /** 契约常数与迁移文字声明（视觉侧实现必须满足；外观表现不受约束）。 */
    object Contract {
        /** 必须存在的命中区域（手势落点），视觉侧不得裁掉。 */
        val requiredHitAreas: List<String> = listOf("card-body", "secondary-entry", "action-button")

        /**
         * 右滑删除位移阈值（dp）；镜像旧 `BookCard.kt:124` 的 40dp。
         * 为什么常数在此再写一份：core 纯度闸禁止反向 import ui 包，无法直接引用旧阈值；
         * 双份常数的单源合并留待旧件下沉 core 后收口（登记见实现报告「新发现问题」节）。
         */
        const val SWIPE_DELETE_THRESHOLD_DP: Float = 40f

        /**
         * 被事件闸拦截的降级态：这些态不响应点击 / 长按 / 滑动
         * （对照 B18 `ComponentVisualState.eventsAllowed = false`：Disabled / Loading / Offline）。
         */
        val blockedInteractions: Set<CardInteraction> =
            setOf(CardInteraction.Disabled, CardInteraction.Loading, CardInteraction.Offline)

        /**
         * 状态迁移规则（文字收口，纯函数实现见 [CardHostReducer]）：
         * Idle --Tap--> Selected；Idle --LongPress--> Expanded；Expanded --BackPressed--> 吞并并收起；
         * Disabled / Loading / Offline 不响应 Tap / LongPress / Swipe；内容槽顺序全程不变。
         */
        val transitions: String =
            "Idle--Tap-->Selected; Idle--LongPress-->Expanded; Expanded--BackPressed-->吞并+收起; " +
                "Disabled/Loading/Offline 不响应 Tap/LongPress/Swipe; 内容槽顺序全程不变"
    }
}

/**
 * 分享卡导出文件名纯函数（镜像旧 `ShareCard.shareCardFileName`，`ShareCard.kt:228-234`）。
 *
 * 为什么留纯函数：文件名清洗只做字符串规整，零平台依赖，可纯 JVM 复用；
 * 落盘 / MediaStore / 位图编码等副作用归宿主，本对象不触碰。
 */
object CardExportName {

    /** 文件系统非法字符（`\ / : * ? " < > |`，FAT32 与 Android 存储均禁用）。 */
    private val illegalChars = Regex("""[\\/:*?"<>|]""")

    /**
     * 生成导出文件名 `书名_日期.png`。
     * 书名内非法字符统一替换为 `_`；清洗后为空兜底「未命名」，避免产出 `_日期.png` 无名文件；
     * 日期格式由调用方保证（建议 yyyy-MM-dd）。
     */
    fun build(book: String, date: String): String {
        val safeBook = book.replace(illegalChars, "_").trim().ifEmpty { "未命名" }
        return "${safeBook}_$date.png"
    }
}
