package io.legado.app.ui.code

/**
 * 一行源码：0 起逻辑行号 + 该行缩进层级，是折叠区间计算的最小输入单元。
 *
 * 为什么存在：编辑器壳拿到的行级数据体裁不一（折行后可视行 / 逻辑行），折叠内核只认
 * 「行号 + 缩进深度」一对纯数值，不碰行内文本与绘制度量；行号与深度进数据类而非散参，
 * 避免调用方把行号与深度传反。
 *
 * @property lineIndex 逻辑行号（0 起）；同一批输入内必须唯一，输出区间按它定序。
 * @property indentDepth 该行缩进层级（0 起整数；负值属非法输入，落拒绝分支）。
 */
data class CodeFoldLine(
    val lineIndex: Int,
    val indentDepth: Int,
)

/**
 * 一个可折叠区间：闭区间 `[startLine, endLine]`，区间内各行共享同一缩进层级 [depth]。
 *
 * 为什么用起止对 + 深度：折叠态恢复要按区间键比对新旧区间表，键必须同时含起点、止点与
 * 层级；只记起点会在插入 / 删除行后把错位区间误判为仍有效。区间为闭区间，跨度
 * `endLine - startLine + 1`；`endLine < startLine` 为倒置，属非法输入。
 *
 * @property startLine 区间起始逻辑行号（含）。
 * @property endLine 区间结束逻辑行号（含）。
 * @property depth 区间内各行共同缩进层级。
 */
data class CodeFoldRegion(
    val startLine: Int,
    val endLine: Int,
    val depth: Int,
)

/**
 * 折叠区间拒绝原因枚举：空行集 / 缩进为负 / 行数超上限 / 区间数超上限 / 区间倒置五类边界
 * 显式落分支，禁止静默裁剪、吞成合法区间表或补默认折叠态。
 *
 * 为什么用枚举：拒绝类别必须进类型系统，接线层（ViewModel / 编辑器壳）按类别分别提示或
 * 剔除；与自由文本细节互补——类别供 `when` 穷尽判定，细节供人读。
 */
enum class CodeFoldRejectReason {

    /** 行集为空：没有任何一行可参与区间计算；空表不产出区间、不进折叠态。 */
    EMPTY_LINES,

    /** 缩进为负：某行 [CodeFoldLine.indentDepth] < 0；层级方向无定义，拒绝而非钳成 0。 */
    NEGATIVE_INDENT,

    /** 行数超上限：输入行数超过 [CodeFoldLimits.maxLines]；整批拒绝，不逐行继续分组。 */
    LINE_COUNT_LIMIT_EXCEEDED,

    /** 区间数超上限：分组后可折叠区间条数超过 [CodeFoldLimits.maxRegions]；整批拒绝，不裁剪尾部区间。 */
    REGION_COUNT_LIMIT_EXCEEDED,

    /** 区间倒置：某区间 `endLine < startLine`；区间方向必须从上到下，禁止把倒序区间静默交换。 */
    REVERSED,
}

/**
 * 折叠区间结果 sealed 接口：已计算 / 拒绝，两族互斥。
 *
 * 为什么用 sealed：边界状态必须进类型系统，调用方拿不到 `null` 或默认空区间表兜底；
 * 非法输入各走对应 [Rejected] 分支并带原因与可选触发行 / 触发区间，已计算族显式回报
 * 区间表与当前被折叠区间数，不静默置零。
 */
sealed interface CodeFoldState {

    /**
     * 已计算：行集通过全部校验，携带当前区间表、恢复后的折叠态集合与折叠条数。
     *
     * @property regions 当前可折叠区间表，按起始行稳定升序；同起点按止点、再按深度升序。
     * @property folded 当前仍有效的已折叠区间集合；纯计算（未做恢复）时为空集。
     * @property foldedCount 已折叠区间条数，等于 [folded] 大小，显式回报不静默置零。
     */
    data class Computed(
        val regions: List<CodeFoldRegion>,
        val folded: Set<CodeFoldRegion>,
        val foldedCount: Int,
    ) : CodeFoldState

    /**
     * 拒绝：空行集 / 缩进为负 / 行数超上限 / 区间数超上限 / 区间倒置；不分组、不降级，
     * 交接线层报错或剔除。
     *
     * @property reason 拒绝类别，供 `when` 穷尽判定。
     * @property detail 可读细节（实际取值 / 成因），供接线层展示核对。
     * @property offendingLine 触发缩进为负的行号；无行定位时为 null。
     * @property offendingRegion 触发倒置的原始区间；非区间类拒绝时为 null。
     */
    data class Rejected(
        val reason: CodeFoldRejectReason,
        val detail: String,
        val offendingLine: Int? = null,
        val offendingRegion: CodeFoldRegion? = null,
    ) : CodeFoldState
}

/**
 * 折叠区间阈值配置：行数上限、区间数上限、最小可折叠行数三处口径集中一处，散落在分组器
 * 里的魔法数一律视为缺陷；校验与测试共用同一口径。
 *
 * @property maxLines 单批输入行数上限；超过即整批拒绝，不逐行继续分组。
 * @property maxRegions 分组后可折叠区间条数上限；超过即整批拒绝，不静默裁剪尾部区间。
 * @property minFoldableLines 区间最小可折叠行数：跨度不足该值的行组丢弃，不进区间表。
 */
data class CodeFoldLimits(
    val maxLines: Int,
    val maxRegions: Int,
    val minFoldableLines: Int,
) {

    companion object {

        /**
         * 默认单批行数上限兜底值：5000 行。
         *
         * 锚点（W21）：同包 `CommentDensityState.kt:193`
         * （`DEFAULT_MAX_LINES = 5000`）代码域单批行数同档；本件按行级分组，与注释密度
         * 统计共用同一行数闸口径，避免代码域出现两套批量行数上限。
         */
        const val DEFAULT_MAX_LINES: Int = 5_000

        /**
         * 默认区间条数上限兜底值：512 个区间。
         *
         * 兜底理由（W21）：已 grep `docs/落文-规格切片/` 全部切片与 `docs/落文-设计规格.md`，
         * 关键词「代码折叠 / fold region / 可折叠区间」零命中编辑器条目；512 低于同包
         * `CodeGutterState.kt:32` 标记上限 1024（区间由行组合而成，条数天然不超过标记数），
         * 覆盖单文件常见嵌套块量级，超出视为异常批量输入，走显式拒绝分支。规格后续给出
         * 折叠区间口径时同步本默认值。
         */
        const val DEFAULT_MAX_REGIONS: Int = 512

        /**
         * 默认最小可折叠行数兜底值：2 行。
         *
         * 兜底理由（W21）：规格未登记折叠块最小行数；单行区间折叠后无可隐藏正文，无折叠
         * 意义，故一个区间至少含起始行与一行可折叠正文（跨度 2）；跨度 1 的行组丢弃，不进
         * 区间表。规格后续给出编辑器折叠块口径时同步本默认值。
         */
        const val DEFAULT_MIN_FOLDABLE_LINES: Int = 2

        /** 默认阈值配置：行数 5000、区间数 512、最小可折叠行数 2。 */
        val default: CodeFoldLimits = CodeFoldLimits(
            maxLines = DEFAULT_MAX_LINES,
            maxRegions = DEFAULT_MAX_REGIONS,
            minFoldableLines = DEFAULT_MIN_FOLDABLE_LINES,
        )
    }
}

/**
 * 折叠区间状态机事件：驱动 [CodeFoldMachine] 在 [CodeFoldState] 之间迁移。
 *
 * 为什么用事件 sealed：接线层只发事件、收 sealed 状态，不需要知道行组合并与失效剔除细节；
 * 事件类型穷尽后，机器迁移分支可被编译器检查覆盖。
 */
sealed interface CodeFoldEvent {

    /**
     * 请求计算区间表：携带行集与阈值配置；机器按纯函数口径分组，产出已计算区间表（折叠态
     * 为空集）或拒绝分支。
     *
     * @property lines 待分组行序列（行号可乱序，分组前按行号归一）。
     * @property limits 阈值配置，缺省取 [CodeFoldLimits.default]。
     */
    data class Compute(
        val lines: List<CodeFoldLine>,
        val limits: CodeFoldLimits = CodeFoldLimits.default,
    ) : CodeFoldEvent

    /**
     * 请求恢复折叠态：先用当前行集重算区间表，再把上一轮已折叠区间按键比对，保留仍命中
     * 当前表的区间、剔除行数变化后失效的区间。
     *
     * @property lines 当前行集（编辑后的最新版本）。
     * @property previousFolded 上一轮已折叠区间集合；按键与当前区间表比对。
     * @property limits 阈值配置，缺省取 [CodeFoldLimits.default]。
     */
    data class Restore(
        val lines: List<CodeFoldLine>,
        val previousFolded: Set<CodeFoldRegion>,
        val limits: CodeFoldLimits = CodeFoldLimits.default,
    ) : CodeFoldEvent

    /** 复位：回到已计算空态，清空上一轮区间表与折叠态集合。 */
    object Reset : CodeFoldEvent
}

/**
 * 折叠区间状态机：纯函数迁移，不持有可变平台状态。
 *
 * 为什么存在：接线层（ViewModel / 编辑器壳）只发事件、收 sealed 状态，不需要知道行组合并
 * 与失效剔除细节；迁移规则固定为「复位 → 已计算空态」「计算请求 → [CodeFolder.computeRegions]
 * 结果」「恢复请求 → [CodeFolder.restore] 结果」。
 */
object CodeFoldMachine {

    /** 初始状态：已计算空态，区间表与折叠态集合均为空。 */
    fun initial(): CodeFoldState =
        CodeFoldState.Computed(regions = emptyList(), folded = emptySet(), foldedCount = 0)

    /**
     * 按事件迁移到下一状态；纯函数，不修改入参状态。
     *
     * @param state 当前状态（不被修改）。
     * @param event 触发事件。
     * @return 下一状态；[CodeFoldEvent.Reset] 恒回到已计算空态。
     */
    fun reduce(state: CodeFoldState, event: CodeFoldEvent): CodeFoldState =
        when (event) {
            is CodeFoldEvent.Reset -> initial()
            is CodeFoldEvent.Compute -> CodeFolder.computeRegions(event.lines, event.limits)
            is CodeFoldEvent.Restore -> CodeFolder.restore(
                lines = event.lines,
                previousFolded = event.previousFolded,
                limits = event.limits,
            )
        }
}
