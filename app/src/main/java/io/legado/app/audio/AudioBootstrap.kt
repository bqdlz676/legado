package io.legado.app.audio

import io.legado.app.constant.AppLog
import io.legado.app.help.audio.bgm.BgmAppConfigStore
import io.legado.app.help.audio.bgm.BgmController
import io.legado.app.help.audio.bgm.BgmWarningSink
import io.legado.app.help.audio.bgm.RealBgmPool

/**
 * 音频链路生产装配收口：把 D27 音效池 / D26 BGM 控制器的桩口绑到生产适配器并预加载。
 *
 * 边界：任一支失败都 runCatching 收口，不拖垮启动、不崩 UI；缺资产时播放链路各自
 * 走既有静默降级 + 告警，不留 TODO、不留空桩。幂等：重复调用不二次建池。
 */
object AudioBootstrap {

    @Volatile
    private var initialized = false

    fun init() {
        if (initialized) return
        initialized = true

        runCatching {
            InkSoundPool.bindFactory(AndroidInkSoundPoolFactory)
            InkSoundPool.bindModeStore(SfxModePrefStore)
            // 生产告警口接 AppLog：缺资产 / 解码失败可观测，不静默吞掉。
            InkSoundPool.bindWarningSink(object : InkSoundPool.SfxWarningSink {
                override fun onSfxWarning(message: String, throwable: Throwable?) {
                    AppLog.put(message, throwable)
                }
            })
            InkSoundPool.preload()
        }.onFailure {
            // 装配/预加载异常原来被 runCatching 整段吞掉，启动期失败无留痕；补一条记录，降级行为不变。
            AppLog.put("音效链路初始化失败", it)
        }

        runCatching {
            BgmController.bindStore(BgmAppConfigStore)
            BgmController.bindPool(RealBgmPool())
            BgmController.bindWarningSink(object : BgmWarningSink {
                override fun onBgmWarning(message: String, throwable: Throwable?) {
                    AppLog.put(message, throwable)
                }
            })
        }.onFailure {
            AppLog.put("BGM 链路初始化失败", it)
        }
    }
}
