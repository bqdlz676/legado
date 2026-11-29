package io.legado.app.ui.map.globe.host

/**
 * 道相反跳聚焦标量（切片-27 §7.6 / §9.2）。
 *
 * 宿主只存标量 id 与相位键，不存对象引用（§7.6.3）；相位非法 / 缺失回退 [PHASE_EARTH]，
 * 不崩、不留空态（§7.6.2）。
 *
 * @param phase       相位键：EARTH / SKY / COSMO / SHI。
 * @param deityId     神仙卡反跳键（§9.2.2）；普通地球仪进入为 null。
 * @param cosmoAnchor 定位锚点键（方位 / 月令 / 神名 / 星宿 id）；无可定位键为 null。
 */
data class CosmoFocus(
    val phase: String,
    val deityId: String?,
    val cosmoAnchor: String?,
) {
    companion object {
        const val PHASE_EARTH: String = "earth"
        const val PHASE_SKY: String = "sky"
        const val PHASE_COSMO: String = "cosmo"
        const val PHASE_SHI: String = "shi"

        /** 合法相位闭包；extra 不在清单内按 EARTH 兜底。 */
        val VALID_PHASES: Set<String> = setOf(PHASE_EARTH, PHASE_SKY, PHASE_COSMO, PHASE_SHI)
    }
}
