package io.legado.app.audio

import io.legado.app.utils.getPrefInt
import io.legado.app.utils.putPrefInt
import splitties.init.appCtx

/**
 * D27 三态持久化生产适配器（SharedPreferences 单键 Int 读写）。
 *
 * 单源口径（路线-D27 §2.2/§2.4）：阅读底栏与设置页镜像都是同一状态位的订阅方，
 * 不各自缓存开关值、不经事件总线互推；任一处切换落盘后，另一处经偏好监听重组读到同一值。
 * 键位沿既有 `getPrefInt` / `putPrefInt` 范式（对照 `AppConfig.bgmSwitch` 同族写法）；
 * 三态存 Int（0/1/2），枚举映射收口在 [SfxMode]。
 *
 * 边界：本适配器只做持久化读写，不持有 Compose 状态；纯 JVM 单测经
 * `InkSoundPool.bindModeStore` 注入内存桩，不触达本类的 Android 偏好。
 */
object SfxModePrefStore : InkSoundPool.SfxModeStore {

    /** 持久化键位；与 D26 `bgmSwitch` 各自独立键位，不共用一个偏好（路线-D27 §2.3）。 */
    const val PREF_KEY = "sfxMode"

    // 为什么兜 runCatching：截图帧与纯 JVM 单测没有 Application 进程（splitties appCtx 取进程名即 NPE），
    // 读偏好失败回退默认"全响"，写偏好失败静默跳过——生产真机上 appCtx 恒可用，兜底只在无壳环境生效。
    override fun readModeCode(): Int = runCatching {
        appCtx.getPrefInt(PREF_KEY, SfxMode.DEFAULT.code)
    }.getOrDefault(SfxMode.DEFAULT.code)

    override fun writeModeCode(code: Int) {
        runCatching {
            appCtx.putPrefInt(PREF_KEY, code.coerceIn(SfxMode.ALL.code, SfxMode.MUTED.code))
        }
    }
}
