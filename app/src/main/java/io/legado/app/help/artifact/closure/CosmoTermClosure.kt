package io.legado.app.help.artifact.closure

import io.legado.app.ui.map.globe.astro.cosmo.Jieqi
import io.legado.app.ui.map.globe.astro.cosmo.Wuxing
import io.legado.app.ui.map.globe.astro.cosmo.Yueling

/**
 * 切片-27 §7.4.2 · 阅读侧国学词条 → 道相反跳路由解析（纯 JVM，不碰 Context / 渲染）。
 *
 * 与 [DeityClosure] 同体例：只做「词条 → 道相聚焦标量」映射，锚点坐标为既有五方 / 中原示意坐标，
 * 不造第六锚点；查不到返回 null，不出死按钮（§9.3.1）。路由中间模型仍走分发层既有
 * `InkRoute.CosmoView`，本对象不建第二套路由类型、不直写 `startActivity`。
 */
object CosmoTermClosure {

    /** 道相相位键（与 [DeityClosure.PHASE_COSMO] 同值；extra `phase=cosmo`）。 */
    const val PHASE_COSMO: String = DeityClosure.PHASE_COSMO

    /**
     * 一条词条道相反跳聚焦标量。
     * @param phase 相位键，闭环固定 [PHASE_COSMO]；
     * @param anchorKey 定位锚点键（整词原文，宿主 extra `cosmoAnchor` 读取）；
     * @param lat/lng 聚焦坐标（无方位锚点落中原 34.0N/112.0E，不编坐标）；
     * @param direction 五方方位（东/南/中/西/北），无归属为 null；
     * @param wuxing 当行五行，无归属为 null；
     * @param yueLingMonth 月令月次（孟春…季冬），无归属为 null。
     */
    data class CosmoTermRoute(
        val phase: String,
        val anchorKey: String,
        val lat: Double,
        val lng: Double,
        val direction: String?,
        val wuxing: String?,
        val yueLingMonth: String?,
    )

    /**
     * 按 `OpenArtifact.type` 与 `artifactId` 解析道相路由。
     * artifactId 契约：`cosmo:<类别标签>:<整词>`（与 CosmoProvider 产出口径逐字对齐）；
     * 格式不符 / 词条查不到返回 null，不交假路由。
     */
    fun route(type: String, artifactId: String): CosmoTermRoute? {
        val parts = artifactId.split(":", limit = 3)
        if (parts.size != 3 || parts[0] != "cosmo") return null
        val token = parts[2]
        return when (type) {
            "cosmo-jieqi" -> jieqiRoute(token)
            "cosmo-yueling" -> yuelingRoute(token)
            "cosmo-ganzhi" -> centralRoute(token, wuxing = null, month = null)
            "cosmo-xiuxiu" -> centralRoute(token, wuxing = null, month = null)
            "cosmo-wuxing" -> wuxingRoute(token)
            else -> null
        }
    }

    /** 节气 → 所属月令月次；无方位锚点，聚焦落中原。 */
    private fun jieqiRoute(token: String): CosmoTermRoute? {
        val row = Jieqi.JIEQI_TABLE.firstOrNull { it.name == token } ?: return null
        val month = Yueling.monthOfBranch(row.monthBranch)?.monthName
        return centralRoute(token, wuxing = null, month = month)
    }

    /** 月令 → 月次 + 当月盛德五行；聚焦落中原。 */
    private fun yuelingRoute(token: String): CosmoTermRoute? {
        val row = Yueling.monthOf(token) ?: return null
        return centralRoute(token, wuxing = row.dominantElement, month = row.monthName)
    }

    /** 五行词条 → 五方锚点；总称「五行」无单行归属，落中原不猜方位。 */
    private fun wuxingRoute(token: String): CosmoTermRoute? {
        if (token == "五行") return centralRoute(token, wuxing = null, month = null)
        val element = Wuxing.Wuxing.values().firstOrNull { it.virtue == token }
            ?: Wuxing.Wuxing.values().firstOrNull { "盛德在${it.element}" == token }
            ?: return null
        val anchor = Wuxing.ANCHORS.first { it.element == element }
        return CosmoTermRoute(
            phase = PHASE_COSMO,
            anchorKey = token,
            lat = anchor.lat,
            lng = anchor.lng,
            direction = anchor.direction,
            wuxing = element.element,
            yueLingMonth = null,
        )
    }

    /** 中原锚点兜底（无方位 / 月次归属时统一落 34.0N/112.0E，不造新锚点）。 */
    private fun centralRoute(anchorKey: String, wuxing: String?, month: String?) = CosmoTermRoute(
        phase = PHASE_COSMO,
        anchorKey = anchorKey,
        lat = DeityClosure.CENTRAL_LAT,
        lng = DeityClosure.CENTRAL_LNG,
        direction = null,
        wuxing = wuxing,
        yueLingMonth = month,
    )
}
