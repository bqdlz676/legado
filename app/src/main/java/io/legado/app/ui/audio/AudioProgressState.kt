package io.legado.app.ui.audio

/**
 * 听书断点续播位置恢复判定 · 状态机与结论封闭族（纯 JVM，零平台依赖）。
 *
 * 为什么存在：既有播放链路（`app/src/main/java/io/legado/app/model/AudioPlay.kt`、
 * `app/src/main/java/io/legado/app/service/AudioPlayService.kt`）把断点记成可变的
 * `durChapterIndex + durChapterPos`，续播位置直接喂给播放器，缺一层「先判定数值是否
 * 可受理、再决定续播点」的纯计算内核。本件把断点快照、边界拒绝码、受理 / 夹取 / 拒绝结论
 * 与章节切换确定序收成封闭类型，供 ui/audio 侧接线层调用。
 *
 * 〔分工划界〕本件只管断点数值判定：不发声、不接播放器实现、不读系统时钟（时基全由入参
 * 传入）、不读数据库 / 网络、不引 `android.*` / `androidx.*`；同输入两次结果逐字段一致。
 * TTS 朗读控制、阅读页翻页进度、播放服务生命周期归各自既有域，分域口径见交付报告冲突矩阵。
 *
 * 〔边界口径〕六类边界各走封闭分支，禁 null、禁默认值兜底、禁静默降级：
 *  1. 总时长为零或负 → [AudioProgressBoundary.TOTAL_DURATION_INVALID]；
 *  2. 偏移为负 → [AudioProgressBoundary.OFFSET_NEGATIVE]；
 *  3. 偏移超章节长 → [AudioProgressBoundary.OFFSET_OVER_CHAPTER]；
 *  4. 章节序号越界 → [AudioProgressBoundary.CHAPTER_INDEX_OUT_OF_RANGE]；
 *  5. 倍速为 0、为负或非有限值 → [AudioProgressBoundary.SPEED_INVALID]；
 *  6. 跨章回跳 → [AudioProgressBoundary.CROSS_CHAPTER_BACK]。
 */

/**
 * 边界拒绝码；与六类边界一一对应。新增边界必须先扩码，再在解析器落对应分支。
 */
enum class AudioProgressBoundary {
    /** 总时长为零或负（含所属章节时长非法）。 */
    TOTAL_DURATION_INVALID,

    /** 章节内偏移为负。 */
    OFFSET_NEGATIVE,

    /** 章节内偏移超过所属章节时长。 */
    OFFSET_OVER_CHAPTER,

    /** 章节序号不在 `[0, 章节数)` 区间。 */
    CHAPTER_INDEX_OUT_OF_RANGE,

    /** 倍速为 0、为负或非有限值（NaN / 无穷）。 */
    SPEED_INVALID,

    /** 目标章节序号小于当前章节序号（跨章回跳）；需调用方显式确认，内核不静默执行。 */
    CROSS_CHAPTER_BACK,
}

/**
 * 一个章节内断点快照。
 *
 * @property chapterIndex 章节序号，合法性由判定内核校验。
 * @property chapterOffsetMs 章节内偏移（媒体毫秒）。
 * @property speed 断点记录时的播放倍速；基准档为 1f。
 */
data class AudioProgressPoint(
    val chapterIndex: Int,
    val chapterOffsetMs: Long,
    val speed: Float,
)

/**
 * 判定结论封闭族。受理 / 夹取 / 拒绝三态互斥；拒绝态带机判码与人读原因，不回传 null。
 */
sealed interface AudioProgressVerdict {

    /**
     * 受理：断点可用于续播。
     *
     * @property point 受理后的章节内断点。
     * @property globalMs 全局时间轴位置（此前章节时长累计 + 章节内偏移，ms）。
     * @property notes 判定留痕（如倍速口径说明）；可为空列表，但不为 null。
     */
    data class Accepted(
        val point: AudioProgressPoint,
        val globalMs: Long,
        val notes: List<String>,
    ) : AudioProgressVerdict

    /**
     * 夹取受理：偏移被确定性夹到 `[0, 章节长]`，原始值与夹取值同时留痕。
     *
     * @property originalOffsetMs 调用方传入的原始偏移。
     * @property chapterLengthMs 所属章节时长（ms）。
     * @property clampedOffsetMs 夹取后的偏移（ms）。
     * @property notes 夹取方向与原因留痕。
     */
    data class Clamped(
        val originalOffsetMs: Long,
        val chapterLengthMs: Long,
        val clampedOffsetMs: Long,
        val notes: List<String>,
    ) : AudioProgressVerdict

    /**
     * 倍速变更后的位置重算结论：输入断点按「播放流逝时长」口径记账。
     *
     * @property savedElapsedMs 变更前记录的流逝时长（ms）。
     * @property mediaOffsetMs 折算出的媒体位置（ms）：流逝时长 / 原速。
     * @property newElapsedMs 按新速回算的流逝时长（ms）：媒体位置 × 新速。
     * @property oldSpeed 变更前倍速。
     * @property newSpeed 变更后倍速。
     * @property notes 口径留痕。
     */
    data class SpeedAdjusted(
        val savedElapsedMs: Long,
        val mediaOffsetMs: Long,
        val newElapsedMs: Long,
        val oldSpeed: Float,
        val newSpeed: Float,
        val notes: List<String>,
    ) : AudioProgressVerdict

    /**
     * 拒绝：六类边界之一；原样回传，不兜底、不截断、不替调用方选档。
     *
     * @property code 机判边界码。
     * @property reason 人读原因，带实际入参数值。
     */
    data class Rejected(
        val code: AudioProgressBoundary,
        val reason: String,
    ) : AudioProgressVerdict
}

/**
 * 章节切换动作确定序：同章保留偏移 / 前进章偏移归零 / 回跳拒绝。
 * 本族只描述「切章后断点该落在哪」，不触发播放器操作。
 */
sealed interface ChapterSwitchDecision {

    /** 目标章节即当前章节：偏移原样保留。 */
    data class SameChapter(val keepOffsetMs: Long) : ChapterSwitchDecision

    /** 前进到后续章节：章节偏移确定性归零。 */
    data class ForwardChapter(
        val targetIndex: Int,
        val resetOffsetMs: Long,
    ) : ChapterSwitchDecision

    /** 不可受理：序号越界或跨章回跳；带边界码与原因。 */
    data class Rejected(
        val code: AudioProgressBoundary,
        val reason: String,
    ) : ChapterSwitchDecision
}
