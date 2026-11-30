package io.legado.app.help.audio.bgm

/**
 * BGM 降级告警口（可注入测试桩）。
 *
 * 为什么独立接口：仓内 AppLog 依赖 appCtx / EventBus / android.util.Log，
 * 纯 JVM 单测不可触达；占位期 warning 先经此口收口，生产适配（接 AppLog）归批 3/4。
 */
interface BgmWarningSink {

    /** 记一条 BGM 占位 / 降级告警；[throwable] 为捕获到的内部异常，可空。 */
    fun onBgmWarning(message: String, throwable: Throwable? = null)

    /** 默认静默丢弃；测试用记录桩替换。 */
    object Noop : BgmWarningSink {
        override fun onBgmWarning(message: String, throwable: Throwable?) = Unit
    }
}

/**
 * D26 推演 BGM 占位池（批 1 · 不挂真实资产、不实例化任何播放通道）。
 *
 * 实现 [BgmController.BgmPool]：五键占位逐个可达；缺真实资产 / 未知键 / 内部异常
 * 一律静默 no-op + 告警链路，不崩、不把异常抛到 UI
 * （docs/落文-规格切片/切片-22-推演BGM.md:82；docs/路线-D26-推演BGM.md:174）。
 *
 * 通道隔离：本类不引入长轨播放器、媒体会话或系统音频池任何类型；
 * 真实池实例化归批 4（docs/路线-D26-推演BGM.md:220）。
 */
class BgmPlaceholderPool(
    private val warningSink: BgmWarningSink = BgmWarningSink.Noop,
) : BgmController.BgmPool {

    override fun play(assetKey: String, phase: BgmPhase) {
        // 逐条 runCatching：资产解析 / 占位判定中任何异常都在此收口，不外抛到调用方。
        runCatching {
            val entry = BgmAssetRegistry.entryFor(assetKey)
            if (entry == null) {
                warningSink.onBgmWarning("BGM 未知资产键，静默 no-op: $assetKey ($phase)", null)
                return
            }
            if (entry.isPlaceholder) {
                // 占位分支：真实资产未入库，不解码、不触达底层播放，仅记一条告警。
                warningSink.onBgmWarning(
                    "BGM 资产占位缺失，静默 no-op: ${entry.assetKey} ($phase)",
                    null,
                )
                return
            }
            // 真实资产加载 / 播放归批 4；占位期注册表内不会走到此分支。
            warningSink.onBgmWarning("BGM 真实池尚未接入: ${entry.assetKey} ($phase)", null)
        }.onFailure { throwable ->
            warningSink.onBgmWarning(
                "BGM 播放降级被捕获，静默 no-op: $assetKey ($phase)",
                throwable,
            )
        }
    }
}
