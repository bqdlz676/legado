package io.legado.app.core.novelty.curio.name

/**
 * 器物名字符折叠（纯规则内核，零平台依赖）。
 *
 * 为什么归 core：同物异名在落库前必须先把异体字 / 繁简 / 全半角 / 空格标点折成同一字形，
 * 是零平台依赖的文本规则，可在纯 JVM 下单测；本件不读时钟、不读全局状态、不碰 IO，
 * 不 import `android.*`、`androidx.*` 与 `io.legado.app.ui.*`。
 *
 * 〔口径冻结〕
 * - 折叠顺序固定：全半角 → 异体 / 繁简映射 → 拉丁字母小写 → 剔空白 / 非字母数字。
 *   顺序固定是为了两次调用结果逐字符一致；调换顺序会让全角字符落不到异体表上。
 * - 异体 / 繁简只收器物名常见 curated 对；未收录字符原样保留，不猜字形、不做模糊类推。
 * - 空格与标点一律剔除并计数；本件不截断长度，超长交 [NameValidator] 拒长，避免静默改字。
 */
object NameCleaner {

    /**
     * 规范化后名字长度上限（汉字 / 字母 / 数字各算一字）。
     *
     * 依据：器物名多为二至六字，24 覆盖复合称谓与修饰前缀；超长交校验闸拒长，
     * 本件不静默截断以免改掉专名。阈值集中此处，调参只改这一处。
     */
    const val MAX_NAME_LENGTH: Int = 24

    /**
     * 规范化后名字长度下限（含本值）。
     *
     * 依据：单字器物名（如「鼎」「戈」）合法，故下限取 1；0 字即空名，落空名态。
     */
    const val MIN_NAME_LENGTH: Int = 1

    /** 全角 ASCII 可见字符区间起点 U+FF01；全角空格 U+3000 单独按空白处理。 */
    private const val FULL_WIDTH_FIRST: Int = 0xFF01

    /** 全角 ASCII 可见字符区间终点 U+FF5E；与半角 U+0021..U+007E 一一对应。 */
    private const val FULL_WIDTH_LAST: Int = 0xFF5E

    /** 全半角偏移量：全角可见字符码位减去该值即对应半角字符。 */
    private const val FULL_WIDTH_OFFSET: Int = 0xFEE0

    /** 全角空格码位；录入时与普通空白同义，折叠时一并剔除。 */
    private const val IDEOGRAPHIC_SPACE: Char = '　'

    /**
     * 异体 / 繁简 curated 映射表：仅收器物名常见对，键为原字形，值为规范字形。
     *
     * 为什么是小表而非全量繁简库：全量转换需语料库查表，超出纯计算件纯度边界；
     * 未收录字形原样保留，由上层词典二次归并，本件不做可能误改专名的模糊类推。
     */
    private val variantFold: Map<Char, Char> = mapOf(
        '鐙' to '镫', // 马鞍铁具 / 灯台：异体「鐙」规范为「镫」
        '鐔' to '镡', // 剑鼻 / 兵器：异体「鐔」规范为「镡」
        '鉞' to '钺', // 古兵器：繁体「鉞」规范为「钺」
        '罏' to '罍', // 古酒器：异体「罏」规范为「罍」
        '鎧' to '铠', // 甲胄：繁体「鎧」规范为「铠」
        '鏡' to '镜', // 照容器：繁体「鏡」规范为「镜」
        '劒' to '剑', // 兵器：异体「劒」规范为「剑」
        '劔' to '剑', // 兵器：异体「劔」规范为「剑」
        '雲' to '云', // 器物铭文常用繁体「雲」规范为「云」
        '萬' to '万', // 计数 / 铭文繁体「萬」规范为「万」
        '甆' to '瓷', // 陶器异体「甆」规范为「瓷」
    )

    /**
     * 折叠留痕统计：各步剔除 / 折叠了多少字符，供规范化回执回源核对。
     *
     * @param cleaned 折叠后的规范字形串（仅字母 / 数字 / 汉字）。
     * @param spaceDropped 剔除的空白字符数（含全角空格）。
     * @param punctDropped 剔除的标点 / 符号字符数。
     * @param variantFolded 命中异体 / 繁简映射的字符数。
     * @param widthFolded 全角字母 / 数字折叠为半角的字符数。
     */
    data class FoldResult(
        val cleaned: String,
        val spaceDropped: Int,
        val punctDropped: Int,
        val variantFolded: Int,
        val widthFolded: Int,
    )

    /**
     * 对原始器物名跑固定顺序折叠管线，返回规范字形与各步计数。
     *
     * 纯函数、确定性：同一原文两次调用结果逐字符一致；不改入参，不读外部状态。
     * 原文为 `null` 不可能（Kotlin 平台类型由调用方兜底为串）；空串返空 cleaned。
     */
    fun fold(raw: String): FoldResult {
        val out = StringBuilder(raw.length)
        var spaces = 0
        var punct = 0
        var variants = 0
        var widths = 0

        for (ch in raw) {
            var c = ch
            // 第一步：全角空格直接计空白剔除；普通空白后续统一计空白。
            if (c == IDEOGRAPHIC_SPACE) {
                spaces++
                continue
            }
            // 第二步：全角 ASCII 可见字符折半角；先折宽才可能落到字母 / 数字保留位。
            if (c.code in FULL_WIDTH_FIRST..FULL_WIDTH_LAST) {
                c = (c.code - FULL_WIDTH_OFFSET).toChar()
                widths++
            }
            // 第三步：异体 / 繁简映射；映射命中即计数，未收录原样保留。
            val mapped = variantFold[c]
            if (mapped != null) {
                c = mapped
                variants++
            }
            // 第四步：普通空白计空白剔除；空白不进规范串。
            if (c.isWhitespace()) {
                spaces++
                continue
            }
            // 第五步：拉丁字母小写折叠；汉字 / 数字不受大小写影响。
            val folded = if (c.isLetter() && c.isUpperCase()) c.lowercaseChar() else c
            // 第六步：只留字母 / 数字（含汉字）；其余标点符号计标点剔除。
            if (folded.isLetterOrDigit()) {
                out.append(folded)
            } else {
                punct++
            }
        }

        return FoldResult(
            cleaned = out.toString(),
            spaceDropped = spaces,
            punctDropped = punct,
            variantFolded = variants,
            widthFolded = widths,
        )
    }
}
