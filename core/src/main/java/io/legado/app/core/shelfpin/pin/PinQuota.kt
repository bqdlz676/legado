package io.legado.app.core.shelfpin.pin

/**
 * 固定位配额判定。
 */
object PinQuota {

    // 配额：current 为已占用槽位；maxSlots<=0 视为不限（未配置上限的场景按开放处理）
    fun allows(current: Int, maxSlots: Int): Boolean {
        if (maxSlots <= 0) return true
        return current < maxSlots
    }
}
