package io.legado.app.core.text.layout.atlaspack

/**
 * 字形盒（不可变纯数据）：一张待入图集的字形及其光栅占位度量。本件只存尺寸与
 * 标志，不做装箱、不读字体资产。
 *
 * 〔invalid 口径〕w 或 h ≤0 判 [invalid]：零 / 负尺寸光栅在图集里无处落位，
 * 装箱侧整体跳过，不许塞 0 尺寸占位；原始数值仍保留在对象里供统计对账。
 *
 * 〔pad 口径〕四周留边 pad <0 钳到 0 并标 [clamped]：负留边会让字形互相咬进
 * 纹理，钳后值不回写调用方偏好。
 *
 * 〔oversize 口径〕含留边宽或高超页尺寸判 [oversize]：这类字形走图集外单独
 * 大图策略，不进图集；判定依赖页尺寸，由 [oversize] 按页宽高算，盒本身不缓存。
 *
 * @property id 字形标识（字符 / 字形名），同集内唯一定序键。
 * @property freq 使用频率，越大越常用。
 * @property w 光栅宽 px（本体，不含留边）。
 * @property h 光栅高 px（本体，不含留边）。
 * @property pad 四周留边 px（钳后 ≥0）。
 * @property invalid 本体宽或高 ≤0。
 * @property clamped 原始 pad <0 被钳到 0。
 */
data class GlyphBox(
    val id: String,
    val freq: Int,
    val w: Int,
    val h: Int,
    val pad: Int,
    val invalid: Boolean,
    val clamped: Boolean,
) {

    /** 含留边宽 = 本体宽 + 2×钳后留边。 */
    val paddedW: Int = w + 2 * pad

    /** 含留边高 = 本体高 + 2×钳后留边。 */
    val paddedH: Int = h + 2 * pad

    /**
     * 超页尺寸：含留边宽 > 页宽，或含留边高 > 页高。
     * invalid 盒不在本方法重复判；页宽高 ≤0 由装箱侧先拦。
     */
    fun oversize(pageW: Int, pageH: Int): Boolean =
        paddedW > pageW || paddedH > pageH

    companion object {

        /**
         * 构造字形盒：pad <0 钳 0 标 [clamped]；w / h ≤0 标 [invalid]。
         * 负宽高原样保留进 [invalid] 对账，不在此翻正尺寸。
         */
        fun of(id: String, freq: Int, w: Int, h: Int, pad: Int): GlyphBox {
            val clamped = pad < 0
            val invalid = w <= 0 || h <= 0
            return GlyphBox(
                id = id,
                freq = freq,
                w = w,
                h = h,
                pad = pad.coerceAtLeast(0),
                invalid = invalid,
                clamped = clamped,
            )
        }
    }
}
