package io.legado.app.core.a2.rhyme2

/**
 * 韵脚提取：取每句末字归韵部。
 *
 * 为什么句末字之前的韵字不参与押韵判定：近体诗押韵只看句尾韵脚，句中字即便同韵
 * 也不入韵位；提前归并会把铺陈字误当成韵脚，混押判断随之失真。句末无汉字、或末字
 * 查无本字韵部，一律标 noRhyme，不猜邻韵。
 */

/**
 * 单句韵脚回执。
 *
 * @param char 句末汉字；句中无汉字时为 null
 * @param rhyme 韵部代号；查无本字韵部或无汉字时为 null（即 noRhyme）
 * @param polyphone 该字在本层登记表内为多音字，取的是首选韵部
 * @param noRhyme 未取到可归韵部的韵脚
 */
data class RhymeFoot(
    val char: Char?,
    val rhyme: String?,
    val polyphone: Boolean,
    val noRhyme: Boolean,
)

/**
 * 韵脚提取器：内附精简韵部归字表，多音字取首选韵部并打 polyphone 标记。
 *
 * 为什么韵部只存粗代号而不套平水韵一百六部：core 层零外部依赖，本层只钉死「末字
 * 归哪一粗韵部、是否同部」这条口径；细韵归并与通押规则属上层韵书数据，挂接另单。
 */
object RhymeExtractor {

    /** 常用字 → 粗韵部代号精简表；同代号视为同部。 */
    private val RHYME: Map<Char, String> = mapOf(
        '花' to "a", '家' to "a", '霞' to "a",
        '山' to "an", '间' to "an", '还' to "an", '难' to "an",
        '江' to "ang", '长' to "ang", '香' to "ang", '堂' to "ang",
        '溪' to "i", '西' to "i", '啼' to "i", '衣' to "i",
        '书' to "u", '湖' to "u", '孤' to "u", '无' to "u",
        '月' to "e", '雪' to "e", '色' to "e", '客' to "e",
    )

    /** 多音字登记表：值为首选韵部；其余异读本层不下钻。 */
    private val POLYPHONE: Map<Char, String> = mapOf(
        '斜' to "e", '看' to "an",
    )

    /** 提取一句韵脚：取句内最后一个汉字归部；无汉字或查无韵部标 noRhyme。 */
    fun extract(line: String): RhymeFoot {
        val char = lastHanzi(line) ?: return RhymeFoot(null, null, polyphone = false, noRhyme = true)
        POLYPHONE[char]?.let { rhyme ->
            return RhymeFoot(char, rhyme, polyphone = true, noRhyme = false)
        }
        RHYME[char]?.let { rhyme ->
            return RhymeFoot(char, rhyme, polyphone = false, noRhyme = false)
        }
        return RhymeFoot(char, null, polyphone = false, noRhyme = true)
    }

    /** 逐句提取韵脚；顺序与原句序一致。 */
    fun extractPoem(lines: List<String>): List<RhymeFoot> = lines.map { extract(it) }

    /** 从句尾向前取第一个 CJK 汉字；标点、拉丁、假名等不算韵脚位。 */
    private fun lastHanzi(line: String): Char? {
        line.lastOrNull { isCjk(it) }?.let { return it }
        return null
    }

    /** CJK 统一表意文字基本平面判定；扩展区字同样走表外 noRhyme 回落。 */
    private fun isCjk(char: Char): Boolean {
        val code = char.code
        return code in 0x4E00..0x9FFF
    }
}
