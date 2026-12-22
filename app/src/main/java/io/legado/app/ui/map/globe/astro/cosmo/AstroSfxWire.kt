package io.legado.app.ui.map.globe.astro.cosmo

/**
 * 附录 M · 星宿 / 星官 / 节气点击音效接线（纯 JVM 契约面）。
 *
 * 〔口径〕槽位名在此单源登记；播放由可注入 [AstroSfxPlayer] 完成，生产适配器接 D27 `InkSoundPool.play`，
 * 池未就绪 / 资产缺失由 D27 侧 no-op，本层不自带空播放实现、不假称已响。
 *
 * 〔与 [CosmoSfx] 关系〕节气律音槽位沿用 [CosmoSfx.JIEQI_SLOT_NAME]；本件只补星点 / 星官点击槽位，
 * 不另起一套节气名。
 */
interface AstroSfxPlayer {
    /** 按槽位名播放瞬时音效；缺资产静默返回。 */
    fun play(slotName: String)
}

object AstroSfxWire {

    /** 单星点击槽位名。 */
    const val STAR_CLICK_SLOT: String = "astro_star_click"

    /** 星官 / 宿点击槽位名。 */
    const val MANSION_CLICK_SLOT: String = "astro_mansion_click"

    /** 单星点击音效。 */
    fun playStarClick(player: AstroSfxPlayer) = player.play(STAR_CLICK_SLOT)

    /** 星官 / 宿点击音效。 */
    fun playMansionClick(player: AstroSfxPlayer) = player.play(MANSION_CLICK_SLOT)

    /** 节气律音音效（沿用 [CosmoSfx] 既有槽位名）。 */
    fun playJieqi(player: AstroSfxPlayer) = player.play(CosmoSfx.JIEQI_SLOT_NAME)
}
