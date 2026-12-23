package io.legado.app.core.battleformation.stance

/**
 * 一对姿态的相克研判结果（不可变值对象，纯 JVM）。
 *
 * @param attacker 攻方姿态。
 * @param defender 守方姿态。
 * @param advantage 克制加成：>0 攻方占优，<0 守方反克，0 为平手；绝对值不超上限。
 * @param countered true 表示一方克制另一方；false 即平手。
 * @param resolved 研判后归向：平手回 [Stance.NEUTRAL]，非平手归占优一方姿态。
 */
data class StanceRelation(
    val attacker: Stance,
    val defender: Stance,
    val advantage: Double,
    val countered: Boolean,
    val resolved: Stance,
)
