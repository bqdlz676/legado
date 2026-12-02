package io.legado.app.core.annotate

/**
 * 批注可见性过滤状态机：屏蔽条件模型 + 五态封闭结果，纯规则内核（零平台依赖，纯 JVM 可测）。
 *
 * 为什么归 core：「哪些批注按类型 / 章节 / 批注员被藏起」是不依赖阅读页、不依赖持久化的纯口径；
 * 本件只持有条件模型与状态类型，不读时钟、不持有视图、不 import `android.*` 与 `io.legado.app.ui.*`
 * （纯度闸 `data_scripts/check-core-purity.py` 机械判红）。条件的增删交互、屏蔽后回显归接线层。
 *
 * 〔与既有 annotate 件的分工〕
 * - [AnnotationAnchor] / `AnchorRelocator` 管正文修订后把批注钉回新区间，回答「批注落在哪段文字」；
 *   本件不碰区间与指纹匹配，只读条目上的类型 / 章节 / 批注员三个过滤键。
 * - `HighlightLayerGrouping.MarkerType` 的类型枚举用于同位置叠合排序；本件类型码沿用其识别码口径
 *   （annotation / excerpt / bookmark），但不复用该类，避免过滤层反向耦合归组层。
 * - [AnnotationThread] 的按作者过滤作用于回复线程内的单作者检索；本件过滤整张批注列表，
 *   三条件组合并出状态快照，职责不重叠。
 *
 * 〔口径冻结〕
 * - 条件分方向：[VisibilityAction.Hide] 屏蔽命中项，[VisibilityAction.Allow] 显式放行命中项；
 *   同一轴同一对象两种方向并存即矛盾，落 [VisibilityState.Invalid]，不静默取一侧。
 * - 条件对象空白（类型码 / 批注员）、章节序号为负、条目标识空白均为显式封闭分支，禁 `null` 兜底、
 *   禁默认值降级、禁静默截断条件集。
 */
object AnnotationVisibilityState {

    /**
     * 条件数上限：去重后不同条件条数不得超过此值。
     *
     * 兜底取值（规格切片未载明可见性过滤条件上限）：阅读过滤面板常规组合为 3 种类型 + 少量章节 /
     * 作者，取 12 覆盖日常配置；超限说明条件集失控，由上层收敛拆分，内核不在过滤时静默丢弃条件。
     * 阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_RULE_COUNT: Int = 12

    /**
     * 条件作用方向：屏蔽命中项，或显式放行命中项；放行优先于屏蔽。
     */
    enum class VisibilityAction {
        /** 命中条件的条目进入屏蔽快照。 */
        Hide,

        /** 命中条件的条目强制保留，即使同时命中屏蔽条件。 */
        Allow,
    }

    /**
     * 条件轴：过滤键所在的批注字段。
     */
    enum class RuleAxis {
        /** 按批注类型（类型识别码）。 */
        Type,

        /** 按章节（0 起始章序号）。 */
        Chapter,

        /** 按批注员（发言者标识）。 */
        Annotator,
    }

    /**
     * 可见性条件（不可变纯数据；过滤函数只读它，不就地改动）。
     *
     * 同一轴 + 同一对象键的 [subjectKey] 用于矛盾检测与幂等去重；三种轴互斥，条件之间不做交叉推导。
     */
    sealed interface VisibilityRule {

        /** 条件方向：屏蔽或放行。 */
        val action: VisibilityAction

        /** 条件轴。 */
        val axis: RuleAxis

        /** 同轴同对象的分组键，形如 `type:annotation` / `chapter:3` / `annotator:砚秋`。 */
        val subjectKey: String

        /**
         * 按类型屏蔽 / 放行：匹配条目类型识别码。
         *
         * @param action 条件方向
         * @param typeCode 类型识别码；口径同 `MarkerType.code`，空白为脏数据由入口判拒
         */
        data class ByType(
            override val action: VisibilityAction,
            val typeCode: String,
        ) : VisibilityRule {
            override val axis: RuleAxis = RuleAxis.Type
            override val subjectKey: String = "type:$typeCode"
        }

        /**
         * 按章节屏蔽 / 放行：匹配条目所在 0 起始章序号。
         *
         * @param action 条件方向
         * @param chapterIndex 章节序号；负值为脏数据由入口判拒
         */
        data class ByChapter(
            override val action: VisibilityAction,
            val chapterIndex: Int,
        ) : VisibilityRule {
            override val axis: RuleAxis = RuleAxis.Chapter
            override val subjectKey: String = "chapter:$chapterIndex"
        }

        /**
         * 按批注员屏蔽 / 放行：匹配条目批注者标识。
         *
         * @param action 条件方向
         * @param annotator 批注员标识；空白为脏数据由入口判拒
         */
        data class ByAnnotator(
            override val action: VisibilityAction,
            val annotator: String,
        ) : VisibilityRule {
            override val axis: RuleAxis = RuleAxis.Annotator
            override val subjectKey: String = "annotator:$annotator"
        }
    }

    /**
     * 条件非法原因码；每条非法快照带原因码与可展示细节，不解释为「过滤已完成」。
     */
    enum class InvalidReason {
        /** 同一轴同一对象既屏蔽又允许，方向互相矛盾。 */
        Contradiction,

        /** 去重后条件数超过 [MAX_RULE_COUNT]。 */
        OverLimit,

        /** 条件对象空白或越界：类型码 / 批注员为空白、章节序号为负。 */
        InvalidSubject,
    }

    /**
     * 待过滤批注条目（不可变纯数据；原值在屏蔽分支也不丢，供回显核对）。
     *
     * @param id 条目唯一标识；空白为脏数据，入口落失败分支
     * @param typeCode 类型识别码：annotation / excerpt / bookmark；未登记类型不判脏，照常参与匹配
     * @param chapterIndex 0 起始章序号；负值为脏数据，入口落失败分支
     * @param annotator 批注员标识
     */
    data class VisibleAnnotation(
        val id: String,
        val typeCode: String,
        val chapterIndex: Int,
        val annotator: String,
    )

    /**
     * 被屏蔽条目：原值保留，回读命中的全部屏蔽条件；放行条件不记入命中列表。
     *
     * @param annotation 被屏蔽的原始条目
     * @param matchedRules 命中该条目的屏蔽条件（方向均为 [VisibilityAction.Hide]），按条件集原序
     */
    data class HiddenEntry(
        val annotation: VisibleAnnotation,
        val matchedRules: List<VisibilityRule>,
    )

    /**
     * 可见性五态封闭结果：全可见 / 部分屏蔽 / 全部屏蔽 / 条件非法 / 失败，五态互斥，禁 `null`。
     */
    sealed interface VisibilityState {

        /**
         * 全可见：条件集为空（或无任何命中），条目全部保留，无屏蔽项。
         *
         * @param retained 全部保留条目，按入参原序
         */
        data class AllVisible(
            val retained: List<VisibleAnnotation>,
        ) : VisibilityState

        /**
         * 部分屏蔽：条件集非空，保留项与屏蔽项并存；条件集原样携带便于回显与撤销。
         *
         * @param rules 通过校验的条件集（已幂等去重）
         * @param retained 未被任何屏蔽条件命中（或被放行条件覆盖）的条目
         * @param hidden 被屏蔽条目，各带命中条件
         */
        data class PartiallyHidden(
            val rules: List<VisibilityRule>,
            val retained: List<VisibleAnnotation>,
            val hidden: List<HiddenEntry>,
        ) : VisibilityState

        /**
         * 全部屏蔽：条件集非空且保留项为空，条目全部进入屏蔽快照。
         *
         * @param rules 通过校验的条件集（已幂等去重）
         * @param hidden 全部被屏蔽条目，各带命中条件
         */
        data class AllHidden(
            val rules: List<VisibilityRule>,
            val hidden: List<HiddenEntry>,
        ) : VisibilityState

        /**
         * 条件非法：条件集自身不成立（矛盾 / 超限 / 对象非法），不过滤任何条目；
         * 原条件集不落地执行，待上层修正后重试。
         *
         * @param reason 非法原因码
         * @param detail 可直接展示给上层核对的中文短句
         * @param offending 触发非法的条件；矛盾态记后出现的对向条件，其余态记首个非法条件，无则为 null
         */
        data class Invalid(
            val reason: InvalidReason,
            val detail: String,
            val offending: VisibilityRule?,
        ) : VisibilityState

        /**
         * 失败：输入条目数据不可用（标识空白 / 章节序号为负），与条件非法区分开；
         * 待数据补齐后可重试，不解释为「已过滤完毕」。
         *
         * @param reason 失败原因（中文短句）
         */
        data class Failed(
            val reason: String,
        ) : VisibilityState
    }
}
