package io.legado.app.core.text.layout.upright

/**
 * 片段类别：竖排正文里夹着的西文 / 数字 / 标点各走哪条旋转口径。
 *
 * 〔分工〕本件只标类别；方向裁决归 [Rotate]，占列归 [Fit]，本件不引用兄弟排版包。
 */
enum class RunKind {

    /** 汉字：随正文直立占格，任何口径下都不允许横躺。 */
    HAN,

    /** 拉丁字母串（可含西文连字符）；半角才进旋转判定。 */
    LATIN,

    /** 数字串（可含小数点）；半角才进旋转判定。 */
    DIGIT,

    /** 其余字符：标点、符号、空白；未知字符先归此类别并标无效。 */
    PUNCT,
}

/**
 * 文本片段：一段同类别、同全半角的连续字符。
 *
 * 〔口径〕本件只持有片段值与校验标记，不测量真实字宽；[lengthPx] 缺测（≤0）时
 * 按码点数 × 列距回落估算并标 [assumed]，真实比例宽由上层测量器回灌。
 *
 * @param halfWidth 半角才需要旋转判定；全角字符随汉字直立占格。
 * @param invalid 校验未通过：未知类别归 PUNCT、或缺测宽度回落。
 * @param assumed 宽度 / 类别为估算兜底值，待上层实测覆盖。
 */
data class Run(
    val text: String,
    val kind: RunKind,
    val lengthPx: Float,
    val halfWidth: Boolean,
    val invalid: Boolean = false,
    val assumed: Boolean = false,
) {

    /** UTF-16 单元数；跨代理对的边界计数以 [codePointCount] 为准。 */
    val utf16Length: Int
        get() = text.length

    /** 码点数：占列与切点按码点计，保证不劈进代理对内部。 */
    val codePointCount: Int
        get() = text.codePointCount(0, text.length)

    companion object {

        /**
         * 构造并校验片段；空文本判无效后跳过（返回 null）。
         *
         * @param colPitchPx 缺测宽度回落用的可注入列距。
         */
        fun create(
            text: String,
            kind: RunKind,
            lengthPx: Float,
            colPitchPx: Float,
            halfWidth: Boolean,
            assumed: Boolean = false,
            invalid: Boolean = false,
        ): Run? {
            // 空串没有可排字符，上层直接跳过，不进片段序列。
            if (text.isEmpty()) return null

            val missingMeasure = lengthPx <= 0f
            val measured = if (missingMeasure) {
                text.codePointCount(0, text.length) * colPitchPx
            } else {
                lengthPx
            }
            return Run(
                text = text,
                kind = kind,
                lengthPx = measured,
                halfWidth = halfWidth,
                invalid = invalid,
                assumed = assumed || missingMeasure,
            )
        }
    }
}
