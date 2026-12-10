package io.legado.app.core.a2.rhyme2

/**
 * 韵部归并：同韵部韵脚计数，跨韵部混押标 mixed 留痕。
 *
 * 为什么混押只留痕不强行归一：转韵、借韵在古体诗里本属常见，硬并成一部会抹掉
 * 作者有意的换韵；本层把触及的韵部与各自字数列清，mixed 只作标记，是否判误归上层
 * 诗体规则决定。
 */

/**
 * 一首诗的韵部归并回执。
 *
 * @param mainRhyme 韵脚数最多的韵部；全为 noRhyme 时为 null
 * @param groups 韵部 → 归入该部的韵脚字数；noRhyme 不入此表
 * @param mixed 触及两个及以上不同韵部，标跨部混押
 * @param noRhymeCount 句末查无韵部的韵脚数
 * @param rhymeFootCount 真正归到韵部的韵脚数
 */
data class RhymeGroupReport(
    val mainRhyme: String?,
    val groups: Map<String, Int>,
    val mixed: Boolean,
    val noRhymeCount: Int,
    val rhymeFootCount: Int,
)

/**
 * 韵部分组器：按韵部代号归集韵脚，定主韵、判混押。
 *
 * 为什么主韵取计数最多而不是首句韵脚：首句可入韵也可不入韵，首句韵未必是全诗主韵；
 * 按票数定主韵，换韵诗里后韵占优时主韵随之切换，留痕 groups 仍能看出旧韵。
 */
object RhymeGroup {

    /**
     * 归并一组韵脚回执。
     *
     * noRhyme 韵脚只计数、不入 groups；同部票数并列时按首次出现次序取先到者为主韵。
     */
    fun analyze(foots: List<RhymeFoot>): RhymeGroupReport {
        val groups = LinkedHashMap<String, Int>()
        var noRhymeCount = 0
        var rhymeFootCount = 0

        foots.forEach { foot ->
            if (foot.noRhyme || foot.rhyme == null) {
                noRhymeCount++
                return@forEach
            }
            groups[foot.rhyme] = (groups[foot.rhyme] ?: 0) + 1
            rhymeFootCount++
        }

        val mainRhyme = groups.entries.maxByOrNull { it.value }?.key
        return RhymeGroupReport(
            mainRhyme = mainRhyme,
            groups = groups.toMap(),
            mixed = groups.size > 1,
            noRhymeCount = noRhymeCount,
            rhymeFootCount = rhymeFootCount,
        )
    }
}
