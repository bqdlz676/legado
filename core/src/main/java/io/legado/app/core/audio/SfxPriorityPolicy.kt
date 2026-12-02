package io.legado.app.core.audio

/**
 * 音效优先级与打断裁决内核（纯 JVM，零平台依赖）。
 *
 * 为什么存在：多路音效同刻请求播放时，谁先响、谁打断谁、谁排队、谁丢弃、长音被打断后
 * 要不要续播，是一套不依赖 SoundPool / MediaPlayer / UI 的规则；沉到 core 可被纯 JVM 单测，
 * 接线层只按裁决结论调播放端口。本件只做决策：不发声、不碰 MediaPlayer、不读系统音量、
 * 不读时钟，同输入两次裁决一致（纯度闸 `data_scripts/check-core-purity.py` 机械判红）。
 *
 * 〔口径冻结〕
 * - 类别固定四类，优先级固定：翻页 > 提示 > 气泡 > 长音（背景），名次集中在 [SfxCategory]，
 *   不在比较分支里散落硬编码名次。
 * - 同类同刻请求：新请求丢弃并留痕；高优先级遇低优先级占用：打断低的；低优先级遇高优先级
 *   占用：排队或丢弃由调用方策略位 [LowerPriorityStrategy] 决定，结论显式回传所选策略。
 * - 全局静音：一律「被抑制」；长音被打断后带「需恢复」标记供上层续播。
 * - 边界全部 sealed：未知类别 / 超并发 / 时长非法 / 空闲各有封闭分支，禁 null、禁静默降级、
 *   禁空白态。
 *
 * 〔规格回源〕`docs/落文-规格切片/切片-23-全App音效.md`：规格只列音效表与三态开关，未写
 * 优先级 / 打断 / 排队细则；并发上限 4 取自第 48 行 `SoundPool.Builder().setMaxStreams(4)`，
 * 其余裁决口径按边界自主兜底，待 B 段对齐。
 */
object SfxPriorityPolicy {

    /**
     * 同刻并发路上限（路）；非抢占请求超过此路即整路拒绝。
     *
     * 依据：切片-23 第 48 行 `setMaxStreams(4)`；阈值集中此处定义，不在分支里散落魔法数。
     */
    const val MAX_CONCURRENT: Int = 4

    /**
     * 四类音效；ordinal 越小优先级越高，优先级顺序集中此处定义。
     *
     * 名次：翻页（0）> 提示（1）> 气泡（2）> 长音（3，背景最低）。规格未给类别优先级表，
     * 此名次按交互紧迫度自主兜底，待 B 段对齐。
     */
    enum class SfxCategory(val displayName: String) {
        /** 翻页：最高优先级，可打断其余三类。 */
        PAGE_TURN("翻页"),

        /** 提示：次高优先级，压住气泡与长音。 */
        NOTICE("提示"),

        /** 气泡：次低优先级，只压长音。 */
        BUBBLE("气泡"),

        /** 长音：背景最低优先级；被打断后需上层恢复续播。 */
        AMBIENT("长音");

        companion object {
            /**
             * 按类别显示名反查档位；查不到返回 null，由裁决层判 [SfxVerdict.UnknownCategory]，
             * 不当作最低优先级静默吞掉。
             */
            fun fromName(name: String): SfxCategory? =
                entries.firstOrNull { it.displayName == name }
        }
    }

    /**
     * 低优先级遇高优先级占用时的处置策略位；由调用方显式传入，裁决结论原样回传，
     * 内核不替调用方在排队 / 丢弃之间拍板。
     */
    enum class LowerPriorityStrategy {
        /** 排队：等当前占用结束后再播，不打断既有占用。 */
        QUEUE,

        /** 丢弃：本次请求直接放弃，不排队、不留槽。 */
        DROP,
    }

    /** 待裁决的一路音效请求；[id] 为留痕 / 回源标识，类别以原文名带入以便未知类别留痕。 */
    data class SfxRequest(
        /** 请求唯一标识；留痕时回源用。 */
        val id: String,
        /** 类别原文名；不在四类表内走 [SfxVerdict.UnknownCategory]。 */
        val category: String,
        /** 建议时长（毫秒）；≤0 走 [SfxVerdict.InvalidArgument]。 */
        val durationMs: Long,
    )

    /** 当前占用一路播放槽的既有音效；类别已在播放前校验为合法档位。 */
    data class Occupant(
        /** 既有占用的唯一标识；打断 / 留痕时回源用。 */
        val occupantId: String,
        /** 既有占用类别。 */
        val category: SfxCategory,
        /** 既有占用建议时长（毫秒），仅留痕回源，内核不据此计时。 */
        val durationMs: Long,
    )

    /**
     * 裁决结果封闭族：成功 / 可打断态之外，各边界态各带失败上下文，禁 null 兜底、
     * 禁静默降级、禁空白态。
     */
    sealed interface SfxVerdict {

        /** 空闲可播：当前无占用，新请求正常播放，不报错。 */
        data class Play(val request: SfxRequest) : SfxVerdict

        /** 打断态：新请求优先级更高，打断下列被拒既有占用；[needsResume] 表示其中是否有长音需恢复续播。 */
        data class Interrupt(
            val request: SfxRequest,
            val interrupted: List<Occupant>,
            val needsResume: Boolean,
        ) : SfxVerdict

        /** 同类同刻丢弃态：新请求与既有占用同类，被丢弃并留痕到占用方。 */
        data class DropSameCategory(
            val request: SfxRequest,
            val occupantId: String,
        ) : SfxVerdict

        /** 排队态：新优先级低于既有占用，按策略位排队等待；策略原样回传。 */
        data class Queued(
            val request: SfxRequest,
            val heldBy: List<Occupant>,
            val strategy: LowerPriorityStrategy,
        ) : SfxVerdict

        /** 策略丢弃态：新优先级低于既有占用，按策略位直接丢弃；策略原样回传。 */
        data class DroppedByStrategy(
            val request: SfxRequest,
            val heldBy: List<Occupant>,
            val strategy: LowerPriorityStrategy,
        ) : SfxVerdict

        /** 静音抑制态：全局静音下一律不播，请求与占用均不发声。 */
        data class Suppressed(val request: SfxRequest) : SfxVerdict

        /** 未知类别态：类别名不在四类表内；不兜底成最低优先级。 */
        data class UnknownCategory(
            val request: SfxRequest,
            val rawCategory: String,
        ) : SfxVerdict

        /** 入参非法态：时长 ≤0；理由随状态带出，不静默按零时长播放。 */
        data class InvalidArgument(
            val request: SfxRequest,
            val reason: String,
        ) : SfxVerdict

        /** 超并发态：非抢占请求占用路数已达 [MAX_CONCURRENT]，并列被拒者清单随状态带出。 */
        data class OverConcurrent(
            val request: SfxRequest,
            val occupied: List<Occupant>,
            val limit: Int,
        ) : SfxVerdict
    }

    /**
     * 裁决一路新音效请求。纯函数：同输入两次结果一致；不读系统音量、不读时钟。
     *
     * 校验顺序固定为：静音 → 未知类别 → 时长非法 → 空闲 → 同类丢弃 → 高打断低 →
     * 低优先级按策略（满并发先超并发）。顺序写死是为了同输入两次裁决走同一分支，保证确定性。
     *
     * @param request 待裁决请求
     * @param occupants 当前占用播放槽的既有音效，按调用方给定顺序传入，内核不重排
     * @param muted 全局静音位；为 true 时一律抑制，不再看类别 / 时长 / 占用
     * @param lowerStrategy 低优先级遇高占用时的处置策略位
     */
    fun decide(
        request: SfxRequest,
        occupants: List<Occupant>,
        muted: Boolean,
        lowerStrategy: LowerPriorityStrategy,
    ): SfxVerdict {
        if (muted) return SfxVerdict.Suppressed(request)

        val category = SfxCategory.fromName(request.category)
            ?: return SfxVerdict.UnknownCategory(request, request.category)

        if (request.durationMs <= 0) {
            return SfxVerdict.InvalidArgument(
                request = request,
                reason = "时长 ≤ 0：${request.durationMs}ms",
            )
        }

        if (occupants.isEmpty()) return SfxVerdict.Play(request)

        val strongest = occupants.minBy { it.category.ordinal }

        return when {
            // 新请求压过当前最高优先级占用：打断所有比它弱的既有占用。
            category.ordinal < strongest.category.ordinal -> {
                val interrupted = occupants.filter { it.category.ordinal > category.ordinal }
                val needsResume = interrupted.any { it.category == SfxCategory.AMBIENT }
                SfxVerdict.Interrupt(
                    request = request,
                    interrupted = interrupted,
                    needsResume = needsResume,
                )
            }

            // 名次相同即同类（四类名次各唯一）：新请求丢弃，留痕到同类占用方。
            category.ordinal == strongest.category.ordinal ->
                SfxVerdict.DropSameCategory(
                    request = request,
                    occupantId = strongest.occupantId,
                )

            // 新请求弱于最高占用：先看并发是否已满，未满再按策略排队 / 丢弃。
            occupants.size >= MAX_CONCURRENT ->
                SfxVerdict.OverConcurrent(
                    request = request,
                    occupied = occupants,
                    limit = MAX_CONCURRENT,
                )

            lowerStrategy == LowerPriorityStrategy.QUEUE ->
                SfxVerdict.Queued(
                    request = request,
                    heldBy = occupants,
                    strategy = lowerStrategy,
                )

            else ->
                SfxVerdict.DroppedByStrategy(
                    request = request,
                    heldBy = occupants,
                    strategy = lowerStrategy,
                )
        }
    }
}
