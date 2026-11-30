package io.legado.app.help.audio.bgm

import io.legado.app.help.sim.TurnResult

/**
 * D26 推演 BGM 控制器 · 批 2 链路接线（六路径切轨；不挂真实资产、不接沙盘 UI）。
 *
 * 范围依据：docs/路线-D26-推演BGM.md:198 至 docs/路线-D26-推演BGM.md:201；
 * 包路径裁决：docs/裁决-A组三条-2026-11-30.md:7；阶段一选型与 AAudio 排除口径
 * （docs/裁决-A组三条-2026-11-30.md:14 至 docs/裁决-A组三条-2026-11-30.md:19）。
 * 六路径判据：docs/锚点/D26-批2-六路径.md:21 至 docs/锚点/D26-批2-六路径.md:25；
 * 胜败分流裁决：docs/裁决-D26批2己方判定-2026-11-30.md:7 至 docs/裁决-D26批2己方判定-2026-11-30.md:10。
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

    /**
     * 玩家阵营 side；开局由宿主经 [bindPlayerSide] 告知控制器。
     * 未绑定为 null：战后胜败分流按裁决走 POST_WIN 降级并写告警
     * （docs/裁决-D26批2己方判定-2026-11-30.md:9）。
     */
    @Volatile
    private var playerSide: String? = null

    /** 上一阶段；阶段未变直接 return，不以计时器去抖（docs/锚点/D26-批2-六路径.md:31）。 */
    @Volatile
    private var lastPhase: BgmPhase? = null

    /** 告警口；沿用批 1 既有 [BgmWarningSink]，不新造日志通道；默认静默丢弃。 */
    @Volatile
    private var warningSink: BgmWarningSink = BgmWarningSink.Noop

    /** 绑定底层池（可替换观测桩）；批 1 接真实池实现。 */
    fun bindPool(pool: BgmPool) {
        this.pool = pool
    }

    /** 绑定三态持久化桩口；生产侧绑 AppConfig.bgmSwitch 读写。 */
    fun bindStore(store: BgmSwitchStore) {
        this.store = store
    }

    /**
     * 绑定玩家阵营 side（与 [bindPool] / [bindStore] 同形态，可测试注入）。
     * 相等比较用 `equals`，不做大小写归一、不做模糊匹配
     * （docs/裁决-D26批2己方判定-2026-11-30.md:8）。
     */
    fun bindPlayerSide(side: String?) {
        this.playerSide = side
    }

    /** 绑定告警口；测试用记录桩替换 Noop，生产适配归批 3/4。 */
    fun bindWarningSink(sink: BgmWarningSink) {
        this.warningSink = sink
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
     * OFF 闸门提前返回，不触达底层池（批 0 语义保持）；阶段未变直接 return，
     * 不重起同轨；六路径经 [resolvePhase] 分流后各切对应轨。
     */
    fun checkPhase(turnResult: TurnResult?) {
        // 三态闸门：OFF 时不启新轨，提前返回，不触达任何底层播放。
        if (currentSwitch == BgmSwitch.OFF) return
        val phase = resolvePhase(turnResult, playerSide) ?: return
        // 阶段未变不重起同轨：枚举相等即 return，禁止计时器去抖。
        if (lastPhase == phase) return
        lastPhase = phase
        when (phase) {
            BgmPhase.DEPLOY -> pool?.play(BgmAssetKeys.DRUM_BASS, BgmPhase.DEPLOY)
            BgmPhase.MARCH -> pool?.play(BgmAssetKeys.ERHU_SHORT_BOW, BgmPhase.MARCH)
            BgmPhase.CLASH -> pool?.play(BgmAssetKeys.PIPA_SCRATCH, BgmPhase.CLASH)
            BgmPhase.POST_WIN -> pool?.play(BgmAssetKeys.XIAO_ECHO, BgmPhase.POST_WIN)
            BgmPhase.POST_LOSE -> pool?.play(BgmAssetKeys.CELLO_PIZZICATO, BgmPhase.POST_LOSE)
            BgmPhase.FINALE -> pool?.play(BgmAssetKeys.XIAO_ECHO, BgmPhase.FINALE)
        }
    }

    /**
     * 六路径阶段解析；返回 null 表示不切轨（`turnResult` 为 null 时返回 null）。
     *
     * 判据口径（docs/锚点/D26-批2-六路径.md:21 至 :25）：
     * ① 部署：`turn == 0`；② 行军：`moves` 非空且无遭遇；③ 交战：`encounters` 非空；
     * ④ 战后胜 / 战后败：`victory != null` 且 `winner` 与 [playerSide] 相等比较分流；
     * ⑤ 收尾：胜利结算之后进入 FINALE（定格镜头）。
     */
    private fun resolvePhase(turnResult: TurnResult?, playerSide: String?): BgmPhase? {
        if (turnResult == null) return null
        val victory = turnResult.victory
        if (victory != null) {
            // 收尾：上一阶段已是战后分句，本次胜利结算之后进入剧场收尾，不重播战后轨。
            if (lastPhase == BgmPhase.POST_WIN || lastPhase == BgmPhase.POST_LOSE) {
                return BgmPhase.FINALE
            }
            if (playerSide == null) {
                // 裁决第 3 条：宁可放错一条轨也要发可观测告警，不允许静默 no-op。
                warningSink.onBgmWarning(
                    "BGM 未绑定己方阵营 side，按 POST_WIN 降级播放: winner=${victory.winner}",
                    null,
                )
                return BgmPhase.POST_WIN
            }
            return if (playerSide == victory.winner) BgmPhase.POST_WIN else BgmPhase.POST_LOSE
        }
        if (turnResult.turn == 0) return BgmPhase.DEPLOY
        if (turnResult.encounters.isNotEmpty()) return BgmPhase.CLASH
        if (turnResult.moves.isNotEmpty()) return BgmPhase.MARCH
        return null
    }

    /** 测试 / 复位用：清掉内存态与已绑桩口，避免用例间串态。 */
    fun resetForTest() {
        pool = null
        store = null
        lastPhase = null
        playerSide = null
        warningSink = BgmWarningSink.Noop
    }
}
