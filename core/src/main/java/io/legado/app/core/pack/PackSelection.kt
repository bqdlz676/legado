package io.legado.app.core.pack

/**
 * 用户可选下载选择模型：下哪些片、哪些档位开不开、网络 / 充电开关，全部由用户显式表达。
 *
 * 核心口径：空 [chosen] 不等于「全选」——P3 按需片必须显式选中才下，内核绝不默认全量；
 * 未选中的片一律进 Planner 的 deferred 表，不许悄悄下。选择态不可变，运行期换人通过
 * [PackScheduler.updateSelection] 换一份新对象，不在原对象上改字段。
 *
 * @param chosen 显式选中的 packId 集合；依赖片是否自动带上见 [autoIncludeDependencies]。
 * @param tierEnabled 档位开关；缺省档位按启用处理（见 [isTierEnabled]）。
 * @param allowMetered 是否允许蜂窝网络下载；false 时蜂窝时机推迟。
 * @param wifiOnly 全局仅 WiFi 开关；true 时非 WiFi 一律推迟，覆盖档位自身网络口径。
 * @param chargingOnly 全局仅充电开关；true 时未充电一律推迟。
 * @param autoIncludeDependencies 依赖片未选中时是否自动带上；false 时本片拒下并给原因。
 */
data class PackSelection(
    val chosen: Set<String>,
    val tierEnabled: Map<PackTier, Boolean> = emptyMap(),
    val allowMetered: Boolean = true,
    val wifiOnly: Boolean = false,
    val chargingOnly: Boolean = false,
    val autoIncludeDependencies: Boolean = true,
) {

    /** 该片是否被显式选中。 */
    fun isChosen(packId: String): Boolean = packId in chosen

    /** 档位是否启用；未登记默认启用，开关只在显式 false 时关闭档位。 */
    fun isTierEnabled(tier: PackTier): Boolean = tierEnabled[tier] ?: true

    companion object {
        /** 空选择：一片未选、档位全启用、允许蜂窝；作为首启默认占位，绝不默认全量。 */
        fun empty(): PackSelection = PackSelection(chosen = emptySet())
    }
}
