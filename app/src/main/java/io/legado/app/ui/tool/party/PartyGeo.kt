package io.legado.app.ui.tool.party

/** 党史图层坐标域校验：与 D18 行迹同口径，脏坐标不进渲染通道（路线 §7.3）。 */
internal object PartyGeo {

    fun isValidCoord(lat: Double?, lng: Double?): Boolean {
        if (lat == null || lng == null) return false
        if (!lat.isFinite() || !lng.isFinite()) return false
        return lat in -90.0..90.0 && lng in -180.0..180.0
    }
}
