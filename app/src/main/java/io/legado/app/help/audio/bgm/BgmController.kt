package io.legado.app.help.audio.bgm

import io.legado.app.help.sim.TurnResult

/**
 * D26 推演 BGM 控制器 · 批 0 骨架（不挂真实资产、不接沙盘 UI）。
 *
 * 范围依据：docs/路线-D26-推演BGM.md:198 至 docs/路线-D26-推演BGM.md:201；
 * 包路径裁决：docs/裁决-A组三条-2026-11-30.md:7；阶段一选型与 AAudio 排除口径
 * （docs/裁决-A组三条-2026-11-30.md:14 至 docs/裁决-A组三条-2026-11-30.md:19）。
 *
 * 通道隔离：本模块不复用既有长轨播放队列与媒体会话链路
 * （docs/落文-规格切片/切片-22-推演BGM.md:80）。
 */
object BgmController {

    /** 底层播放池占位口；批 0 不挂真实池实现，池接入在批 1/2。 */
    interface BgmPool {
        /** 按阶段触发对应轨；资产缺失时实现侧 no-op 降级，不抛异常。 */
        fun play(assetKey: String, phase: BgmPhase)
    }

    /** 三态持久化桩口；生产实现走 AppConfig.bgmSwitch，测试用内存桩。 */
    interface BgmSwitchStore {
        fun readSwitchCode(): Int
        fun writeSwitchCode(code: Int)
    }

    @Volatile
    private var pool: BgmPool? = null

    @Volatile
    private var store: BgmSwitchStore? = null

    /** 上一阶段；批 2 切轨判据「阶段变化才切轨」在此比对（docs/路线-D26-推演BGM.md:115）。 */
    @Volatile
    private var lastPhase: BgmPhase? = null

    /** 绑定底层池（可替换观测桩）；批 1 接真实池实现。 */
    fun bindPool(pool: BgmPool) {
        this.pool = pool
    }

    /** 绑定三态持久化桩口；生产侧绑 AppConfig.bgmSwitch 读写。 */
    fun bindStore(store: BgmSwitchStore) {
        this.store = store
    }

    /** 当前三态；无桩 / 偏好缺失回退默认 ON（docs/路线-D26-推演BGM.md:126）。 */
    val currentSwitch: BgmSwitch
        get() = BgmSwitch.fromCode(store?.readSwitchCode() ?: BgmSwitch.DEFAULT.code)

    /** 写入三态；枚举映射在控制器层收口（docs/路线-D26-推演BGM.md:125）。 */
    fun setSwitch(next: BgmSwitch) {
        store?.writeSwitchCode(next.code)
    }

    /** 点一下切一态：ON → LOW → OFF → ON 循环（docs/落文-规格切片/切片-22-推演BGM.md:70）。 */
    fun cycleSwitch(): BgmSwitch {
        val next = when (currentSwitch) {
            BgmSwitch.ON -> BgmSwitch.LOW
            BgmSwitch.LOW -> BgmSwitch.OFF
            BgmSwitch.OFF -> BgmSwitch.ON
        }
        setSwitch(next)
        return next
    }

    /**
     * 阶段调度入口（链路末段，docs/落文-规格切片/切片-22-推演BGM.md:60）。
     *
     * 批 0 骨架：六条分支在位、全部 no-op；OFF 闸门提前返回，不触达底层池。
     * 阶段解析与切轨动作在批 2 接线
     * （docs/路线-D26-推演BGM.md:208 至 docs/路线-D26-推演BGM.md:211）。
     */
    fun checkPhase(turnResult: TurnResult?) {
        // 三态闸门：OFF 时不启新轨，提前返回，不触达任何底层播放。
        if (currentSwitch == BgmSwitch.OFF) return
        val phase = resolvePhase(turnResult) ?: return
        lastPhase = phase
        when (phase) {
            BgmPhase.DEPLOY -> Unit
            BgmPhase.MARCH -> Unit
            BgmPhase.CLASH -> Unit
            BgmPhase.POST_WIN -> Unit
            BgmPhase.POST_LOSE -> Unit
            BgmPhase.FINALE -> Unit
        }
    }

    /** 批 2 接 SimEngine.tick() 出口判定阶段；批 0 骨架不解析，恒返回 null。 */
    private fun resolvePhase(turnResult: TurnResult?): BgmPhase? = null

    /** 测试 / 复位用：清掉内存态与已绑桩口，避免用例间串态。 */
    fun resetForTest() {
        pool = null
        store = null
        lastPhase = null
    }
}
