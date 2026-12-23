package io.legado.app.core.host.cloudloop

/**
 * 云头排布结果。
 *
 * singleCloudWidth：单云占宽（本宽除以云头数，向下取整）；
 * gap：相邻云头之间摊余出的间隙（云头多于一时摊到云头间隙数上）；
 * needsShrink：单云宽大于本宽之半时判定为需缩云；
 * suggestedCloudWidth：需缩云时取本宽之半（至少一像素），否则沿用现单云宽。
 */
data class CloudLoopStats(
    val singleCloudWidth: Int,
    val gap: Int,
    val needsShrink: Boolean,
    val suggestedCloudWidth: Int
)
