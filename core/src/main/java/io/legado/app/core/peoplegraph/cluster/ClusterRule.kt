package io.legado.app.core.peoplegraph.cluster

/**
 * 阵营聚团规则常量与兜底口径（阵营键、权重钳制、迭代上限集中一处）。
 *
 * 为什么规则单列：空簇剔除口径与迭代上限在校验、处理器、测试三侧同引；
 * 散落各处会出现两处阈值漂移，故收成单一来源。
 */
object ClusterRule {

    /** 空态原因码：入参无成员。 */
    const val EMPTY_NO_MEMBER: String = "NO_MEMBER"

    /**
     * 默认簇心迭代轮次：3 轮。
     * 为什么固定次数：种子已按阵营分组，簇心只做位置微调，多轮收益递减；
     * 固定轮次同时是迭代上限——k-means 最坏情况会在簇心间震荡，
     * 不设自由收敛闸可能不收敛死循环，故轮次到顶即截断。
     */
    const val DEFAULT_ITERATIONS: Int = 3

    /** 阵营键：去首尾空白；空白由校验侧拦为坏成员，不在此猜阵营。 */
    fun factionKey(raw: String): String = raw.trim()

    /** 同阵营判定：阵营键相等即同团；比较前各自归一，防空白伪撞。 */
    fun sameFaction(a: String, b: String): Boolean = factionKey(a) == factionKey(b)

    /**
     * 权重钳制：负权重非法（校验侧拦）；零权重在加权平均时回落 1。
     * 为什么零权不剔成员：零权成员仍需入簇参与展示，只是不抬簇心。
     */
    fun sanitizeWeight(raw: Int): Int = if (raw <= 0) 1 else raw
}
