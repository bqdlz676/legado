package io.legado.app.ui.map.globe.astro.cosmo

import io.legado.app.audio.InkSoundPool

/**
 * 附录 M · 星宿 / 星官 / 节气点击音效生产适配器。
 *
 * 〔接线口径〕槽位名透传 D27 [InkSoundPool.play]；池未就绪、槽位资产未登记 / 缺失、
 * 系统铃声态静音时，由 [InkSoundPool] 侧静默 no-op，本层不抛异常、不假称已响。
 *
 * 〔与契约面关系〕[AstroSfxWire] 只登记稳定槽位名；本件是仓内唯一把槽位名接到全局音效池的
 * 生产实现。日后 D27 槽位枚举走强类型，以 D27 规格为准改接线，本层不保留字符串双轨。
 */
object AstroSfxSoundPoolAdapter : AstroSfxPlayer {

    override fun play(slotName: String) {
        InkSoundPool.play(slotName)
    }
}
