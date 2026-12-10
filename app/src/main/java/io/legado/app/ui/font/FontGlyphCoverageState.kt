package io.legado.app.ui.font

/**
 * 字体字形覆盖缺失率与回退候选择优状态机 · 模型 / 状态 / 事件 / 阈值契约（纯 Kotlin，
 * 平台无关，普通 JVM 单测可直接驱动）。
 *
 * 职责边界：本文件只声明字符集口径、候选覆盖集模型、sealed 状态、事件与集中阈值；
 * 字符集去重、缺失率计算、阈值判定与候选择优收口在 [FontGlyphCoverageJudger] 的纯函数内，
 * 本层不持有可变状态、不接平台类型、不读字体文件。
 *
 * 〔本单边界〕本件只算「所需字符集在候选覆盖集上的覆盖 / 缺失率」并按门槛判定是否需要回退、
 * 在候选间择优选出覆盖最优者；不做回退链指针图（归 [FallbackChainResolver]）、不做逐级
 * 区间试配命中率（归 [FontFallbackMachine]）、不做子集体积预算（归 [FontSubsetBudgeter]）、
 * 不加载字体文件、不查注册表缓存。
 *
 * 〔六类边界，全部落 sealed 分支或确定序，禁 `null` / 默认值兜底 / 静默降级〕
 * 1. 空字符串 → [FontGlyphCoverageState.Rejected.EmptyText]；
 * 2. 代理对：合法高 + 低代理合成一个完整码位（emoji 占两个 Char 单元但只计一个码位）；
 *    孤立半符（高代理无低代理相配，或低代理开头）→ [FontGlyphCoverageState.Rejected.OrphanSurrogate]；
 * 3. 空白字符不计入：`Character.isWhitespace` 为真的码位既不进字符集也不进分母；
 * 4. 覆盖率分母为零：排除空白后字符集为空 → [FontGlyphCoverageState.Rejected.EmptyCharset]；
 * 5. 候选字体列表为空 → [FontGlyphCoverageState.Rejected.EmptyCandidates]；
 * 6. 缺失率恰好等于阈值：达标口径为「覆盖率 ≥ 门槛」，覆盖率恰等于门槛（缺失率恰等于
 *    1 − 门槛）落 [Satisfied] 达标，不落回退；该确定序写死在判比较里，不依赖浮点舍入情绪。
 *
 * 〔规格锚点〕最低字形覆盖率门槛 0.995：`app/src/main/java/io/legado/app/ui/font/contract/FontFallbackParams.kt:29`
 * （`MIN_GLYPH_COVERAGE`）；本件阈值常量与该锚点同值，不另立口径。
 */

/** 阈值集中区：改口径只改这里，禁在状态机分支里散落魔法数。 */
object FontGlyphCoverageLimits {

    /**
     * 最低字形覆盖率门槛：候选对所需字符集的覆盖率 ≥ 本值即达标；低于本值判定缺字超标、
     * 需要沿回退链继续下探。锚 `contract/FontFallbackParams.kt:29` 的 `MIN_GLYPH_COVERAGE`，
     * 同值复用，不在本件上调高或调低。
     */
    const val MIN_GLYPH_COVERAGE: Float = 0.995f

    /** 合法覆盖率门槛下界（含本值）：门槛必须为正数，0 等于「全缺也达标」，口径非法。 */
    const val MIN_THRESHOLD: Float = 0f

    /** 合法覆盖率门槛上界（含本值）：门槛为 1 表示必须全命中；> 1 无定义。 */
    const val MAX_THRESHOLD: Float = 1f
}

/**
 * 链上一个候选字体（不可变纯数据）。
 *
 * @property name 字体名义键；空白键属字段缺失，入口校验拦截，不按对象身份判重。
 * @property coveredCodepoints 该候选已覆盖的码位闭集；由上层按字体实测覆盖表注入，
 *   本件不读字体文件、不反推覆盖集；空集视同该候选无任何覆盖。
 */
data class FontGlyphCoverageCandidate(
    val name: String,
    val coveredCodepoints: Set<Int>,
)

/**
 * 单个候选对所需字符集的覆盖回报（输入次序排列，供诊断与择优审计）。
 *
 * @property candidateName 候选名义键。
 * @property coveredCount 覆盖到的所需码位个数（按去重字符集计，不含重复出现次数）。
 * @property missingCount 未覆盖的所需码位个数；恒等于 charsetSize − coveredCount。
 * @property coverageRate 覆盖率 = coveredCount / 字符集大小；分母非零（入口已拦分母零）。
 * @property missingRate 缺失率 = missingCount / 字符集大小；恒等于 1 − coverageRate。
 */
data class FontGlyphCoverageReport(
    val candidateName: String,
    val coveredCount: Int,
    val missingCount: Int,
    val coverageRate: Float,
    val missingRate: Float,
)

/**
 * 裁决结果封闭状态（sealed 互斥，拒绝另立 sealed 子层），不返回 `null`、不抛业务异常。
 *
 * 真实字体加载、覆盖表采集、字形度量、回退链装配不在本件，归装配层与对应域件。
 */
sealed interface FontGlyphCoverageState {

    /**
     * 达标：择优候选的覆盖率 ≥ 门槛；回传入选候选、覆盖率 / 缺失率、缺失码位清单与逐级回报。
     *
     * @property selected 覆盖最优的候选；并列时按名义键字典序兜底，结果确定序，不依赖 hash 序。
     * @property charsetSize 去重并排除空白后的所需码位个数（分母）。
     * @property coveredCount 入选候选覆盖到的所需码位个数。
     * @property coverageRate 入选候选覆盖率。
     * @property missingRate 入选候选缺失率。
     * @property missingCodepoints 入选候选未覆盖码位清单，按文本扫描序排列；达标时亦可能非空
     *  （缺字占比在门槛以内），不静默记成全命中。
     * @property reports 全部候选的覆盖回报，次序与输入候选表一致。
     * @property threshold 本次判定实际使用的覆盖率门槛。
     */
    data class Satisfied(
        val selected: FontGlyphCoverageCandidate,
        val charsetSize: Int,
        val coveredCount: Int,
        val coverageRate: Float,
        val missingRate: Float,
        val missingCodepoints: List<Int>,
        val reports: List<FontGlyphCoverageReport>,
        val threshold: Float,
    ) : FontGlyphCoverageState

    /**
     * 需回退：最优候选覆盖率仍低于门槛；回传最近邻候选与缺失清单，由上层沿回退链继续下探。
     * 本件不替上层选定兜底字体、不静默降级系统默认。
     *
     * @property nearest 覆盖最优（仍未达标）的候选；并列时按名义键字典序兜底。
     * @property charsetSize 去重并排除空白后的所需码位个数（分母）。
     * @property coveredCount 最近邻候选覆盖到的所需码位个数。
     * @property coverageRate 最近邻候选覆盖率。
     * @property missingRate 最近邻候选缺失率。
     * @property missingCodepoints 最近邻候选未覆盖码位清单，按文本扫描序排列。
     * @property reports 全部候选的覆盖回报，次序与输入候选表一致。
     * @property threshold 本次判定实际使用的覆盖率门槛。
     */
    data class NeedsFallback(
        val nearest: FontGlyphCoverageCandidate,
        val charsetSize: Int,
        val coveredCount: Int,
        val coverageRate: Float,
        val missingRate: Float,
        val missingCodepoints: List<Int>,
        val reports: List<FontGlyphCoverageReport>,
        val threshold: Float,
    ) : FontGlyphCoverageState

    /**
     * 拒绝：输入非法，不做覆盖判定、不降级；原因结构化，上层须先补数据再裁决。
     */
    sealed interface Rejected : FontGlyphCoverageState {

        /** 拒绝原因（可定位的结构化说明），禁止裸 `null` 兜底。 */
        val reason: String

        /** 输入文本为空：无码位可判定；须上层回传有效文本。 */
        data class EmptyText(override val reason: String) : Rejected

        /**
         * 孤立半代理：高代理无相配低代理，或低代理出现在序列开头；不把半个代理冒充完整码位。
         *
         * @property strayUnit 出问题的 Char 单元编码值（UTF-16 code unit）。
         */
        data class OrphanSurrogate(val strayUnit: Int, override val reason: String) : Rejected

        /** 分母为零：排除空白后字符集为空；无可算覆盖率，须上层回传含可见字符的文本。 */
        data class EmptyCharset(override val reason: String) : Rejected

        /** 候选字体列表为空：无可承接候选；须上层先装配非空候选表。 */
        data class EmptyCandidates(override val reason: String) : Rejected

        /**
         * 候选名义键空白：键字段缺失，无法标识缓存与诊断归属；按下标定位，须上层补有效键。
         *
         * @property index 空白键在候选表中的下标（0 起）。
         */
        data class BlankCandidateName(val index: Int, override val reason: String) : Rejected

        /** 覆盖率门槛非法：非有限数、≤ 0 或 > 1；须上层回传 (0, 1] 内门槛。 */
        data class InvalidThreshold(override val reason: String) : Rejected
    }
}

/**
 * 状态机事件。裁决请求、达标 / 需回退与拒绝由上层翻译为本层事件后喂给
 * [FontGlyphCoverageJudger]；本层不直接调注册表 / 加载器，保持纯函数可测。
 */
sealed interface FontGlyphCoverageEvent {

    /** 发起一次覆盖裁决请求；门槛取 [FontGlyphCoverageLimits.MIN_GLYPH_COVERAGE] 默认口径。 */
    data class JudgeRequested(
        val text: String,
        val candidates: List<FontGlyphCoverageCandidate>,
    ) : FontGlyphCoverageEvent

    /** 最优候选达标，裁决收束。 */
    data class CoverageSatisfied(val state: FontGlyphCoverageState.Satisfied) : FontGlyphCoverageEvent

    /** 最优候选仍低于门槛，需上层沿回退链继续下探。 */
    data class FallbackRequired(val state: FontGlyphCoverageState.NeedsFallback) : FontGlyphCoverageEvent

    /** 输入被拒绝，携带结构化拒绝原因。 */
    data class RequestRejected(val rejection: FontGlyphCoverageState.Rejected) : FontGlyphCoverageEvent
}
