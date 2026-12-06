package io.legado.app.core.compute.card.watermark.sign

/**
 * 为什么需要它：署名由作者与出处两段拼成；缺一段就回落只留另一段，两段全缺给一条非空默认文案，
 * 落图侧永远拿得到可摆的字符串，不出现空串占位。空白（纯空格）视为缺段。
 */
data class SignatureText(
    /** 拼装后可摆文案（非空）。 */
    val text: String,
    val authorPart: String,
    val sourcePart: String,
    /** 是否走了全缺默认文案回落。 */
    val fallbackUsed: Boolean,
)

object SignatureTexts {

    /** 两段之间的分隔符。 */
    const val SEPARATOR: String = " · "

    /** 两段全缺时的默认署名（非空）。 */
    const val DEFAULT_SIGNATURE: String = "落文摘录"

    /**
     * 拼署名文案。
     * @param author 作者段；null / 空白视为缺。
     * @param source 出处段；null / 空白视为缺。
     */
    fun compose(author: String?, source: String?): SignatureText {
        val a = author?.trim().orEmpty()
        val s = source?.trim().orEmpty()
        return when {
            a.isNotEmpty() && s.isNotEmpty() ->
                SignatureText(a + SEPARATOR + s, a, s, fallbackUsed = false)
            a.isNotEmpty() -> SignatureText(a, a, "", fallbackUsed = false)
            s.isNotEmpty() -> SignatureText(s, "", s, fallbackUsed = false)
            else -> SignatureText(DEFAULT_SIGNATURE, "", "", fallbackUsed = true)
        }
    }
}
