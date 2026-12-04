package io.legado.app.core.a2.verse2

/**
 * 平仄判定。
 *
 * 为什么只按普通话一二声归平、三四声归仄而不纳入古入声：本层是纯 JVM 演示口径，
 * 古入声归派要依赖平水韵与方言读音表，属上层数据资产；拿现代声调粗分能先把格律
 * 骨架跑通，古音校正留待数据包挂接。表外汉字与非汉字一律返 unknown，不猜平仄。
 */

/** 平仄三态：平、仄、未知（表外汉字或非汉字，不参与违律计数）。 */
enum class ToneKind { PING, ZE, UNKNOWN }

/**
 * 单字平仄回执。
 *
 * @param char 原字
 * @param kind 判定平仄；表外与非汉字为 [ToneKind.UNKNOWN]
 * @param polyphone 该字在本层登记表内为多音字，取的是首选声调
 * @param unknown 表外汉字或非汉字，无法判定平仄
 */
data class ToneOutcome(
    val char: Char,
    val kind: ToneKind,
    val polyphone: Boolean,
    val unknown: Boolean,
)

/**
 * 平仄判定器：内附精简常用字声调表，多音字取首选声调并打 polyphone 标记。
 *
 * 为什么多音字只存首选声调而不存全调：格律检测首读已够用；并列异读属数据资产，
 * 应由上层全量表挂接，本层标 polyphone 提示「此字有他调，别当唯一平仄」。
 */
object ToneTeller {

    /** 常用字首选声调精简表：1 阴平、2 阳平、3 上声、4 去声。 */
    private val TONE: Map<Char, Int> = mapOf(
        // 平声（一二声）
        '山' to 1, '天' to 1, '风' to 1, '心' to 1, '花' to 1,
        '江' to 1, '书' to 1, '诗' to 1, '开' to 1,
        '人' to 2, '来' to 2, '林' to 2, '明' to 2, '愁' to 2,
        // 仄声（三四声）
        '水' to 3, '马' to 3, '手' to 3, '海' to 3, '远' to 3,
        '古' to 3, '雪' to 3, '鸟' to 3,
        '月' to 4, '上' to 4, '下' to 4, '绿' to 4, '暮' to 4,
        '静' to 4, '夜' to 4, '树' to 4,
    )

    /** 多音字登记表：值为首选声调；其余异读本层不下钻。 */
    private val POLYPHONE: Map<Char, Int> = mapOf(
        '行' to 2, '长' to 2, '重' to 4, '乐' to 4,
    )

    /**
     * 判定单字平仄。
     *
     * 多音字先落首选声调并标 polyphone；常用字按表归平/仄；CJK 基本平面内查不到
     * 本字声调的，与标点、拉丁、假名等非汉字一并返 unknown，不计入违律。
     */
    fun tell(char: Char): ToneOutcome {
        if (!isCjk(char)) {
            return ToneOutcome(char, ToneKind.UNKNOWN, polyphone = false, unknown = true)
        }
        POLYPHONE[char]?.let { tone ->
            return ToneOutcome(char, kindOf(tone), polyphone = true, unknown = false)
        }
        TONE[char]?.let { tone ->
            return ToneOutcome(char, kindOf(tone), polyphone = false, unknown = false)
        }
        return ToneOutcome(char, ToneKind.UNKNOWN, polyphone = false, unknown = true)
    }

    /** 整串逐字判定；顺序与原串一致。 */
    fun tellText(text: String): List<ToneOutcome> = text.map { tell(it) }

    /** 声调归平仄：1/2 为平，3/4 为仄；越界声调按未知处理，不硬猜。 */
    private fun kindOf(tone: Int): ToneKind = when (tone) {
        1, 2 -> ToneKind.PING
        3, 4 -> ToneKind.ZE
        else -> ToneKind.UNKNOWN
    }

    /** CJK 统一表意文字基本平面判定；扩展区字同样走表外回落。 */
    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return code in 0x4E00..0x9FFF
    }
}
