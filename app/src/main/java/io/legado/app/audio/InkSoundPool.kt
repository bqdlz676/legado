package io.legado.app.audio

import io.legado.app.core.audio.SfxFocusDispatcher
import io.legado.app.core.audio.SfxPriorityPolicy.LowerPriorityStrategy
import io.legado.app.core.audio.SfxPriorityPolicy.SfxRequest
import io.legado.app.core.audio.SfxPriorityPolicy.SfxVerdict
import io.legado.app.core.port.AudioFocusPort
import io.legado.app.help.config.AppConfig

/**
 * D27 全 App 响应音效全局单例（InkSoundPool）。
 *
 * 契约：docs/落文-模块契约索引.md:222；实现骨架
 * docs/落文-规格切片/切片-23-全App音效.md:47 至 :67；流配额 maxStreams=4 见
 * docs/落文-规格切片/切片-23-全App音效.md:48；统一 `play(name)` 禁分散调用见
 * docs/落文-规格切片/切片-23-全App音效.md:70；缺资产静默 no-op 不崩见
 * docs/落文-规格切片/切片-23-全App音效.md:83。
 *
 * 通道隔离：本池只承担瞬时 UI 短音效，与 D26 `BgmController` 各持实例、各走调用面
 * （docs/落文-模块契约索引.md:33）；本层不申请长持有音频焦点，不与 BGM / 朗读抢通道，
 * 不复用 ExoPlayer / MediaSession 队列。
 *
 * 占位期口径：真实音效资产未入库，预加载 / 播放全链路经可注入桩口收口；资产表缺失、
 * 键未登记、解码失败一律静默返回，不崩、不向 UI 抛异常、不日志刷屏。
 */
object InkSoundPool {

    /** 流配额固定 4（docs/落文-规格切片/切片-23-全App音效.md:48）；不调高，连点超限由池内排队 / 丢弃，不另建第二座池。 */
    const val MAX_STREAMS = 4

    /**
     * 底层短音效池抽象口；测试用假池替换，生产适配器接 `android.media.SoundPool`
     * （真实池实例化归批 4，docs/路线-D27-全App音效.md:178 至 :184）。
     */
    interface SfxSoundPool {
        /** 按资产键加载，返回 soundId；解码失败返回非正数。 */
        fun load(assetKey: String): Int

        /** 播放已加载 soundId；[volume] 取值 0~1，[priority] 为流优先级。 */
        fun playSound(soundId: Int, volume: Float, priority: Int)

        /** 一帧播放结束回调（可选）；底层池播完后触发，供上层归还焦点。 */
        fun setPlaybackFinishedListener(listener: (() -> Unit)?)
    }

    /** 池工厂口；假工厂在测试里捕获 maxStreams 实参，断言并发上限被真实设置。 */
    interface SfxPoolFactory {
        fun create(maxStreams: Int): SfxSoundPool
    }

    /** 降级告警口（可注入测试桩）；默认静默丢弃，生产适配接 AppLog 归批 3/4。 */
    interface SfxWarningSink {
        /** 记一条音效占位 / 降级告警；[throwable] 为捕获到的内部异常，可空。 */
        fun onSfxWarning(message: String, throwable: Throwable? = null)

        /** 默认静默丢弃；测试用记录桩替换。 */
        object Noop : SfxWarningSink {
            override fun onSfxWarning(message: String, throwable: Throwable?) = Unit
        }
    }

    @Volatile
    private var factory: SfxPoolFactory? = null

    @Volatile
    private var pool: SfxSoundPool? = null

    private val soundIds = mutableMapOf<String, Int>()

    @Volatile
    private var warningSink: SfxWarningSink = SfxWarningSink.Noop

    /** 焦点裁决接线器；由组合根绑定端口后装配，play 入口先裁决再发声。 */
    @Volatile
    private var dispatcher: SfxFocusDispatcher? = null

    /** 绑定池工厂（可替换观测桩）；绑定即按 [MAX_STREAMS] 配额创建底层池。 */
    fun bindFactory(factory: SfxPoolFactory) {
        this.factory = factory
        ensurePool()
    }

    /** 绑定告警口；测试用记录桩替换 Noop，生产适配归批 3/4。 */
    fun bindWarningSink(sink: SfxWarningSink) {
        this.warningSink = sink
    }

    /** 绑定音频焦点端口；注入后 play 入口经裁决器决定能否发声。测试可替换桩口。 */
    fun bindFocusPort(port: AudioFocusPort) {
        dispatcher = SfxFocusDispatcher(port)
    }

    private fun ensurePool(): SfxSoundPool? {
        if (pool == null) {
            val f = factory ?: return null
            pool = f.create(MAX_STREAMS)
        }
        return pool
    }

    /**
     * 预加载：逐条登记可播键的稳定 soundId；合成缓冲在首触播放时按需渲染并缓存。
     * 真实 `R.raw` 资产入库后，此处追加 `load` 解码回填口径（docs/落文-规格切片/切片-23-全App音效.md:44）。
     */
    fun preload() {
        runCatching {
            val p = ensurePool()
            for (entry in SfxAssetRegistry.ALL) {
                if (entry.silent) continue
                if (p == null) {
                    warn("音效池未绑定，静默跳过: ${entry.assetKey}", null)
                    continue
                }
                soundIds[entry.assetKey] = p.load(entry.assetKey)
            }
        }.onFailure { throwable ->
            warn("音效预加载降级被捕获", throwable)
        }
    }

    /**
     * 统一播放入口（docs/落文-规格切片/切片-23-全App音效.md:70）。
     *
     * 流程：注册表查条目 → 静音 / 未知键收口 → 取类别 / 时长参数 → 焦点裁决 →
     * 仅 [SfxVerdict.Play] / [SfxVerdict.Interrupt] 两路真正发声；Queued / Drop* /
     * Suppressed / 未知类别 / 入参非法 / 超并发一律静默返回裁决。
     * 未知键 / 缺参数 / 池未绑定 / 内部异常一律静默 no-op，不抛到调用方。
     */
    fun play(name: String) {
        runCatching {
            val entry = SfxAssetRegistry.entryFor(name)
            if (entry == null) {
                warn("音效未知资产键，静默 no-op: $name", null)
                return
            }
            if (entry.silent) return
            val profile = SfxSynthProfile.profileFor(name)
            if (profile == null) {
                warn("音效无合成参数，静默 no-op: $name", null)
                return
            }
            // 三态开关收口：全静直接返回；仅关键档只放行提示 / 反馈类高优先键，其余静默。
            val soundMode = SfxSoundMode.fromCode(AppConfig.sfxSoundMode)
            when (soundMode) {
                SfxSoundMode.SILENT -> return
                SfxSoundMode.KEY_ONLY -> if (profile.kernelCategory != "提示") {
                    warn("仅关键档：非提示类音效静默: $name", null)
                    return
                }
                SfxSoundMode.ALL_ON -> Unit
            }
            // TODO(W-353): 真实焦点占用待 AudioPlayService:142 / BaseReadAloudService:246
            // 补持有者查询缝后回填；当前按空清单裁决，不编造假占用。
            val request = SfxRequest(
                id = name,
                category = profile.kernelCategory,
                durationMs = profile.durationMs,
            )
            val verdict = dispatcher?.admit(
                request = request,
                occupants = emptyList(),
                muted = soundMode == SfxSoundMode.SILENT,
                lowerStrategy = LowerPriorityStrategy.QUEUE,
            )
            if (verdict == null) {
                warn("焦点裁决器未绑定，本次音效不播放: $name", null)
                return
            }
            // 仅放行播放 / 打断两路；其余裁决不触达底层池。
            when (verdict) {
                is SfxVerdict.Play, is SfxVerdict.Interrupt -> Unit
                else -> return
            }
            val p = pool ?: ensurePool() ?: run {
                warn("音效池未绑定，静默 no-op: $name", null)
                return
            }
            val id = soundIds[name] ?: p.load(name).also { soundIds[name] = it }
            warn("资产缺失·已用合成音: $name", null)
            // 一帧播完归还焦点；未成功申请的请求由接线器侧挡下，不误 release。
            p.setPlaybackFinishedListener { dispatcher?.release(name) }
            p.playSound(id, 1f, 1)
        }.onFailure { throwable ->
            warn("音效播放降级被捕获: $name", throwable)
        }
    }

    private fun warn(message: String, throwable: Throwable?) {
        runCatching { warningSink.onSfxWarning(message, throwable) }
    }

    /** 测试 / 复位用：清掉内存态与已绑桩口，避免用例间串态。 */
    fun resetForTest() {
        factory = null
        pool = null
        soundIds.clear()
        warningSink = SfxWarningSink.Noop
    }
}
