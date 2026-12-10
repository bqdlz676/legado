package io.legado.app.core.host.inkalizarin

import kotlin.math.min

/**
 * 状态机回执：下一态 + 标记 + 可读原因；FAILED 时状态保持上一有效快照。
 *
 * @param state 迁移后的染坊快照
 * @param mark 判定标记；FAILED 时 [reason] 非空
 * @param reason 拦截原因；正常通过为 null
 */
data class AlizarinResult(
    val state: AlizarinState,
    val mark: AlizarinMark,
    val reason: String?,
)

/**
 * 茜素红状态机（纯 JVM，无渲染、无系统时钟、无平台类型）。
 *
 * 迁移口径：
 * - rootStrength 钳到 [0, 1]，alumRatio 钳到 [0, 1]，越界计 clamped；
 * - fastness = min(1, root*0.65 + alum*0.35)，再钳到 [0,1]；
 * - alumRatio > 0.75 判泛紫，计 purpling；同 root+alum 重复提交计 idempotent；
 * - 非有限浮点输入兜底进 Failed；Reset 回到未设茜根初始态，累计统计不清零。
 */
class InkalizarinHost {

    private companion object {
        const val RANGE_MIN = 0f
        const val RANGE_MAX = 1f
        const val PURPLE_THRESHOLD = 0.75f
        /** 牢度茜根权重。 */
        const val ROOT_WEIGHT = 0.65f
        /** 牢度明矾权重。 */
        const val ALUM_WEIGHT = 0.35f
    }

    private var root: Float? = null
    private var alum: Float? = null
    private var everClamped = false
    private var everPurpling = false
    private var failedReason: String? = null
    private val recorder = InkalizarinStatsRecorder()

    /**
     * 投递一个染坊事件，返回迁移回执。
     * 事件收口在 accept，迁移规则不外露，外部只能经事件改快照而不能旁路改内部状态。
     */
    fun accept(event: AlizarinEvent): AlizarinResult {
        recorder.recordEvent()
        return when (event) {
            is AlizarinEvent.SetRoot -> onSetRoot(event.v)
            is AlizarinEvent.SetAlum -> onSetAlum(event.v)
            is AlizarinEvent.Reset -> onReset()
        }
    }

    /** 当前累计统计只读快照；快照对外不可变，防止接线侧旁路改写内部累计。 */
    fun stats(): InkalizarinStats = recorder.snapshot()

    /** 当前染坊只读快照；每次现取不可变对象，避免外部引用随内部迁移漂移。 */
    fun state(): AlizarinState = buildState()

    /** 当前宿主显式状态；四态外露供接线分流，Host 内部不隐式跳态。 */
    fun stage(): AlizarinStage = refreshStage()

    private fun onSetRoot(raw: Float): AlizarinResult {
        if (!raw.isFinite()) {
            return fail("茜根浓度含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(RANGE_MIN, RANGE_MAX)
        val wasClamped = raw < RANGE_MIN || raw > RANGE_MAX
        val repeat = root != null && alum != null && root == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        root = clampedValue
        val purpling = effectiveAlum() > PURPLE_THRESHOLD
        if (purpling) {
            recorder.recordPurpling()
            everPurpling = true
        }
        return publish(mark(repeat, purpling, wasClamped), null)
    }

    private fun onSetAlum(raw: Float): AlizarinResult {
        if (!raw.isFinite()) {
            return fail("明矾比例含非有限浮点值：$raw")
        }
        val clampedValue = raw.coerceIn(RANGE_MIN, RANGE_MAX)
        val wasClamped = raw < RANGE_MIN || raw > RANGE_MAX
        val repeat = alum != null && root != null && alum == clampedValue
        if (wasClamped) {
            recorder.recordClamped()
            everClamped = true
        }
        if (repeat) {
            recorder.recordIdempotent()
        }
        alum = clampedValue
        val purpling = clampedValue > PURPLE_THRESHOLD
        if (purpling) {
            recorder.recordPurpling()
            everPurpling = true
        }
        return publish(mark(repeat, purpling, wasClamped), null)
    }

    private fun onReset(): AlizarinResult {
        root = null
        alum = null
        everClamped = false
        everPurpling = false
        failedReason = null
        return publish(AlizarinMark.OK, null)
    }

    private fun fail(reason: String): AlizarinResult {
        failedReason = reason
        return publish(AlizarinMark.FAILED, reason)
    }

    private fun effectiveAlum(): Float = alum ?: RANGE_MIN

    private fun buildState(): AlizarinState {
        val r = root ?: RANGE_MIN
        val a = effectiveAlum()
        return AlizarinState(AlizarinSpec(r, a), fastness(r, a), a > PURPLE_THRESHOLD)
    }

    private fun fastness(r: Float, a: Float): Float {
        val raw = r * ROOT_WEIGHT + a * ALUM_WEIGHT
        return min(1f, raw).coerceIn(0f, 1f)
    }

    private fun refreshStage(): AlizarinStage = when {
        failedReason != null -> AlizarinStage.Failed
        root == null -> AlizarinStage.Empty
        everClamped || everPurpling -> AlizarinStage.Degraded
        else -> AlizarinStage.Ready
    }

    private fun mark(idempotent: Boolean, purpling: Boolean, clamped: Boolean): AlizarinMark = when {
        idempotent -> AlizarinMark.IDEMPOTENT
        purpling -> AlizarinMark.PURPLING
        clamped -> AlizarinMark.CLAMPED
        else -> AlizarinMark.OK
    }

    private fun publish(mark: AlizarinMark, reason: String?): AlizarinResult =
        AlizarinResult(buildState(), mark, reason)
}
