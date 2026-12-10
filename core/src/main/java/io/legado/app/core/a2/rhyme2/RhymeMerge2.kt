package io.legado.app.core.a2.rhyme2

/**
 * 韵脚归并内核辅助件：韵脚定位、出韵、闭包回执模型与质量标记枚举。
 *
 * 为什么模型与内核分件：回执为不可变数据，归并 / 展开算法为纯函数入口；分件后统计
 * 画像件只依赖回执模型，不绑定韵书表。
 */

/** 归并质量四态：正常 / 推定 / 钳制 / 非法。 */
enum class RhymeMark2 { PLAIN, ASSUMED, CLAMPED, INVALID }

/**
 * 单句韵脚定位回执。
 *
 * @param lineIndex 句下标（保序）
 * @param char 句末汉字；句中无汉字时为 null
 * @param lineOffset 韵脚在原句内的下标；无汉字为 -1
 * @param rhyme 平水韵部代号；表外汉字为 null
 * @param unknown 有汉字但查无本字韵部（noRhyme）
 * @param offRhyme 与全篇主韵部不符（出韵）
 */
data class FootLocate2(
    val lineIndex: Int,
    val char: Char?,
    val lineOffset: Int,
    val rhyme: String?,
    val unknown: Boolean,
    val offRhyme: Boolean,
)

/**
 * 韵部闭包展开回执。
 *
 * @param seed 起始韵部代号
 * @param members 本部收录字
 * @param connected 邻韵通押 transitively 相连的韵部代号
 * @param expanded 闭包内全部字（本部 + 相连邻韵部）
 * @param mark 质量标记
 */
data class RhymeClosure2(
    val seed: String,
    val members: List<Char>,
    val connected: List<String>,
    val expanded: List<Char>,
    val mark: RhymeMark2,
)

/**
 * 全篇韵脚归并回执。
 *
 * @param foots 逐句韵脚定位回执（保序）
 * @param mainRhyme 韵脚票数最多的韵部；全诗无归部韵脚时为 null
 * @param groups 韵部代号 → 归入该部的韵脚字（保序）
 * @param offRhymeCount 出韵韵脚数（有归部但与主韵部不符）
 * @param noRhymeCount 查无韵部的韵脚数（含无汉字句）
 * @param mixed 触及两个及以上不同韵部
 * @param mark 质量标记
 */
data class RhymeMergeReport2(
    val foots: List<FootLocate2>,
    val mainRhyme: String?,
    val groups: Map<String, List<Char>>,
    val offRhymeCount: Int,
    val noRhymeCount: Int,
    val mixed: Boolean,
    val mark: RhymeMark2,
)
