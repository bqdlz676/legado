package io.legado.app.ui.font

/**
 * 字体回退链解析状态机 · 模型 / 状态 / 事件 / 阈值契约（纯 Kotlin，平台无关，普通 JVM 单测可直接驱动）。
 *
 * 职责边界：本文件只声明候选字体模型、sealed 状态、事件与集中阈值；
 * 逐级试配、区间归一求交与命中率计算收口在 [FontFallbackMachine] 的纯函数内，
 * 本层不持有可变状态、不接平台类型。
 *
 * 〔本单边界〕按文本字符集需求在字体候选链上逐级回退、逐级回报命中率；
 * 全链未命中降级系统默认；输入非法（空链 / 候选重复 / 区间非法）落 [FontFallbackState.Rejected]
 * 显式分支，禁止 `null` 兜底、禁止静默降级、禁止把部分覆盖当全命中。
 *
 * 〔规格锚点〕unicode-range 分片、正文常用 2500 字首屏子集 ≤200KB：
 * `docs/落文-规格切片/切片-14-字体系统.md:7`；最低字形覆盖率 0.995：
 * `app/src/main/java/io/legado/app/ui/font/contract/FontFallbackParams.kt:29`；
 * 系统兜底标识 `system-serif`：`core/src/main/java/io/legado/app/core/font/FontFallbackResolver.kt:36`。
 */

/** 阈值集中区：改口径只改这里，禁在状态机分支里散落魔法数。 */
object FontFallbackThresholds {

    /** Unicode 合法码位下界（含本值）；兜底取值，口径对齐 Unicode 标准区间 0..0x10FFFF。 */
    const val MIN_CODEPOINT: Int = 0

    /** Unicode 合法码位上界（含本值，U+10FFFF）；越界区间判非法；兜底取值同上。 */
    const val MAX_CODEPOINT: Int = 0x10FFFF

    /** 系统兜底字体名：对齐 `core/font/FontFallbackResolver.kt:36` 的 `SYSTEM_FALLBACK_ID`。 */
    const val SYSTEM_FALLBACK_NAME: String = "system-serif"
}

/**
 * 覆盖码位闭区间（含两端点）；`start > end` 为倒置，端点越界为非法，入口校验拦截，不参与覆盖判定。
 *
 * @param start 区间起始码位（含本值）。
 * @param end 区间结束码位（含本值）。
 */
data class CodeRange(val start: Int, val end: Int)

/**
 * 链上一个候选字体（不可变纯数据）。
 *
 * @param name 字体名义键；同键重复由状态机按名义键判重，trim 后空白亦视为键字段缺失口径。
 * @param intervals 覆盖码位闭区间表；空表视同该候选无任何覆盖。
 * @param priority 优先级数值：越小越先试配；同优先级按名义键字典序兜底，保证结果确定序（不依赖 hash 序）。
 */
data class FontFallbackCandidate(
    val name: String,
    val intervals: List<CodeRange>,
    val priority: Int,
)

/**
 * 某一级（链上一个候选）的命中回报。
 *
 * @param level 链上名次（0 为首选，其后依次为回退 1、回退 2……）。
 * @param candidateName 该级候选字体名义键。
 * @param hitCount 首次由本级承接的字符个数（按出现次数计，含重复出现）。
 * @param hitRate 本级命中率 = hitCount / 所需字符总数；总数为 0 时记 0。
 */
data class LevelHit(
    val level: Int,
    val candidateName: String,
    val hitCount: Int,
    val hitRate: Float,
)

/**
 * 解析结果封闭状态（sealed 四态互斥，拒绝另立 sealed 子层），不返回 `null`、不抛异常。
 *
 * 真实字体加载、覆盖表采集、字形度量与排版不在本件，归装配层与度量件。
 */
sealed interface FontFallbackState {

    /**
     * 已解析：所需字符全部被链承接。
     *
     * @param selected 最高优先级的首个有命中候选；链序内作为呈现主字体。
     * @param levelHits 逐级命中回报，次序与试配链序一致。
     * @param totalChars 所需字符总数（按出现次数计）。
     * @param coverage 总覆盖率；全命中恒为 1f。
     */
    data class Resolved(
        val selected: FontFallbackCandidate,
        val levelHits: List<LevelHit>,
        val totalChars: Int,
        val coverage: Float,
    ) : FontFallbackState

    /**
     * 部分覆盖：链上承接一部分，仍有缺失；缺失字符数与首个缺失码点显式回传，
     * 禁止静默记成全命中。
     *
     * @param levelHits 逐级命中回报，次序与试配链序一致。
     * @param totalChars 所需字符总数（按出现次数计）。
     * @param coveredChars 已被链承接的字符个数。
     * @param missingChars 仍缺失的字符个数；恒等于 totalChars - coveredChars。
     * @param firstMissingCodepoint 序列中首个缺失码点；无缺失时为 `null`。
     */
    data class PartialCoverage(
        val levelHits: List<LevelHit>,
        val totalChars: Int,
        val coveredChars: Int,
        val missingChars: Int,
        val firstMissingCodepoint: Int?,
    ) : FontFallbackState

    /**
     * 全链未命中：链上无人覆盖；按开关降级到系统默认字体。
     *
     * @param degradedToSystemDefault 是否实际降级系统默认；关闭降级开关时为 `false`，
     * 上层须按缺字显式处置，不得猜默认字体兜底。
     * @param systemFontName 降级目标系统字体名；未降级时回传兜底标识供诊断。
     * @param totalChars 所需字符总数（按出现次数计）。
     */
    data class ChainMiss(
        val degradedToSystemDefault: Boolean,
        val systemFontName: String,
        val totalChars: Int,
    ) : FontFallbackState

    /**
     * 拒绝：输入非法，不做覆盖判定、不降级；原因结构化，上层须先补数据再解析。
     */
    sealed interface Rejected : FontFallbackState {

        /** 拒绝原因（可定位的结构化说明），禁止裸 `null` 兜底。 */
        val reason: String

        /** 候选链为空：无可承接字体；须上层先经装配层装入非空链。 */
        data class EmptyChain(override val reason: String) : Rejected

        /** 候选重复：同一名义键出现多次；按名义键（非对象身份）判重。 */
        data class DuplicateCandidate(val key: String, override val reason: String) : Rejected

        /** 区间非法：倒置（start > end）或越界（< MIN_CODEPOINT / > MAX_CODEPOINT）。 */
        data class IllegalInterval(
            val candidateName: String,
            val range: CodeRange,
            override val reason: String,
        ) : Rejected

        /** 输入文本为空：无码位可判定；须上层回传有效文本。 */
        data class EmptyInput(override val reason: String) : Rejected
    }
}

/**
 * 状态机事件。解析请求、逐级试配结果、降级与拒绝由上层翻译为本层事件后喂给
 * [FontFallbackMachine]；本层不直接调注册表 / 加载器，保持纯函数可测。
 */
sealed interface FontFallbackEvent {

    /** 发起一次回退链解析请求。 */
    data class ResolveRequested(val text: String, val chain: List<FontFallbackCandidate>) : FontFallbackEvent

    /** 某一级试配完成：回报本级命中数与命中率。 */
    data class LevelTried(
        val level: Int,
        val candidateName: String,
        val hitCount: Int,
        val hitRate: Float,
    ) : FontFallbackEvent

    /** 全链未命中，已降级系统默认。 */
    data class SystemFallbackApplied(val systemFontName: String) : FontFallbackEvent

    /** 输入被拒绝，携带结构化拒绝原因。 */
    data class RequestRejected(val rejection: FontFallbackState.Rejected) : FontFallbackEvent
}
