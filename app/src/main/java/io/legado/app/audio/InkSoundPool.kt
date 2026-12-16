package io.legado.app.audio

import io.legado.app.audio.sfx.SfxDebounce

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

    /**
     * 三态持久化桩口（可注入测试桩）；生产实现走 [SfxModePrefStore] 读写同一偏好键。
     * 枚举映射在控制器层收口，桩口只传 Int 码（对齐 D26 `BgmSwitchStore` 同族形态）。
     */
    interface SfxModeStore {
        /** 读当前三态码；缺失 / 越界由 [SfxMode.fromCode] 回落默认 ALL。 */
        fun readModeCode(): Int

        /** 写三态码（0/1/2）；越界钳制由生产适配器完成。 */
        fun writeModeCode(code: Int)
    }

    /**
     * 音量增益口（可注入测试桩）；生产实现读设置音量档 `sfxVolume` 换算 0–1 增益。
     *
     * 未绑定时回落满档 1f，与占位期 `playSound(id, 1f, 1)` 行为逐字等价，纯 JVM 用例不受影响。
     */
    fun interface SfxGainProvider {
        /** 当前增益，取值 0–1；越界由 [currentGain] 钳制。 */
        fun gain(): Float
    }

    /**
     * 系统铃声态闸门（可注入测试桩）；返回 false 即降级不发声（静音 / 振动 / 未知码值）。
     *
     * 未绑定时视为放行，纯 JVM 用例不必触达 `AudioManager`。
     */
    fun interface SfxRingerGate {
        /** 是否允许发起可听播放。 */
        fun allow(): Boolean
    }

    @Volatile
    private var factory: SfxPoolFactory? = null

    @Volatile
    private var pool: SfxSoundPool? = null

    private val soundIds = mutableMapOf<String, Int>()

    @Volatile
    private var warningSink: SfxWarningSink = SfxWarningSink.Noop

    @Volatile
    private var modeStore: SfxModeStore? = null

    @Volatile
    private var gainProvider: SfxGainProvider? = null

    @Volatile
    private var ringerGate: SfxRingerGate? = null

    @Volatile
    private var debounce: SfxDebounce? = null

    /** 绑定池工厂（可替换观测桩）；绑定即按 [MAX_STREAMS] 配额创建底层池。 */
    fun bindFactory(factory: SfxPoolFactory) {
        this.factory = factory
        ensurePool()
    }

    /** 绑定告警口；测试用记录桩替换 Noop，生产适配归批 3/4。 */
    fun bindWarningSink(sink: SfxWarningSink) {
        this.warningSink = sink
    }

    /** 绑定三态持久化桩口；生产侧绑 [SfxModePrefStore]，测试用内存桩替换。 */
    fun bindModeStore(store: SfxModeStore) {
        this.modeStore = store
    }

    /** 绑定音量增益口；生产侧由 [SfxPlaybackWiring] 绑读设置音量档的实现。 */
    fun bindGainProvider(provider: SfxGainProvider) {
        this.gainProvider = provider
    }

    /** 绑定系统铃声态闸门；生产侧由 [SfxPlaybackWiring] 绑系统铃声态实现。 */
    fun bindRingerGate(gate: SfxRingerGate) {
        this.ringerGate = gate
    }

    /**
     * 绑定连点去抖器（判定项 B4）。未绑定时不做去抖，纯 JVM 既有用例行为不变；
     * 生产侧由 [SfxPlaybackWiring] 绑默认 60ms 间隔的 [SfxDebounce]。
     */
    fun bindDebounce(debounce: SfxDebounce) {
        this.debounce = debounce
    }

    /** 当前生效增益（0–1）；未绑增益口时满档，绑定后每次播放现读。 */
    val currentGain: Float
        get() = (gainProvider?.gain() ?: 1f).coerceIn(0f, 1f)

    /**
     * 当前三态（只读同源入口，供阅读底栏 / 设置页镜像 / D29 设置行卡读取同一状态位）。
     * 无桩 / 偏好缺失回退默认 [SfxMode.DEFAULT]（切片-23:40/:81 默认全响）。
     */
    val currentMode: SfxMode
        get() = SfxMode.fromCode(modeStore?.readModeCode() ?: SfxMode.DEFAULT.code)

    /** 当前三态 toast 文案；D29 设置行卡同源读取入口（只暴露读取，不反向改卡）。 */
    val currentModeLabel: String
        get() = currentMode.toastLabel

    /** 写入三态；枚举映射在本层收口（路线-D27 §2.3）。 */
    fun setMode(mode: SfxMode) {
        modeStore?.writeModeCode(mode.code)
    }

    /** 点一下切一态：ALL → SFX_ONLY → MUTED → ALL 循环；返回落盘后的新态（切片-23:36）。 */
    fun cycleMode(): SfxMode {
        val next = SfxMode.nextOf(currentMode)
        setMode(next)
        return next
    }

    private fun ensurePool(): SfxSoundPool? {
        if (pool == null) {
            val f = factory ?: return null
            pool = f.create(MAX_STREAMS)
        }
        return pool
    }

    /**
     * 预加载：逐条登记占位 / 缺失告警；可播条目按 [SfxAssetRegistry.assetPath] 解析到
     * `assets/sfx/{suffix}.wav` 后在此逐条 `load` 并回填 [soundIds]（docs/落文-规格切片/切片-23-全App音效.md:44）。
     */
    fun preload() {
        runCatching {
            for (entry in SfxAssetRegistry.ALL) {
                if (entry.silent) continue
                if (SfxAssetRegistry.assetPath(entry.assetKey) == null) {
                    warn("音效资产路径未落档（assetPath 解析为空），静默跳过: ${entry.assetKey}", null)
                    continue
                }
                val p = ensurePool()
                if (p == null) {
                    warn("音效池未绑定，静默跳过: ${entry.assetKey}", null)
                    continue
                }
                val id = p.load(entry.assetKey)
                if (id <= 0) {
                    warn("音效解码失败，静默跳过: ${entry.assetKey}", null)
                } else {
                    soundIds[entry.assetKey] = id
                }
            }
        }.onFailure { throwable ->
            warn("音效预加载降级被捕获", throwable)
        }
    }

    /**
     * 统一播放入口（docs/落文-规格切片/切片-23-全App音效.md:70）。
     * 未知键 / 明确静音项 / 缺资产 / 池未绑定 / 内部异常一律静默 no-op，不抛到调用方。
     *
     * 三态闸门（路线-D27 §2.1）：[SfxMode.MUTED] 全静时直接返回，不触达底层池、不记降级告警；
     * [SfxMode.ALL] / [SfxMode.SFX_ONLY] 音效可播。BGM 是否播放由 D26 读同一状态位决策，本层不代播。
     */
    fun play(name: String) {
        runCatching {
            if (currentMode == SfxMode.MUTED) return
            val entry = SfxAssetRegistry.entryFor(name)
            if (entry == null) {
                warn("音效未知资产键，静默 no-op: $name", null)
                return
            }
            if (entry.silent) return
            val id = soundIds[name]
            if (id == null) {
                warn("音效未预加载或资产缺失，静默 no-op: $name", null)
                return
            }
            // 铃声态闸门（路线-D27 第七节 F-73 第 5 条降级口径）：系统静音 / 振动 / 未知不发声。
            if (ringerGate?.allow() == false) {
                warn("系统铃声态降级，静默 no-op: $name", null)
                return
            }
            // 连点去抖（B4）：铃声闸门之后、池判空之前。间隔内重复触发静默丢弃，不记降级告警
            // （连点是正常用户行为，不是故障）；丢弃事件不刷新去抖时间戳，窗口始终从上一次真实
            // 放行时刻起算。放在 MUTED 闸门之后是为了不让"全静时的连点"污染去抖表。
            if (debounce?.shouldAllow(name) == false) return
            val p = pool
            if (p == null) {
                warn("音效池未绑定，静默 no-op: $name", null)
                return
            }
            // 音量：设置页档位 0–100 → 感知增益（dB 曲线，D3）；未绑增益口时仍为满档 1f。
            p.playSound(id, currentGain, 1)
        }.onFailure { throwable ->
            warn("音效播放降级被捕获: $name", throwable)
        }
    }

    /**
     * 调用面白名单断言：[name] 必须是注册表内登记键（12 可播 + 2 静音）。
     * 全仓统一走 [play]，业务处不得传入表外裸键；未知键在 [play] 内静默 no-op。
     */
    fun isAllowedAssetKey(name: String): Boolean =
        SfxAssetRegistry.entryFor(name) != null

    private fun warn(message: String, throwable: Throwable?) {
        runCatching { warningSink.onSfxWarning(message, throwable) }
    }

    /** 测试 / 复位用：清掉内存态与已绑桩口，避免用例间串态。 */
    fun resetForTest() {
        factory = null
        pool = null
        soundIds.clear()
        warningSink = SfxWarningSink.Noop
        modeStore = null
        gainProvider = null
        ringerGate = null
        debounce?.reset()
        debounce = null
    }
}
