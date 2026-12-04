package io.legado.app.core.bubble

import kotlin.math.abs

/**
 * 气泡「关闭动作收尾与位置还原校验」纯 JVM 内核（气泡交互柱第六件；A 段纯新增，只判关闭
 * 收尾、快照留存、内容复用与还原校验，不做几何排布、不做状态机主体）。
 *
 * 〔规格回源〕唯一来源 `docs/落文-规格切片/切片-02-气泡协议.md`：
 *  - :21「关闭：滚动、翻页、点空白 → 气泡消失，不留任何残余状态」：切页 / 切书走快照释放
 *    分支，不回滚到旧位置；点空白 / 返回键 / 下滑走还原分支。
 *  - :21「半屏 sheet：……关闭后滚动位置与文字一字不差」：还原分支按打开时留存快照复算
 *    锚点、回滚让位补偿量；校验结论由同一输入重算得到，不缓存上一帧几何结果。
 *  - :21 §5「关闭详情后，阅读位置、滚动位置、下划线状态完全一致」：还原校验两级降级——
 *    小漂移微调滚动，大漂移 / 锚点丢失交排布件重新定位；下划线状态留存归上层排版层。
 *  - :27「返回后位置不丢、不重排」：与 :21 复原条款同一契约；超时 / 加载失败关闭位置仍回
 *    原位，只作废本次内容。
 *  - :26「底部半屏 sheet，原文永远在场」：关闭收束不把原文移出阅读视口。
 *
 * 〔职责边界〕本件只回答「关闭时谁来还原、补偿多少、旧快照放不放、上一份内容能不能连开
 * 复用、在途取数与迟到结果怎么处置、还原校验过没过 / 漂移到哪一档」。排布几何（命中矩形、
 * 气口、让位补偿量数值）归 [BubbleAnchorPlacer]；开合与三态迁移主体归 [BubbleSheetStint]；
 * 气泡字段与四类动作归 [BubbleContent]。本件不构造新矩形、不自算补偿向量、不发请求、不画。
 *
 * 〔唯一还原决策来源〕关闭收尾与还原校验的裁决只有本件 [arbitrate] 一个入口；
 * [BubbleAnchorPlacer] 只算这一帧摆在哪、不决定是否还原；[BubbleSheetStint] 只决定态迁移、
 * 不拍还原板；上层视觉、手势、返回栈只允许把触发与快照交回本件，不得自行回滚滚动或自行清快照。
 *
 * 〔纯 JVM 口径〕不可变数据 + 纯函数；不依赖 Android / Compose / 网络 / 时钟 / 随机；超时
 * 只吃入参时间戳 [DismissRequest.dismissAtEpochMs]，本件不自己取 now；同输入两次裁决逐字段
 * 相等。非法输入落 [DismissOutcome.Invalid] 封闭分支，禁 `null` 兜底、禁静默降级、禁空白态。
 */
object BubbleDismissPolicy {

    /**
     * 锚点漂移视为无漂移的贴边容差（dp）：与 [BubbleAnchorPlacer] 同一浮点口径，恰好压线
     * 不算漂移，避免临界值被误判降级。
     */
    private const val DRIFT_ALIGN_EPSILON_DP: Float = 1e-6f

    /**
     * 细调 / 重定位分界阈值（dp）。规格未给漂移降级阈值：兜底取 8dp——小于此量级视为排版
     * 呼吸级偏移，微调滚动补偿即可归位；超过此量级说明行框重排，锚点须交排布件按当前视口
     * 重新定位。取值经验依据：一行正文行距约 20~32dp，8dp 不足半行，半行以上偏移已不能靠
     * 滚动细调遮住。接线层可按字号档位复核。
     */
    private const val DRIFT_FINE_TUNE_DP: Float = 8f

    /**
     * 关闭收尾裁决入口（纯函数：不改入参、不持有可变状态、不抛受检异常）。
     *
     * 裁决优先级（冻结，高者先收口）：切书 / 切章释放 → 切页释放 → 内容加载失败作废内容 →
     * 超时作废内容 → 正常关闭（点空白 / 返回键 / 下滑）还原。在途取数一律取消，迟到结果一律
     * 丢弃，不覆盖已关闭态。
     *
     * @param request 关闭请求快照：打开时锚点快照副本、触发来源、当前态、当前锚点矩形、当前
     *   滚动位置、在途取数标志、内容是否已就绪、关闭时刻时间戳（留痕，不取时钟）。
     * @return 密封结论两分支：[DismissOutcome.Dismissed] / [DismissOutcome.Invalid]。
     */
    fun arbitrate(request: DismissRequest): DismissOutcome {
        // 边界闸一：打开快照与当前态自相矛盾——已关闭态却带快照，属上层装配缺陷，落 Invalid
        // 不凭空还原。
        if (request.current == SheetState.CLOSED && request.snapshot != null) {
            return invalid(request, "当前已是关闭态却携带打开快照，装配矛盾，不凭空收束")
        }

        // 边界闸二：快照内锚点矩形非有限值，不进任何还原 / 比对分支。
        request.snapshot?.let { snapshot ->
            if (!snapshot.openAnchor.isFinite()) {
                return invalid(request, "打开快照锚点矩形非法：非有限值")
            }
        }

        return when (request.trigger) {
            DismissTrigger.BOOK_CHANGED -> closeBookChanged(request)
            DismissTrigger.PAGE_TURNED -> closePageTurned(request)
            DismissTrigger.CONTENT_LOAD_FAILED -> closeLoadFailed(request)
            DismissTrigger.TIMEOUT -> closeTimeout(request)
            DismissTrigger.TAP_SCRIM,
            DismissTrigger.BACK_PRESSED,
            DismissTrigger.SWIPE_DOWN -> closeNormal(request)
        }
    }

    // ---- 委托排布件：本件不自算几何 / 补偿 / 锚点比对 ----

    /** 关闭复原重算：委托 [BubbleAnchorPlacer.replay]，按留存请求原样回传复算，不读缓存。 */
    fun replayForRestore(request: BubblePlacementRequest): BubbleAnchorOutcome =
        BubbleAnchorPlacer.replay(request)

    /** 锚点复原比对：委托 [BubbleAnchorPlacer.sameAnchor]，四字段逐一相等才算一字不差。 */
    fun anchorRestored(a: BubbleAnchorRect, b: BubbleAnchorRect): Boolean =
        BubbleAnchorPlacer.sameAnchor(a, b)

    /**
     * 迟到结果丢弃判定（纯函数）：关闭后某条异步取数回执若携带的快照令牌与已关闭快照令牌
     * 相等，即为过期结果，必须丢弃、不得回写已关闭态；令牌为 null 表示上层未挂令牌，无法
     * 一一匹配时按保守口径丢弃，禁止拿无令牌回执覆盖界面。
     */
    fun isReplyStale(replyToken: String?, dismissedToken: String?): Boolean {
        if (replyToken.isNullOrBlank() || dismissedToken.isNullOrBlank()) return true
        return replyToken == dismissedToken
    }

    /**
     * 还原校验复算入口（纯函数，可重复调用；不依赖任何上次缓存结果）：
     * 先用留存请求 [BubbleAnchorPlacer.replay] 重算锚点与打开前比对，再把上层按当前排版
     * 注入的 [currentAnchor] 与打开前锚点逐维比漂移；结论三分支见 [RestoreCheck]。
     *
     * @param snapshot 打开时留存的锚点快照副本；非法锚点由 [arbitrate] 前置闸拦住。
     * @param currentAnchor 关闭后上层按当前排版测得的命中矩形；null 表示锚点已定位不到。
     */
    fun verifyRestore(
        snapshot: BubbleOpenSnapshot,
        currentAnchor: BubbleAnchorRect?,
    ): RestoreCheck {
        // 第一级：同一输入重算锚点，须与打开前逐字段一致；不一致说明快照被改写或排版基线
        // 失配，不沿用上一帧任何几何结论，落重新定位。
        val replay = replayForRestore(snapshot.request)
        val replayAnchor = replay.request.anchor
        if (!anchorRestored(replayAnchor, snapshot.openAnchor)) {
            return RestoreCheck.AnchorLost(
                reason = "重算锚点与打开前不一致：快照不可复算，须重新定位",
            )
        }

        // 第二级：当前锚点定位不到（上层排版层未给出命中矩形），无法比对漂移。
        if (currentAnchor == null) {
            return RestoreCheck.AnchorLost(reason = "关闭后当前锚点定位不到，须重新定位")
        }

        val dx = currentAnchor.x - snapshot.openAnchor.x
        val dy = currentAnchor.y - snapshot.openAnchor.y
        if (dx.isFinite().not() || dy.isFinite().not()) {
            return RestoreCheck.AnchorLost(reason = "当前锚点漂移量非有限值，须重新定位")
        }

        // 第三级：贴边容差内视为无漂移；阈值内细调滚动；超出阈值交排布件重新定位。
        if (abs(dx) <= DRIFT_ALIGN_EPSILON_DP &&
            abs(dy) <= DRIFT_ALIGN_EPSILON_DP
        ) {
            return RestoreCheck.AnchorAligned
        }
        if (abs(dx) <= DRIFT_FINE_TUNE_DP &&
            abs(dy) <= DRIFT_FINE_TUNE_DP
        ) {
            return RestoreCheck.Drifted(
                dx = dx,
                dy = dy,
                strategy = DriftStrategy.FINE_TUNE_SCROLL,
            )
        }
        return RestoreCheck.Drifted(
            dx = dx,
            dy = dy,
            strategy = DriftStrategy.REANCHOR,
        )
    }

    // ---- 七触发分支 ----

    /** 点空白 / 返回键 / 下滑：正常关闭并还原；快照留存后释放，内容可连开复用。 */
    private fun closeNormal(request: DismissRequest): DismissOutcome {
        val snapshot = request.snapshot ?: return invalid(
            request, "正常关闭缺打开快照，无法回滚补偿与还原校验",
        )
        val check = verifyRestore(snapshot, request.currentAnchor)
        val restore = restorePlanOf(snapshot)
        val reuse = reuseDecision(request, snapshot, normalClose = true)
        return DismissOutcome.Dismissed(
            trigger = request.trigger,
            kind = DismissKind.RESTORE_POSITION,
            restore = restore,
            check = check,
            reuse = reuse,
            teardown = teardownOf(request, clearContentCache = false),
            reason = normalReason(request.trigger),
        )
    }

    /** 切书 / 切章：最高优先级覆盖；旧快照全释放、内容清缓存、在途取数取消，不回滚旧位置。 */
    private fun closeBookChanged(request: DismissRequest): DismissOutcome {
        return DismissOutcome.Dismissed(
            trigger = request.trigger,
            kind = DismissKind.RELEASE_SNAPSHOT,
            restore = null,
            check = RestoreCheck.AnchorLost(reason = "切书 / 切章：旧锚点随语境失效，不回滚旧位置"),
            reuse = ReuseDecision(allow = false, reason = "切书 / 切章后旧内容语境已变，禁止连开复用"),
            teardown = teardownOf(request, clearContentCache = true),
            reason = "切书 / 切章：强制关闭并释放旧气泡 / 快照 / 内容缓存，不许残留",
        )
    }

    /** 切页 / 翻页滚动：旧锚点随页失效，快照释放；内容缓存暂留待同词重查，不回滚旧位置。 */
    private fun closePageTurned(request: DismissRequest): DismissOutcome {
        return DismissOutcome.Dismissed(
            trigger = request.trigger,
            kind = DismissKind.RELEASE_SNAPSHOT,
            restore = null,
            check = RestoreCheck.AnchorLost(reason = "翻页 / 滚动：旧锚点随页失效，须按新位置重锚"),
            reuse = ReuseDecision(allow = false, reason = "切页后旧位置已失效，连开须重新命中定位"),
            teardown = teardownOf(request, clearContentCache = false),
            reason = "翻页 / 滚动：气泡消失不留残余状态，旧快照释放",
        )
    }

    /** 内容加载失败：位置回原位，但本次作废内容、禁止复用、清掉本条缓存；在途取数取消。 */
    private fun closeLoadFailed(request: DismissRequest): DismissOutcome {
        val snapshot = request.snapshot
        val check = snapshot?.let { verifyRestore(it, request.currentAnchor) }
            ?: RestoreCheck.AnchorLost(reason = "加载失败关闭缺快照，锚点校验跳过")
        return DismissOutcome.Dismissed(
            trigger = request.trigger,
            kind = DismissKind.TEARDOWN_CONTENT,
            restore = snapshot?.let { restorePlanOf(it) },
            check = check,
            reuse = ReuseDecision(allow = false, reason = "内容加载失败：本条内容不可复用，须重查"),
            teardown = teardownOf(request, clearContentCache = true),
            reason = "内容加载失败：关闭并作废本条内容缓存，位置回原位",
        )
    }

    /** 超时：位置回原位；本次未取成的内容不可复用，缓存不清（条目本身未必坏，只判慢）。 */
    private fun closeTimeout(request: DismissRequest): DismissOutcome {
        val snapshot = request.snapshot
        val check = snapshot?.let { verifyRestore(it, request.currentAnchor) }
            ?: RestoreCheck.AnchorLost(reason = "超时关闭缺快照，锚点校验跳过")
        return DismissOutcome.Dismissed(
            trigger = request.trigger,
            kind = DismissKind.TEARDOWN_CONTENT,
            restore = snapshot?.let { restorePlanOf(it) },
            check = check,
            reuse = ReuseDecision(allow = false, reason = "超时未取成：热路径缓存不命中，下次按冷路径重查"),
            teardown = teardownOf(request, clearContentCache = false),
            reason = "超时：关闭回原位；在途取数取消，迟到结果丢弃",
        )
    }

    // ---- 分支构造 ----

    /** 还原计划：回滚向量取打开补偿量的逆向量（与首算补偿逐位抵消）；锚点快照原样带回。 */
    private fun restorePlanOf(snapshot: BubbleOpenSnapshot): RestorePlan =
        RestorePlan(
            openAnchor = snapshot.openAnchor,
            rollback = snapshot.openCompensation.inverse(),
            snapshotToken = snapshot.token,
        )

    /**
     * 复用裁决：正常关闭且快照 / 锚点身份齐备、上一份内容已就绪，才允许快速连开复用；
     * 其余触发一律禁止复用。锚点身份键为空表示上层未挂词面身份，同词判定无法收口，禁止复用。
     */
    private fun reuseDecision(
        request: DismissRequest,
        snapshot: BubbleOpenSnapshot,
        normalClose: Boolean,
    ): ReuseDecision {
        val eligible = normalClose && snapshot.anchorKey != null && request.contentReady
        return if (eligible) {
            ReuseDecision(allow = true, reason = "同词快速连开：上一份内容就绪且锚点身份留存，走热路径复用")
        } else {
            ReuseDecision(allow = false, reason = "不满足同词复用条件：锚点身份缺失或内容未就绪")
        }
    }

    /**
     * 收束动作集：在途取数取消；关闭后迟到结果一律丢弃；是否清内容缓存按触发分支给定。
     * 快照留存口径：还原分支回滚后释放；释放分支直接释放。
     */
    private fun teardownOf(
        request: DismissRequest,
        clearContentCache: Boolean,
    ): TeardownPlan =
        TeardownPlan(
            cancelInFlight = request.asyncInFlight,
            clearContentCache = clearContentCache,
            dropLateReply = true,
            snapshotRetention = AnchorRetention.RELEASED,
        )

    /** 正常关闭触发的留痕理由；返回键吞并返回栈的语义归 [BubbleSheetStint]，本件不重复判定。 */
    private fun normalReason(trigger: DismissTrigger): String = when (trigger) {
        DismissTrigger.TAP_SCRIM -> "点空白：关闭并回滚让位补偿，锚点复算校验"
        DismissTrigger.BACK_PRESSED -> "返回键：关闭并回滚让位补偿，锚点复算校验"
        DismissTrigger.SWIPE_DOWN -> "下滑手势：关闭并回滚让位补偿，锚点复算校验"
        else -> "正常关闭：位置回原位"
    }

    /** 非法输入：落封闭 Invalid 分支，关闭态、快照释放、无还原动作，原因留痕。 */
    private fun invalid(request: DismissRequest, reason: String): DismissOutcome.Invalid =
        DismissOutcome.Invalid(
            trigger = request.trigger,
            kind = DismissKind.RELEASE_SNAPSHOT,
            restore = null,
            check = RestoreCheck.AnchorLost(reason = reason),
            reuse = ReuseDecision(allow = false, reason = "非法输入：禁止复用"),
            teardown = teardownOf(request, clearContentCache = false),
            reason = reason,
        )
}

// ---- 触发来源 ----

/**
 * 七种关闭触发；封闭集合，上层手势 / 返回栈 / 阅读层只允许翻译成本枚举。
 * 前三类为位置未失效的正常关闭；后四类分别是页 / 书失效、内容作废两条收尾路径。
 */
enum class DismissTrigger {

    /** 点空白：点遮罩 / 原文空白处关闭。锚点：切片-02:21「点空白 → 气泡消失」。 */
    TAP_SCRIM,

    /** 系统返回键；是否吞并返回栈归 [BubbleSheetStint] 判定，本件只收关闭收尾。 */
    BACK_PRESSED,

    /** 下滑手势：跟手下拉关闭。 */
    SWIPE_DOWN,

    /** 切页 / 翻页滚动：旧锚点随页失效。锚点：切片-02:21「滚动、翻页 → 气泡消失」。 */
    PAGE_TURNED,

    /** 切书 / 切章：语境整体失效，最高优先级覆盖。 */
    BOOK_CHANGED,

    /** 超时：等待取数超过预算；时刻由入参时间戳留痕，本件不读时钟。 */
    TIMEOUT,

    /** 内容加载失败：本次取数未落出可用内容。 */
    CONTENT_LOAD_FAILED,
}

/** 关闭类型四档：位置还原 / 快照释放 / 内容作废 / 非法输入。 */
enum class DismissKind {

    /** 正常关闭并回滚让位补偿：原文位置未失效，按快照复算校验。 */
    RESTORE_POSITION,

    /** 关闭并释放旧快照：页 / 书已切换，旧位置失效，不回滚到旧位置。 */
    RELEASE_SNAPSHOT,

    /** 关闭并作废本次内容：超时 / 加载失败，位置回原位但内容不可复用。 */
    TEARDOWN_CONTENT,

    /** 非法输入：装配矛盾 / 锚点非有限值等封闭 Invalid 分支，不贴任何合法收尾语义标签。 */
    INVALID,
}

// ---- 输入快照 ----

/**
 * 打开时锚点快照副本（不可变纯数据；由上层在开泡瞬间从排布件结论逐字段拷贝，关闭时原样回传）。
 *
 * @param request 留存的排布请求快照；关闭 [BubbleAnchorPlacer.replay] 复算只认这份输入。
 * @param openAnchor 打开时命中原文矩形（副本，不用排布件结论矩形）。
 * @param openCompensation 打开时排布件给出的让位补偿量；关闭回滚取其 [ScrollCompensation.inverse]。
 * @param anchorKey 命中词锚点身份键；用于同词连开复用判定，缺省 null 时禁止复用。
 * @param token 快照令牌；与异步回执携带令牌比对，判定迟到结果是否过期。空白视同未挂令牌。
 */
data class BubbleOpenSnapshot(
    val request: BubblePlacementRequest,
    val openAnchor: BubbleAnchorRect,
    val openCompensation: ScrollCompensation,
    val anchorKey: AnchorKey?,
    val token: String,
)

/**
 * 关闭请求快照（不可变纯数据；同输入两次裁决逐字段相等）。
 *
 * @param snapshot 打开时锚点快照副本；正常关闭 / 内容作废分支缺快照落 Invalid 或跳过校验。
 * @param trigger 本次关闭触发来源（七值之一）。
 * @param current 当前气泡三态；与快照矛盾时落 Invalid。
 * @param currentAnchor 关闭后上层按当前排版测得的命中矩形；null 表示锚点定位不到。
 * @param currentScroll 当前滚动位置标识；只留痕回源，本件不据它改写几何结论。
 * @param asyncInFlight 是否有进行中的异步取数；true 时关闭须取消请求并丢弃迟到结果。
 * @param contentReady 上一份内容是否已就绪可上屏；复用 eligibility 的必要条件之一。
 * @param dismissAtEpochMs 关闭时刻时间戳（毫秒，入参留痕）；本件不自己取时钟，超时判定归上层。
 */
data class DismissRequest(
    val snapshot: BubbleOpenSnapshot?,
    val trigger: DismissTrigger,
    val current: SheetState,
    val currentAnchor: BubbleAnchorRect?,
    val currentScroll: ScrollCompensation?,
    val asyncInFlight: Boolean,
    val contentReady: Boolean = true,
    val dismissAtEpochMs: Long? = null,
)

// ---- 还原计划 / 校验 / 复用 / 收束 ----

/**
 * 还原计划（不可变纯数据）。
 *
 * @param openAnchor 需要还原到的打开前命中矩形；上层复算 / 定位以此为准。
 * @param rollback 滚动补偿回滚向量：首算补偿的逆向量，与打开时让位量逐位抵消。
 * @param snapshotToken 被还原快照的令牌；还原完成后上层凭此释放留存。
 */
data class RestorePlan(
    val openAnchor: BubbleAnchorRect,
    val rollback: ScrollCompensation,
    val snapshotToken: String,
)

/** 漂移降级两级策略：细调滚动 vs 重新定位。 */
enum class DriftStrategy {

    /** 微调滚动：漂移在阈值内，按漂移量微调纵向 / 横向滚动补偿归位，不重排气泡。 */
    FINE_TUNE_SCROLL,

    /** 重新定位：漂移超阈值或锚点丢失，交 [BubbleAnchorPlacer] 按当前视口重新排布。 */
    REANCHOR,
}

/**
 * 还原校验结论（sealed 三分支；全部由留存输入当场重算，不沿用上一帧缓存结论）。
 *
 *  - [AnchorAligned]：重算锚点与打开前一致，当前锚点无漂移；
 *  - [Drifted]：存在漂移，带漂移量与降级策略；
 *  - [AnchorLost]：锚点定位不到 / 重算不一致，必须重新定位。
 */
sealed class RestoreCheck {

    /** 锚点一字不差：复算一致且当前锚点贴边容差内无漂移。 */
    object AnchorAligned : RestoreCheck()

    /**
     * 锚点有漂移。
     *
     * @param dx 水平漂移量（dp，当前锚点减打开前锚点）。
     * @param dy 纵向漂移量（dp）。
     * @param strategy 降级策略：细调滚动或重新定位。
     */
    data class Drifted(
        val dx: Float,
        val dy: Float,
        val strategy: DriftStrategy,
    ) : RestoreCheck()

    /**
     * 锚点丢失 / 不可复算。
     *
     * @param reason 定位 / 复算失败说明；非空，可回源是哪一级校验没过。
     */
    data class AnchorLost(val reason: String) : RestoreCheck()
}

/**
 * 快速连开复用裁决（不可变纯数据）。
 *
 * @param allow 是否允许复用上一份内容走热路径；false 时下次开泡须重新取数。
 * @param reason 复用 / 禁止复用依据留痕。
 */
data class ReuseDecision(
    val allow: Boolean,
    val reason: String,
)

/**
 * 关闭收束动作集（不可变纯数据；本件只出动作标记，不直接取消请求 / 清缓存）。
 *
 * @param cancelInFlight 是否取消进行中的异步取数；在途回执不再回写界面。
 * @param clearContentCache 是否清掉本条内容缓存；切书 / 加载失败为 true，其余为 false。
 * @param dropLateReply 关闭后迟到结果是否一律丢弃；任何关闭结论恒为 true。
 * @param snapshotRetention 旧锚点快照留存口径；关闭收束后一律释放，不复用旧快照几何。
 */
data class TeardownPlan(
    val cancelInFlight: Boolean,
    val clearContentCache: Boolean,
    val dropLateReply: Boolean,
    val snapshotRetention: AnchorRetention,
)

// ---- 密封结论 ----

/**
 * 关闭收尾密封结论（sealed 两分支；调用方按态分支，不允许把任一结论读成 `null` 兜底）。
 *
 * 绘制、取消请求的真实执行、缓存清理落库不在本件，归后置接线层。
 */
sealed class DismissOutcome {

    /** 产生本结论的关闭触发。 */
    abstract val trigger: DismissTrigger

    /** 关闭类型四档。 */
    abstract val kind: DismissKind

    /** 还原计划；null 表示不回滚到旧位置（快照释放分支）。 */
    abstract val restore: RestorePlan?

    /** 还原校验结论；释放分支为 [RestoreCheck.AnchorLost]。 */
    abstract val check: RestoreCheck

    /** 快速连开复用裁决。 */
    abstract val reuse: ReuseDecision

    /** 收束动作集：取消在途请求 / 清缓存 / 丢弃迟到结果 / 快照留存口径。 */
    abstract val teardown: TeardownPlan

    /** 裁决依据留痕；非空，可回源是哪条规则收口。 */
    abstract val reason: String

    /** 关闭收束结论：七触发之一的正常裁决结果。 */
    data class Dismissed(
        override val trigger: DismissTrigger,
        override val kind: DismissKind,
        override val restore: RestorePlan?,
        override val check: RestoreCheck,
        override val reuse: ReuseDecision,
        override val teardown: TeardownPlan,
        override val reason: String,
    ) : DismissOutcome()

    /** 非法输入：不补默认结论，无还原计划、禁止复用、快照释放，原因留痕。 */
    data class Invalid(
        override val trigger: DismissTrigger,
        override val kind: DismissKind,
        override val restore: RestorePlan?,
        override val check: RestoreCheck,
        override val reuse: ReuseDecision,
        override val teardown: TeardownPlan,
        override val reason: String,
    ) : DismissOutcome() {

        /** 非法输入恒落 [DismissKind.INVALID]，不借用合法收尾档位语义。 */
        override val kind: DismissKind = DismissKind.INVALID
    }
}
