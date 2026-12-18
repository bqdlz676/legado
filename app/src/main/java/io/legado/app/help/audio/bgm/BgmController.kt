package io.legado.app.help.audio.bgm

import io.legado.app.help.sim.TurnResult
import io.legado.app.ui.map.crossing.engine.PaceClassifier
import io.legado.app.ui.map.crossing.model.BattleStatus
import io.legado.app.ui.map.crossing.model.TurnSnapshot

/**
 * D26 推演 BGM 控制器 · 批 2 链路接线（六路径切轨；不挂真实资产、不接沙盘 UI）。
 *
 * 范围依据：docs/路线-D26-推演BGM.md:198 至 docs/路线-D26-推演BGM.md:201；
 * 包路径裁决：docs/裁决-A组三条-2026-11-30.md:7；阶段一选型与 AAudio 排除口径
 * （docs/裁决-A组三条-2026-11-30.md:14 至 docs/裁决-A组三条-2026-11-30.md:19）。
 * 六路径判据：docs/锚点/D26-批2-六路径.md:21 至 docs/锚点/D26-批2-六路径.md:25；
 * 胜败分流裁决：docs/裁决-D26批2己方判定-2026-11-30.md:7 至 docs/裁决-D26批2己方判定-2026-11-30.md:10。
 * 收尾口径（D1 第①案 宿主定格通知）：FINALE 由宿主在定格完成回调调 [finale]，
 * 不从 `TurnResult` 字段推断收尾。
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

    /**
     * 降级态：素材缺失 / 物化解码失败后置真，供宿主给弱提示（切片-22:82「喇叭图标给弱提示」）。
     * 为什么放控制器不放池：宿主只认识控制器，多一层池引用会让 UI 绑定两处生命周期。
     */
    @Volatile
    private var degraded: Boolean = false

    /** 当前是否处于「无 BGM 但有音效」的降级态；宿主据此给图标弱提示。 */
    val bgmDegraded: Boolean
        get() = degraded

    /** 池侧失败回调：置降级态（同一失败重复上报幂等）。 */
    fun markDegraded() {
        degraded = true
    }

    /** 池侧起播成功回调：清降级态，弱提示自动消失。 */
    fun clearDegraded() {
        degraded = false
    }

    /** ducking 下压系数：交战音效帧 BGM ≤0.3（切片-22:27）；音效过后恢复到原档音量。 */
    private const val DUCK_SCALE = 0.3f

    /** 下压渐变时间窗：规格 ≤500ms（切片-22:77）。真实池按此值补间，禁瞬时跳变。 */
    const val DUCK_DOWN_MS = 500

    /** 交战音效尾巴等待：大鼓重击 120ms + 余量 30ms；等音效放完再回升，避免恢复吃掉音效。 */
    const val CLASH_SFX_TAIL_MS = 150

    /** 回升渐变时间窗：规格 ≤800ms（切片-22:77）；从音效结束计。 */
    const val RESTORE_UP_MS = 800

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

    /** 交战音效帧下压 BGM 音量到 [DUCK_SCALE]；桩池未实现 [BgmDuckable] 时静默跳过。 */
    fun duckBgm() {
        (pool as? BgmDuckable)?.duck(DUCK_SCALE)
    }

    /** 音效结束恢复 BGM 到原档音量；未实现 duck 口的桩池静默跳过。 */
    fun restoreBgm() {
        (pool as? BgmDuckable)?.restore()
    }

    /** 当前三态；无桩 / 偏好缺失回退默认 ON（docs/路线-D26-推演BGM.md:126）。 */
    val currentSwitch: BgmSwitch
        get() = BgmSwitch.fromCode(store?.readSwitchCode() ?: BgmSwitch.DEFAULT.code)

    /** 写入三态；枚举映射在控制器层收口（docs/路线-D26-推演BGM.md:125）。 */
    fun setSwitch(next: BgmSwitch) {
        store?.writeSwitchCode(next.code)
        when (next) {
            // 切到 OFF 立即停掉在播轨；未实现停止口的桩池静默跳过。
            BgmSwitch.OFF -> (pool as? BgmStoppable)?.stop()
            // 切到 ON / LOW：在播轨立即按新档音量重刷；未实现刷新口的桩池静默跳过。
            else -> (pool as? BgmVolumeRefreshable)?.refreshVolume()
        }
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
     * 回合结果调度入口（链路末段，docs/落文-规格切片/切片-22-推演BGM.md:60）。
     *
     * OFF 闸门提前返回，不触达底层池（批 0 语义保持）；阶段未变直接 return，
     * 不重起同轨；五条回合内 / 战后路径经 [resolvePhase] 分流后各切对应轨。
     * 收尾 FINALE 不由本入口推断：定格镜头由宿主调 [finale] 显式通知（D1 裁决第①案）。
     */
    fun checkPhase(turnResult: TurnResult?) {
        // 三态闸门：OFF 时不启新轨，提前返回，不触达任何底层播放。
        if (currentSwitch == BgmSwitch.OFF) return
        val phase = resolvePhase(turnResult, playerSide) ?: return
        dispatch(phase)
    }

    /**
     * 快照口径阶段裁决入口（GOTY-17 PaceClassifier 供料线）。
     *
     * 与 [checkPhase] 的旧 `TurnResult` 口径并列：本入口只吃 crossing 活栈 [TurnSnapshot]，
     * 阶段判定委托纯函数 [PaceClassifier.classify] 供料，裁决结果仍走既有 [dispatch] 切轨链路；
     * OFF 闸门、阶段未变不重起同轨、资产键映射全部复用控制器既有口径，本入口不另造判定。
     *
     * 为什么单独命名不重载：旧入口参数为 `TurnResult?`，本入口为 `TurnSnapshot?`，两者同为
     * 可空类型，重载后 `checkPhase(null)` 在 Kotlin 重载解析歧义；显式命名把两条供料线分开，
     * 旧调用方零改动、旧 `TurnResult` 路径保留为回退。
     *
     * @param snapshot 本回合快照；null 由分类器按保守档回落 MARCH，不抛异常。
     * @param ownSideId 己方阵营 id；未传时沿用控制器已绑定的 [playerSide]，与旧战后分流口径一致。
     */
    fun checkSnapshotPhase(snapshot: TurnSnapshot?, ownSideId: String? = null) {
        // 三态闸门：与 [checkPhase] 同口径，OFF 时不启新轨，提前返回不触达底层播放。
        if (currentSwitch == BgmSwitch.OFF) return
        val side = ownSideId ?: playerSide
        if (side == null && snapshot != null && snapshot.status != BattleStatus.ONGOING) {
            // 与旧 resolvePhase 未绑阵营降级同口径：宁可放错一条轨也要留可观测告警，不静默 no-op。
            warningSink.onBgmWarning(
                "BGM 未绑定己方阵营 side，战后轨按 POST_WIN 降级播放",
                null,
            )
        }
        // 上一阶段作为终局第二读输入：战后轨 → FINALE 的定格判定由分类器既有口径承担。
        val phase = PaceClassifier.classify(snapshot, side, lastPhase)
        dispatch(phase)
    }

    /**
     * 宿主定格通知入口（D1 裁决第①案：宿主定格事件主动通知控制器）。
     *
     * 动画 / 结算链路播完、定格画面出现时，由宿主显式调用一次；不依赖 `TurnResult`
     * 推断收尾——七字段无 finale / 回合结束 / 定格标记
     * （app/src/main/java/io/legado/app/help/sim/SimEngine.kt:164 至 :171）。
     * 幂等：已进 FINALE 后重复调用不重播、不抛；OFF 闸门提前返回，不触达底层池。
     */
    fun finale() {
        // 三态闸门：OFF 时收尾轨同样不启，提前返回，不触达任何底层播放。
        if (currentSwitch == BgmSwitch.OFF) return
        if (playerSide == null) {
            // 与胜利分流同口径：未绑定己方阵营也留一条可观测告警，不静默 no-op。
            warningSink.onBgmWarning(
                "BGM 未绑定己方阵营 side，收尾轨按 FINALE 降级播放",
                null,
            )
        }
        dispatch(BgmPhase.FINALE)
    }

    /**
     * 阶段下发：阶段未变不重起同轨（枚举相等即 return，禁止计时器去抖）；
     * 阶段变更新触达底层池。资产键只取 [BgmAssetKeys] 既有常量，不新造键值字面量。
     */
    private fun dispatch(phase: BgmPhase) {
        if (lastPhase == phase) return
        lastPhase = phase
        pool?.play(assetKeyOf(phase), phase)
    }

    /** 阶段 → 资产键；只取 [BgmAssetKeys] 既有常量，不新造键值字面量。 */
    private fun assetKeyOf(phase: BgmPhase): String = when (phase) {
        BgmPhase.DEPLOY -> BgmAssetKeys.DRUM_BASS
        BgmPhase.MARCH -> BgmAssetKeys.ERHU_SHORT_BOW
        BgmPhase.CLASH -> BgmAssetKeys.PIPA_SCRATCH
        BgmPhase.POST_WIN -> BgmAssetKeys.XIAO_ECHO
        BgmPhase.POST_LOSE -> BgmAssetKeys.CELLO_PIZZICATO
        BgmPhase.FINALE -> BgmAssetKeys.XIAO_ECHO
    }

    /**
     * 切后台：停掉在播轨，但保留 [lastPhase] 阶段记忆，回前台可原位恢复。
     * 为什么不用「置 OFF」：三态是用户偏好，不能因切后台改写用户选择；未实现停止口的桩池静默跳过。
     */
    fun pauseForBackground() {
        (pool as? BgmStoppable)?.stop()
    }

    /**
     * 让位给用户音乐：用户在落文音乐播放器里起播时停掉在播 BGM（优先级 用户音乐 > BGM）。
     * 只停不置 OFF：三态是用户偏好，用户音乐停后仍按原档恢复。
     */
    fun yieldToUserMusic() {
        (pool as? BgmStoppable)?.stop()
    }

    /**
     * 回前台 / 用户音乐停播后：按上次阶段原位重起一轨，不叠播。
     * 三重闸门：三态 OFF 不动；无阶段记忆（还没开局）不动；池侧还会再拦用户音乐在播与
     * D27 非 ALL 档——所以这里只管「原阶段补一次」，不复制任何判定。
     */
    fun resumeFromBackground() {
        if (currentSwitch == BgmSwitch.OFF) return
        val phase = lastPhase ?: return
        pool?.play(assetKeyOf(phase), phase)
    }

    /**
     * 回合内 / 战后阶段解析；返回 null 表示不切轨（`turnResult` 为 null 时返回 null）。
     *
     * 判据口径（docs/锚点/D26-批2-六路径.md:21 至 :25）：
     * ① 部署：`turn == 0`；② 行军：`moves` 非空且无遭遇；③ 交战：`encounters` 非空；
     * ④ 战后胜 / 战后败：`victory != null` 且 `winner` 与 [playerSide] 相等比较分流。
     * 收尾 FINALE 不经本方法解析：定格镜头由宿主调 [finale] 显式进入（D1 裁决第①案），
     * 不再从 `TurnResult` 字段或上一阶段推断。
     */
    private fun resolvePhase(turnResult: TurnResult?, playerSide: String?): BgmPhase? {
        if (turnResult == null) return null
        val victory = turnResult.victory
        if (victory != null) {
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
