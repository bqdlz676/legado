package io.legado.app.help.audio.bgm

import io.legado.app.help.config.AppConfig

/**
 * D26 BGM 三态持久化生产适配器：读写既有 [AppConfig.bgmSwitch] 偏好键。
 *
 * 与 D27 [io.legado.app.audio.SfxModePrefStore] 同族形态：只落 Int 码，枚举映射在
 * [BgmController] 收口；键位独立，不与音效三态共用一个偏好。
 */
object BgmAppConfigStore : BgmController.BgmSwitchStore {

    override fun readSwitchCode(): Int = AppConfig.bgmSwitch

    override fun writeSwitchCode(code: Int) {
        AppConfig.bgmSwitch = code
    }
}
