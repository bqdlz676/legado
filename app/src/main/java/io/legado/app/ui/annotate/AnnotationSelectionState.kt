package io.legado.app.ui.annotate

/**
 * WB295 · 批注列表选择互斥状态机模型（纯 Kotlin，零平台依赖）。
 *
 * 为什么存在：批注列表在「单选（点按预览，至多一条）」与「多选（勾选批量处理）」两种选择
 * 模式之间互斥切换；本件把选择模式、条目全集、选择集、拒绝原因与输入事件收敛到 sealed
 * 结构，六类边界显式留痕：选中 id 不存在、重复选中同一 id、空全集全选 / 反选、模式非法
 * 切换、选择集超上限、删除项后选择集为空；消费方穷尽分支，禁 null 兜底、禁静默截断降级。
 *
 * 〔分工〕本件只定义数据模型、阈值、状态与事件；迁移编排纯函数见 [AnnotationSelectionResolver]。
 * 条目分组归 core/annotate 的 AnnotationListGrouper，可见性过滤归 AnnotationVisibilityFilter，
 * 本件不引用其符号；批量换色变更记录归 ui/highlight 的 HighlightBulkChangeState，选择集归本件。
 */

// ─────────────────────────── 集中阈值 ───────────────────────────

/**
 * 选择集集中阈值：选择条数上限只在此处出现一次，改口径只改本对象，机器与单测一律引用本表，
 * 不在分支里散落魔法数。
 */
object AnnotationSelectionLimits {

    /**
     * 选择集允许保留的最大条目数；超出整案拒绝、不截断后段。
     *
     * W21 兜底口径：`docs/落文-规格切片/` 01–27 各切片与 `docs/落文-设计规格.md` 未单列
     * 批注列表选择集条数上限；取值沿用同仓多选批量上限先例
     * `HighlightUndoLimits.MAX_BULK_SIZE = 100`（app/src/main/java/io/legado/app/ui/highlight/
     * HighlightUndoState.kt:23），一次勾选批量处理的常见量级低于撤销批量上限；选择集与批量
     * 变更记录口径对齐，超出整批拒绝。
     */
    const val MAX_SELECTION_SIZE: Int = 100
}

// ─────────────────────────── 选择模式 ───────────────────────────

/**
 * 列表选择模式：单选至多一条，多选可勾选多条；两种模式互斥，切换规则见
 * [AnnotationSelectionResolver]。
 */
enum class AnnotationSelectionMode(val code: String) {

    /** 单选：点按一条即替换既有选择，选择集大小恒 ≤ 1。 */
    SINGLE("single"),

    /** 多选：勾选式成员集合，选择集大小受 [AnnotationSelectionLimits.MAX_SELECTION_SIZE] 约束。 */
    MULTI("multi");

    companion object {

        /**
         * 按识别码解析模式；封闭合法集为 [SINGLE] / [MULTI] 的 code 与中文别名。
         *
         * @return 命中枚举；空白或未识别码返回 null，由机器落
         *         [AnnotationSelectionRejectReason.INVALID_MODE]，不就近取相邻模式兜底。
         */
        fun fromCode(code: String?): AnnotationSelectionMode? = when (code?.trim()) {
            SINGLE.code, "单选" -> SINGLE
            MULTI.code, "多选" -> MULTI
            else -> null
        }
    }
}

// ─────────────────────────── 拒绝原因码 ───────────────────────────

/**
 * 选择互斥机器拒绝原因码；与 [AnnotationSelectionState.Rejected] 分支一一对应，
 * 供上层按码提示，不靠匹配字符串猜状态。
 */
enum class AnnotationSelectionRejectReason {

    /** 选中 / 取消的 id 不在当前条目全集内（含空白或纯空白标识）；不做 trim 后兜底保留。 */
    UNKNOWN_ID,

    /** 重复选中同一 id：该 id 已在选择集中；整案拒绝，不静默转为取消。 */
    DUPLICATE_SELECTION,

    /** 条目全集为空时请求全选 / 反选；不按空默认选集兜底。 */
    EMPTY_UNIVERSE,

    /** 模式识别码为空白或不在封闭合法集内；不就近取相邻模式兜底。 */
    INVALID_MODE,

    /** 选择集条数超过 [AnnotationSelectionLimits.MAX_SELECTION_SIZE]；整案拒绝、不截断后段。 */
    OVER_LIMIT,

    /** 取消选中一个本就不在选择集内的 id；不做静默无操作兜底。 */
    ABSENT_SELECTION,
}

// ─────────────────────────── 密封状态 ───────────────────────────

/**
 * 选择互斥状态机密封状态；消费方必须穷尽两个分支，漏分支不得回退默认态。
 */
sealed interface AnnotationSelectionState {

    /**
     * 活跃态：当前选择模式、条目全集与选择集。
     *
     * @property mode 当前选择模式；单选时 [selected] 大小恒 ≤ 1。
     * @property items 当前条目全集标识，按字典序升序；机器就地不改入参列表。
     * @property selected 选择集成员；输出清单按字典序升序，确定序不依赖 hash 序。
     */
    data class Active(
        val mode: AnnotationSelectionMode,
        val items: List<String>,
        val selected: Set<String>,
    ) : AnnotationSelectionState {

        /** 选择集条数；空集为 0。 */
        val selectedCount: Int get() = selected.size

        /** 选择集标识清单，按字典序升序；输出确定、不依赖输入遍历次序。 */
        val selectedIds: List<String> get() = selected.sorted()

        /** 某 id 是否在选择集内；成员关系查询。 */
        fun isSelected(id: String): Boolean = id in selected
    }

    /**
     * 拒绝：边界输入显式留痕；[reason] 归类，[message] 带人读取值，不回退默认模式 / 默认选集。
     */
    data class Rejected(
        val reason: AnnotationSelectionRejectReason,
        val message: String,
    ) : AnnotationSelectionState
}

// ─────────────────────────── 事件 ───────────────────────────

/**
 * 选择互斥输入事件；状态机为纯函数，事件只携带本次入参，不持有可变状态、不读时钟。
 */
sealed interface AnnotationSelectionEvent {

    /**
     * 载入条目全集：替换当前全集；既有选择集中不在新全集内的标识被确定地剪除。
     *
     * @property ids 条目标识清单；机器去重并按字典序定序，空白标识由
     *               [AnnotationSelectionRejectReason.UNKNOWN_ID] 拦截。
     */
    data class LoadItems(val ids: List<String>) : AnnotationSelectionEvent

    /**
     * 切换选择模式；识别码经 [AnnotationSelectionMode.fromCode] 解析。
     * 进入单选清除既有选择；进入多选保留既有选择。
     */
    data class EnterMode(val code: String) : AnnotationSelectionEvent

    /** 选中一条标识；单选替换既有选择，多选加入成员集。 */
    data class Select(val id: String) : AnnotationSelectionEvent

    /** 取消选中一条标识；该标识必须已在选择集内。 */
    data class Deselect(val id: String) : AnnotationSelectionEvent

    /** 翻转一条标识的选中态：已选则取消，未选则选中。 */
    data class Toggle(val id: String) : AnnotationSelectionEvent

    /** 全选：把条目全集整体纳入选择集；全集为空时拒绝。 */
    object SelectAll : AnnotationSelectionEvent

    /** 反选：选择集变为全集与既有选择集的差集；全集为空时拒绝。 */
    object Invert : AnnotationSelectionEvent

    /**
     * 条目被删除：从全集与选择集中一并剪除所列标识；已不在全集内的标识按集合差集确定处理，
     * 不判未知。
     */
    data class RemoveDeleted(val ids: List<String>) : AnnotationSelectionEvent
}
