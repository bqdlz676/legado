package io.legado.app.help.person.graph

import io.legado.app.help.person.ner.NerRelationType

/**
 * KNOW-EXIST-01 · 关系图敌对边样式契约（纯 JVM 参数契约，不依赖 Compose / Canvas）。
 *
 * 规格 §6.1 KNOW-NER-01 / D14：暖金节点 + 铜色连线 + 朱砂敌对虚线。
 * 基线 `RelationGraphCanvas` 敌对关系未标色（统一铜色实线）；本件收口颜色 / 线型 / 线宽
 * 参数契约，画布宿主（UI 域）按 [colorFor] / [dashFor] 取参渲染，本层不改 UI 文件。
 *
 * 颜色口径：朱砂 #C23B2E（既有 TEXT_ACCENT token）；铜色 #8B6914（既有 BRAND_COPPER）。
 * 敌对边虚线周期 10dp 实 / 7dp 空；非敌对边铜色实线（dash = null）。
 */
object EnmityStyle {

    /** 朱砂 ARGB：敌对关系边。 */
    const val HOSTILE_COLOR_ARGB: Long = 0xFFC23B2EL

    /** 古铜 ARGB：非敌对共现 / 交游边。 */
    const val FRIENDLY_COLOR_ARGB: Long = 0xFF8B6914L

    /** 敌对虚线周期：实 10 / 空 7（逻辑像素，宿主按密度换算）。 */
    val HOSTILE_DASH: FloatArray = floatArrayOf(10f, 7f)

    /** 敌对关系标签集合（与 NER 关系判定同一口径）。 */
    fun isHostile(label: String): Boolean = NerRelationType.isHostile(label)

    /** 边颜色：敌对朱砂，其余铜色。 */
    fun colorFor(label: String): Long =
        if (isHostile(label)) HOSTILE_COLOR_ARGB else FRIENDLY_COLOR_ARGB

    /** 边线型：敌对返虚线段周期；其余返 null（实线）。 */
    fun dashFor(label: String): FloatArray? =
        if (isHostile(label)) HOSTILE_DASH else null

    /**
     * 线宽：随共现权重增长，基线 1dp 起步、权重每点 +0.15dp，封顶 10 点。
     * 与画布既有口径一致，契约层不另造尺子。
     */
    fun strokeWidth(weight: Int, baseDp: Float = 1f, stepDp: Float = 0.15f, cap: Int = 10): Float =
        baseDp + minOf(weight, cap) * stepDp
}
