package io.legado.app.core.text.layout.bookear

import kotlin.math.floor

/**
 * 书耳栏内排字裁决状态。
 */
enum class FitStatus {

    /** 规格几何不可用：不画书耳，不出排字结果。 */
    NONE,

    /** 栏内文字为空：无需排字。 */
    EMPTY,

    /** 原始字号下完整放得下。 */
    FITS,

    /** 原始字号放不下，缩到下限字号后放下。 */
    SHRUNK,

    /** 缩到下限仍放不下：截断并补省略标记，首字必须保留。 */
    TRUNCATED,
}

/**
 * 栏内排字结果。
 *
 * @property output 落栏文字；[FitStatus.NONE] 时为空串。
 * @property status 裁决状态，见 [FitStatus]。
 * @property capacity 最终字号下栏内可容字数。
 * @property charSizePx 最终落版字号（px）。
 * @property keptHead 截断时首字是否保留；非截断态恒 true。
 */
data class FitResult(
    val output: String,
    val status: FitStatus,
    val capacity: Int,
    val charSizePx: Float,
    val keptHead: Boolean,
)

/**
 * 书耳栏内排字器：竖排单列，每字占一个 charSizePx 纵向位；只算放得下几字、
 * 要不要缩、要不要截，不换行、不画字。
 *
 * 〔降级次序〕原字号放得下即 [FitStatus.FITS]；放不下先缩到下限字号重算容量，
 * 仍放不下才截断；截断保首字、尾补省略标记，绝不在窄栏里挤半格。
 */
object Fit {

    /** 截断行尾省略标记。 */
    const val ELLIPSIS = "…"

    /**
     * 裁决一段栏内文字。
     *
     * @param spec 书耳规格；drawNone 时直接返 [FitStatus.NONE]。
     * @param text 篇名 / 卷次 / 叶次串；按 UTF-16 长度计字。
     */
    fun fit(spec: EarSpec, text: String): FitResult {
        if (spec.drawNone) {
            return FitResult("", FitStatus.NONE, 0, 0f, keptHead = false)
        }
        if (text.isEmpty()) {
            return FitResult(
                output = "",
                status = FitStatus.EMPTY,
                capacity = capacityAt(spec, spec.charSizePx),
                charSizePx = spec.charSizePx,
                keptHead = false,
            )
        }

        val baseCapacity = capacityAt(spec, spec.charSizePx)
        if (text.length <= baseCapacity) {
            return FitResult(text, FitStatus.FITS, baseCapacity, spec.charSizePx, keptHead = true)
        }

        val floorCapacity = capacityAt(spec, spec.minCharPx)
        if (text.length <= floorCapacity) {
            return FitResult(text, FitStatus.SHRUNK, floorCapacity, spec.minCharPx, keptHead = true)
        }

        // 截断：下限容量内取头；连一字位都没有时也保住首字，交上层再裁。
        val head = if (floorCapacity >= 1) text.take(floorCapacity) else text.take(1)
        return FitResult(
            output = head + ELLIPSIS,
            status = FitStatus.TRUNCATED,
            capacity = floorCapacity,
            charSizePx = spec.minCharPx,
            keptHead = head.isNotEmpty(),
        )
    }

    /** 竖排单列可容字数 = floor(栏高 / 字号)；字号坏值返 0，不除零。 */
    private fun capacityAt(spec: EarSpec, size: Float): Int =
        if (size <= 0f) 0 else floor(spec.heightPx / size).toInt()
}
