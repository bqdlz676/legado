package io.legado.app.ui.map.guide

import io.legado.app.utils.getPrefBoolean
import io.legado.app.utils.putPrefBoolean
import io.legado.app.utils.removePref
import splitties.init.appCtx

/**
 * MAP-GUIDE-01 · 引导标志生产持久化口（SharedPreferences 单键布尔读写）。
 *
 * 〔口径〕完成 / 跳过标志按引导键落盘；重装复位清指定键或全量已知键。读偏好失败按「未完成」
 * 兜底（下次进入仍出引导），写失败静默跳过——生产真机 appCtx 恒可用，兜底只在无壳测试生效。
 *
 * 〔边界〕本件只做持久化读写，不持 Compose 状态；纯 JVM 单测经内存桩 [MapGuideStateMachine]
 * 覆盖状态机，不触达本类的 Android 偏好。
 */
object MapGuidePrefStore : GuideStore {

    /** 地图单壳引导键。 */
    const val KEY_MAP: String = "map"

    /** 地球仪引导键。 */
    const val KEY_GLOBE: String = "globe"

    /** 星空引导键。 */
    const val KEY_SKY: String = "sky"

    /** 平面墨卡托引导键。 */
    const val KEY_PLANAR: String = "planar"

    /** 穿越 / 推演引导键。 */
    const val KEY_CROSSING: String = "crossing"

    /** 地形沙盘引导键。 */
    const val KEY_SANDBOX: String = "sandbox"

    /** 名著 / 大观园场景引导键。 */
    const val KEY_GARDEN: String = "garden"

    /** 全量复位可清的已知键表；未知键不扫全盘，避免与其它偏好互相牵连。 */
    private val KNOWN_KEYS: List<String> = listOf(
        KEY_MAP, KEY_GLOBE, KEY_SKY, KEY_PLANAR, KEY_CROSSING, KEY_SANDBOX, KEY_GARDEN,
    )

    private fun prefKey(key: String): String = "map_guide_$key"

    override fun isFinished(key: String): Boolean =
        runCatching { appCtx.getPrefBoolean(prefKey(key), false) }.getOrDefault(false)

    override fun markFinished(key: String) {
        runCatching { appCtx.putPrefBoolean(prefKey(key), true) }
    }

    override fun reset(key: String) {
        runCatching { appCtx.removePref(prefKey(key)) }
    }

    override fun resetAll() {
        KNOWN_KEYS.forEach { reset(it) }
    }
}
