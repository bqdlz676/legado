package io.legado.app.ui.map.globe.host

/**
 * 道相 phase × mode 判定矩阵（切片-27 §七.1；纯 JVM，可直接进单测）。
 *
 * 合法三格：MAP×EARTH（地图模式 × 地相，现状基线）、MAP×SKY（地图模式 × 天相，
 * 相机推远连续旅程远端）、GUOXUE×COSMO（国学模式 × 道相，本层主态）。
 *
 * 非法格回退不留死态：
 * 1. SHI×*（史相一期不交付，冲突 9）→ MAP×EARTH；
 * 2. GUOXUE×SKY（国学模式 × 天相，冲突 13）→ GUOXUE×COSMO，不叠加星空层；
 * 3. COSMO×MAP（道相退回地图模式）→ MAP×EARTH，零残留摘除；
 * 4. 未登记的模式 / 相位键按基线 EARTH×MAP 收口，不崩、不猜组合。
 *
 * 无 extra / 键空白一律回 EARTH×MAP（§1.4 DoD：无 extra 回 EARTH × MAP）。
 * 适用条件：GlobeActivity 装配期读 extra 后调 [resolve]，按 [Resolved.phase] 决定 enter/exitCosmo；
 * 本对象不持界面状态、不调门面。
 */
object CosmoPhaseMatrix {

    /** 模式键：地图模式（既有 3D 地球仪地理视图 / 推远远端）。 */
    const val MODE_MAP: String = "map"

    /** 模式键：天相（相机推远连续旅程远端，N-019 §九.1）。 */
    const val MODE_SKY: String = "sky"

    /** 模式键：国学模式（盖在地理底图上的体系层，冲突 13）。 */
    const val MODE_GUOXUE: String = "guoxue"

    /**
     * 矩阵判定结果。
     *
     * @param phase 回退后的相位键（取 [CosmoFocus] 常量）；
     * @param mode 回退后的模式键（取本对象 MODE_* 常量）；
     * @param legal 原组合是否落在合法格；
     * @param fellBack 是否经过回退（false = 原样合法格或基线默认）。
     */
    data class Resolved(
        val phase: String,
        val mode: String,
        val legal: Boolean,
        val fellBack: Boolean,
    ) {
        /** 回退后是否落在道相合法格；宿主据此 enterCosmo。 */
        val isCosmo: Boolean get() = phase == CosmoFocus.PHASE_COSMO
    }

    /**
     * 判定 phase × mode 组合；入参可空 / 空白，非法键不抛异常。
     *
     * @param phase 相位键 extra（EARTH / SKY / COSMO / SHI）；null 或空白 = 无 extra。
     * @param mode 模式键 extra（MAP / SKY / GUOXUE）；null 或空白 = 无 extra。
     */
    fun resolve(phase: String?, mode: String?): Resolved {
        val p = phase?.trim().orEmpty()
        val m = mode?.trim().orEmpty()
        // 无 extra / 空白：基线 EARTH×MAP，合法且非回退（§1.4 DoD）。
        if (p.isEmpty() || m.isEmpty()) {
            return Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = true, fellBack = false)
        }
        // 史相一期不交付：任意模式回退基线（冲突 9）。
        if (p == CosmoFocus.PHASE_SHI) {
            return Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = false, fellBack = true)
        }
        return when (m) {
            MODE_MAP -> when (p) {
                CosmoFocus.PHASE_EARTH ->
                    Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = true, fellBack = false)
                CosmoFocus.PHASE_SKY ->
                    Resolved(CosmoFocus.PHASE_SKY, MODE_MAP, legal = true, fellBack = false)
                // COSMO×MAP 非法格：道相退回地图模式，零残留回基线（冲突 13）。
                CosmoFocus.PHASE_COSMO ->
                    Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = false, fellBack = true)
                else ->
                    Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = false, fellBack = true)
            }
            MODE_SKY -> when (p) {
                // 天相只属地图模式；其余相位落天相为非法，回基线不叠加星空层。
                CosmoFocus.PHASE_SKY ->
                    Resolved(CosmoFocus.PHASE_SKY, MODE_MAP, legal = true, fellBack = false)
                else ->
                    Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = false, fellBack = true)
            }
            MODE_GUOXUE -> when (p) {
                CosmoFocus.PHASE_COSMO ->
                    Resolved(CosmoFocus.PHASE_COSMO, MODE_GUOXUE, legal = true, fellBack = false)
                // GUOXUE×SKY 非法：回退 GUOXUE×COSMO，不叠加星空层（冲突 13）。
                CosmoFocus.PHASE_SKY ->
                    Resolved(CosmoFocus.PHASE_COSMO, MODE_GUOXUE, legal = false, fellBack = true)
                else ->
                    Resolved(CosmoFocus.PHASE_COSMO, MODE_GUOXUE, legal = false, fellBack = true)
            }
            // 未登记模式键：回基线，不猜新组合。
            else ->
                Resolved(CosmoFocus.PHASE_EARTH, MODE_MAP, legal = false, fellBack = true)
        }
    }
}
