package io.legado.app.core.a2.binding2

/**
 * 针脚结果快照。
 *
 * @param pitch 实际针距（mm）；针距 ≤0 判 invalid 取默认 6mm
 * @param thickness 册厚（mm），用于折算穿线余量
 * @param spineLength 书脊长度（mm）
 * @param positions 落针位置，超出书脊长度的部分截断
 * @param threadLength 穿线总长（mm），按针数与册厚余量折算
 * @param overflow 存在针位越过书脊长度，已截断
 * @param invalid 针距非正，输入不可用
 */
data class StitchResult(
    val pitch: Double,
    val thickness: Double,
    val spineLength: Double,
    val positions: List<Double>,
    val threadLength: Double,
    val overflow: Boolean,
    val invalid: Boolean,
)

/** 线装针脚生成器：沿书脊按针距落针，越界针位截断。 */
object Thread {

    /** 针距非法时的默认针距（mm）：六眼装订的常用间距，回退它保证仍可成线。 */
    const val DEFAULT_PITCH: Double = 6.0

    /** 每针穿线在册厚之外预留的余量（mm），供打结与来回穿绕。 */
    private const val SLACK: Double = 2.0

    /**
     * 生成一册的针位。
     *
     * 针距 ≤0 判 invalid，回退默认针距；册厚不改变沿脊落针的间距，只进穿线总长口径；
     * 末针落不到脊口尽头、下一针必越脊时标 overflow，越界针位截断，避免针脚扎出脊口。
     */
    fun stitch(pitchMm: Double, thicknessMm: Double, spineLengthMm: Double): StitchResult {
        val invalid = pitchMm <= 0.0
        val safePitch = if (invalid) DEFAULT_PITCH else pitchMm
        val spine = spineLengthMm.coerceAtLeast(0.0)
        val thickness = thicknessMm.coerceAtLeast(0.0)
        val positions = mutableListOf<Double>()
        var pos = 0.0
        while (pos <= spine) {
            positions += pos
            pos += safePitch
        }
        val last = positions.lastOrNull() ?: 0.0
        val overflow = spine > 0.0 && last < spine && last + safePitch > spine
        val threadLength = positions.size * (thickness + SLACK)
        return StitchResult(
            pitch = safePitch,
            thickness = thickness,
            spineLength = spine,
            positions = positions,
            threadLength = threadLength,
            overflow = overflow,
            invalid = invalid,
        )
    }
}
