package io.legado.app.ui.reader

/**
 * WB313 · 阅读进度恢复夹取与越界回退判定 · 状态定义与结论封闭族（纯 JVM，零平台依赖）。
 *
 * 为什么存在：既有阅读链路（`app/src/main/java/io/legado/app/model/ReadBook.kt`、
 * `app/src/main/java/io/legado/app/help/book/BookHelp.kt`）把续读位置记成可变的
 * `durChapterIndex + durChapterPos`，续读时直接喂给阅读页；缺一层「先判定已存进度
 * 数值是否可受理、越界怎么夹、结构失效要不要丢」的纯计算内核。本件把已存进度快照、
 * 边界丢弃码、夹取方向与恢复裁决结论收成封闭类型，供 ui/reader 侧接线层调用。
 *
 * 〔分工划界〕本件只管进度数值判定：不翻页、不接阅读页宿主、不读系统时钟、不读数据库
 * / 网络、不引 `android.*` / `androidx.*`；同输入两次裁决逐字段一致。目录匹配、
 * 跨版本锚对齐、多端进度冲突仲裁归各自既有域，分域口径见交付报告冲突矩阵。
 *
 * 〔边界口径〕六类边界各走封闭分支，禁 `null`、禁默认值兜底、禁静默降级：
 *  1. 章节总数为 0 → [RestoreBoundary.CHAPTER_COUNT_ZERO]；
 *  2. 章节索引为负 → 确定序夹到首章（[RestoreClampReason.CHAPTER_BELOW]）；
 *  3. 章节内进度为非数（NaN / ±Inf）→ [RestoreBoundary.PROGRESS_NOT_FINITE]；
 *  4. 章节内进度越出 [0f, 1f] → 确定序夹到 0f / 1f（[RestoreClampReason.PROGRESS_BELOW] /
 *     [RestoreClampReason.PROGRESS_ABOVE]）；
 *  5. 记录为空 → 缺省恢复首章首字（[ReaderRestoreVerdict.OpenedFresh]）；
 *  6. 章节数变小致旧索引失效 → [RestoreBoundary.STRUCTURE_SHRUNK]，旧进度整体丢弃。
 */

/**
 * 边界丢弃 / 拒绝码；六类边界中走 sealed 拒绝的三条各占一码。新增边界必须先扩码，
 * 再在规划器落对应分支。
 */
enum class RestoreBoundary {

    /** 章节总数为 0：当前拓扑无章可落，不开篇、不猜落点。 */
    CHAPTER_COUNT_ZERO,

    /** 章节内进度为非有限值（NaN / ±Inf）：无可夹取方向，不把非数当 0 入账。 */
    PROGRESS_NOT_FINITE,

    /** 书结构变小致旧章节索引失效：旧章与章内进度整体丢弃，待用户重选落点。 */
    STRUCTURE_SHRUNK,
}

/**
 * 夹取方向码；未发生夹取为 [NONE]。章节轴与进度轴共用本枚举，具体轴别由
 * [RestoreClampReport] 子类区分。
 */
enum class RestoreClampReason {

    /** 未越界：原值落在合法区间内。 */
    NONE,

    /** 章节索引低于下界 0：夹到首章。 */
    CHAPTER_BELOW,

    /** 章节索引高于上界：夹到末章。 */
    CHAPTER_ABOVE,

    /** 章内进度低于下界 0f：夹到 0f。 */
    PROGRESS_BELOW,

    /** 章内进度高于上界 1f：夹到 1f。 */
    PROGRESS_ABOVE,
}

/**
 * 夹取留痕封闭族：章节轴为 Int、进度轴为 Float，分族承载，不做 Int / Float 混算。
 * 每条收敛分支都落到本族一个取值，原始值与夹后值同时回传，禁静默夹取。
 */
sealed interface RestoreClampReport {

    /**
     * 章节轴夹取留痕。
     *
     * @property rawIndex 夹取前的原始章节索引
     * @property clampedIndex 夹取后的章节索引，落在 `[0, 章节数)` 内
     * @property reason 夹取方向码
     * @property note 夹取原因（中文短句，含原值与边界依据）
     */
    data class Chapter(
        val rawIndex: Int,
        val clampedIndex: Int,
        val reason: RestoreClampReason,
        val note: String,
    ) : RestoreClampReport

    /**
     * 进度轴夹取留痕。
     *
     * @property rawProgress 夹取前的原始章内进度
     * @property clampedProgress 夹取后的章内进度，落在 [0f, 1f] 内
     * @property reason 夹取方向码
     * @property note 夹取原因（中文短句，含原值与边界依据）
     */
    data class Progress(
        val rawProgress: Float,
        val clampedProgress: Float,
        val reason: RestoreClampReason,
        val note: String,
    ) : RestoreClampReport
}

/**
 * 已存阅读进度快照（不可变纯数据；判定函数只读它，不就地改字段）。
 *
 * @property chapterIndex 已存章节索引（0 起始）；合法性由规划器校验。
 * @property chapterProgress 已存章内进度（闭区间 [0f, 1f] 口径）；非有限值由规划器拒绝。
 */
data class ReaderRestoreRecord(
    val chapterIndex: Int,
    val chapterProgress: Float,
)

/**
 * 恢复裁决结论封闭族：恢复落点 / 缺省开篇 / 旧进度丢弃 三态互斥；丢弃态带机判码与人读
 * 原因，不回传 `null`。
 */
sealed interface ReaderRestoreVerdict {

    /**
     * 恢复落点：已存进度可用于续读；可能经过一轴或两轴夹取，夹取明细随 [clamps] 留痕。
     *
     * @property chapterIndex 裁决后的章节索引
     * @property chapterProgress 裁决后的章内进度，落在 [0f, 1f] 内
     * @property clamps 夹取留痕列表；未发生夹取时为空列表，不为 `null`
     * @property note 落点口径说明（中文短句）
     */
    data class Restored(
        val chapterIndex: Int,
        val chapterProgress: Float,
        val clamps: List<RestoreClampReport>,
        val note: String,
    ) : ReaderRestoreVerdict

    /**
     * 缺省开篇：无已存记录，恢复到首章首字；仅在章节总数 > 0 时可达。
     *
     * @property chapterIndex 固定为首章索引 0
     * @property chapterProgress 固定为首字进度 0f
     * @property note 口径说明
     */
    data class OpenedFresh(
        val chapterIndex: Int,
        val chapterProgress: Float,
        val note: String,
    ) : ReaderRestoreVerdict

    /**
     * 旧进度丢弃：六类边界中走拒绝序的三条之一；原始入参原样回传留痕，不兜底、不截断、
     * 不替调用方猜落点。
     *
     * @property boundary 机判边界码
     * @property rawChapterIndex 丢弃前的原始章节索引；无记录场景取哨兵 -1
     * @property rawProgress 丢弃前的原始章内进度；无记录场景取 0f
     * @property reason 人读原因，带实际入参数值
     */
    data class Discarded(
        val boundary: RestoreBoundary,
        val rawChapterIndex: Int,
        val rawProgress: Float,
        val reason: String,
    ) : ReaderRestoreVerdict
}
