package io.legado.app.core.bubble

/**
 * 气泡协议闭环编排内核（B-S8 总装件）。
 *
 * 〔闭环回源〕切片-02:21 统一入口 `BubbleResolver.resolve(paragraph, pos, anchor)`：
 * 类型判定（人物 / 地名 / 纪年 / 典故 / 名物）→ 消歧走 [ContextAnchorResolver] 唯一入口 →
 * 组装 [BubbleContent] → 派发动作。本件把既有四件纯内核按闭环次序编起来：
 *  [BubbleProviderChain] 优先级与兜底裁决 → [BubbleTypeClassifier] 类型 / 长度闸 →
 *  [ContextAnchorResolver] 同名消歧 → [BubbleContentAssembler] 装配 →
 *  [BubbleActionDispatcher] 派发。
 *
 * 〔三类必带出口〕
 *  - 无命中：六级皆空 / 消歧无候选 / 事实整包缺失 → [KernelOutcome.Missing]；
 *  - 歧义多命中：消歧有弱信号但领先不足，或语境不足待二次确认 → [KernelOutcome.Ambiguous]；
 *  - 超长词条：词长超出家族上限 → [KernelOutcome.Overlong]；
 *  另有链上既有出口：输入非法 [KernelOutcome.Rejected]、信号全被闸淘汰 [KernelOutcome.DataInsufficient]。
 *
 * 〔冻结纪律〕本件不另造消歧：同名判断只调 [ContextAnchorResolver.resolve]；不改写
 *  `app/help/bubble/BubbleResolver.resolve` 签名，不复制冻结 `Action` 五子类；名物第五动作
 *  经 [ArtifactDispatch] 载体带出。纯 JVM：不引 Android / ui / 网络 / 时钟 / 随机。
 */
object BubbleResolveKernel {

    /** 须走上同名消歧的家族；名物 / 多字词 / 单字直命中，不进消歧入口。 */
    private val DISAMBIGUATED_FAMILIES: Set<BubbleFamily> = setOf(
        BubbleFamily.PERSON, BubbleFamily.PLACE, BubbleFamily.ERA, BubbleFamily.ALLUSION,
    )

    /**
     * 闭环入口。
     *
     * @param request 点击段 + 点位 + 锚 + 各路注入命中 / 候选 / 事实包；见 [BubbleResolveRequest]。
     * @return 六态之一；任一态都带非空理由或留痕，禁 `null`、禁静默降级、禁抛异常穿透。
     */
    fun resolve(request: BubbleResolveRequest): KernelOutcome {
        // 第一棒：六级优先级链与兜底裁决（位置覆盖 / 字段完整 / 置信档 / 人名印证 / 地名年代锚）。
        val chain = BubbleProviderChain.resolve(
            paragraph = request.paragraph,
            pos = request.pos,
            anchor = request.anchor,
            hits = request.hits,
            visited = request.visited,
        )

        return when (chain) {
            is ChainOutcome.Rejected -> KernelOutcome.Rejected(
                reason = chain.reason,
                pos = chain.pos,
                paragraphLength = chain.paragraphLength,
            )

            is ChainOutcome.Missing -> KernelOutcome.Missing(
                reason = chain.reason,
                actions = chain.actions,
            )

            is ChainOutcome.DataInsufficient -> KernelOutcome.DataInsufficient(
                reason = chain.reason,
                rejected = chain.rejected,
                anchorMissing = chain.anchorMissing,
                actions = chain.actions,
            )

            is ChainOutcome.Resolved -> resolveSelected(request, chain)
        }
    }

    // ---- 内部实现 ----

    /** 链已选中唯一可受理命中：类型判定 → 消歧 → 装配 → 派发。 */
    private fun resolveSelected(request: BubbleResolveRequest, chain: ChainOutcome.Resolved): KernelOutcome {
        val hit = chain.selected

        // 第二棒：类型判定 + 词条长度闸。
        val evidence = TypeEvidence(
            slot = hit.slot,
            underlined = hit.underlined,
            eraShape = request.eraShape,
            ganzhi = request.ganzhi,
            phase = request.phase,
            artifactCategory = request.artifactCategory,
        )
        val typedOutcome = BubbleTypeClassifier.classify(hit.token, evidence)

        return when (typedOutcome) {
            is ClassifyOutcome.Invalid -> KernelOutcome.Rejected(
                reason = typedOutcome.reason,
                pos = request.pos,
                paragraphLength = request.paragraph.length,
            )

            is ClassifyOutcome.Overlong -> KernelOutcome.Overlong(
                token = typedOutcome.token,
                length = typedOutcome.length,
                maxLength = typedOutcome.maxLength,
                family = typedOutcome.family,
            )

            is ClassifyOutcome.Typed -> proceedDisambiguation(request, chain, hit, typedOutcome)
        }
    }

    /** 第三棒：按家族决定是否进唯一消歧入口；结论回装配与出口。 */
    private fun proceedDisambiguation(
        request: BubbleResolveRequest,
        chain: ChainOutcome.Resolved,
        hit: ProviderHit,
        typed: ClassifyOutcome.Typed,
    ): KernelOutcome {
        val verdict = if (typed.family in DISAMBIGUATED_FAMILIES) {
            val book = BookAnchor(
                bookTitle = request.anchor.bookTitle,
                dynasty = request.dynasty,
                anchorYear = request.anchorYear,
                genre = request.genre,
                eraLabels = request.anchor.eraCandidates,
            )
            ContextAnchorResolver.resolve(
                token = hit.token,
                underlined = hit.underlined,
                book = book,
                window = request.window,
                roster = request.roster,
                candidates = request.disambiguation,
            )
        } else {
            null
        }

        // 消歧无候选：无命中出口，不硬出对象。
        if (verdict is AnchorVerdict.NoCandidate) {
            return KernelOutcome.Missing(
                reason = verdict.reason,
                actions = defaultMissingActions(hit.slot == Slot.CHAR),
            )
        }
        if (verdict is AnchorVerdict.Invalid) {
            return KernelOutcome.Rejected(
                reason = verdict.reason,
                pos = request.pos,
                paragraphLength = request.paragraph.length,
            )
        }

        // 第四 / 五棒：派发 + 装配。
        val dispatch = BubbleActionDispatcher.dispatch(typed.family, request.packet ?: emptyPacket(hit))
        val content = BubbleContentAssembler.assemble(
            typed = typed,
            hit = hit,
            packet = request.packet,
            actions = dispatch.actions,
            verdict = verdict,
        )

        val trace = KernelTrace(
            slot = hit.slot,
            family = typed.family,
            verdictBranch = verdict?.let { verdictBranchName(it) },
            prefetch = chain.prefetch,
        )

        // 歧义多命中出口：排序并列或语境不足待确认；气泡仍可上屏，候选交一键切换。
        return when (verdict) {
            is AnchorVerdict.Ranked -> KernelOutcome.Ambiguous(
                content = content,
                candidates = chain.candidates,
                ordered = verdict.ordered,
                reason = "同名 / 多义候选并列，领先不足，交用户一键切换",
                trace = trace,
            )

            is AnchorVerdict.NeedConfirmation -> KernelOutcome.Ambiguous(
                content = content,
                candidates = chain.candidates,
                ordered = verdict.candidates,
                reason = verdict.reason,
                trace = trace,
            )

            else -> KernelOutcome.Resolved(
                content = content,
                actions = dispatch.actions,
                artifact = dispatch.artifact,
                prefetch = chain.prefetch,
                trace = trace,
            )
        }
    }

    /** 事实包缺省时按词面造空包，保证动作主键回退口径一致；不补任何假释义。 */
    private fun emptyPacket(hit: ProviderHit): BubbleFactPacket = BubbleFactPacket(token = hit.token)

    /** 消歧裁决分支名留痕；只记分支裸名，不复制打分细节。 */
    private fun verdictBranchName(verdict: AnchorVerdict): String = when (verdict) {
        is AnchorVerdict.Unique -> "Unique"
        is AnchorVerdict.Ranked -> "Ranked"
        is AnchorVerdict.NeedConfirmation -> "NeedConfirmation"
        is AnchorVerdict.NoCandidate -> "NoCandidate"
        is AnchorVerdict.Invalid -> "Invalid"
    }

    /** Missing 兜底动作集：与链上默认口径一致（查网络 / 加入生字本；单字弱信号附仅显示字义）。 */
    private fun defaultMissingActions(hasCharSignal: Boolean): List<MissingAction> {
        val actions = mutableListOf(MissingAction.WEB_SEARCH, MissingAction.ADD_NOTEBOOK)
        if (hasCharSignal) actions += MissingAction.SHOW_SENSE_ONLY
        return actions
    }
}

/**
 * 闭环请求快照（不可变纯数据；上层把各路 Provider / 档案 / 锚点查得的结果注入，内核不查库）。
 *
 * @param paragraph 被点击段落正文。
 * @param pos 点击字符偏移（含）。
 * @param anchor 当前书 / 章 / 年代候选锚；缺年代锚时地名槽不可受理。
 * @param window 命中位置上下文窄窗（前文 / 后文）；供共现核对。
 * @param roster 本章可辨实体名册；供共现核对。
 * @param hits 各路 Provider 注入的命中结果；空列表表示六级全空。
 * @param disambiguation 消歧候选实体清单；人名 / 地名 / 纪年 / 典故四路注入，其余家族忽略。
 * @param packet 注入事实包；null 表示无结构化事实，装配落缺失态。
 * @param artifactCategory 名物类目 wire 名；非空判定名物家族。
 * @param anchorYear 本章锚定公元年（公元前负）；缺项 null，消歧不计年代相合笔。
 * @param dynasty 本书朝代标签；缺项 null。
 * @param genre 体裁标签；缺项 null。
 * @param visited 同一位置 / 词是否已点按过；决定首访预取 / 热路径缓存判定。
 */
data class BubbleResolveRequest(
    val paragraph: String,
    val pos: Int,
    val anchor: BubbleAnchor,
    val window: ContextWindow = ContextWindow("", ""),
    val roster: List<String> = emptyList(),
    val hits: List<ProviderHit> = emptyList(),
    val disambiguation: List<AnchorEntity> = emptyList(),
    val packet: BubbleFactPacket? = null,
    val artifactCategory: String? = null,
    val eraShape: Boolean = false,
    val ganzhi: Boolean = false,
    val phase: Boolean = false,
    val anchorYear: Int? = null,
    val dynasty: String? = null,
    val genre: String? = null,
    val visited: Boolean = false,
)

/**
 * 闭环留痕：走过的槽位 / 家族 / 消歧分支 / 预取判定，供上层回源「这一气泡是哪棒出的」。
 *
 * @param slot 链选中槽位；无命中态为 null。
 * @param family 判定家族；未到类型棒为 null。
 * @param verdictBranch 消歧裁决分支裸名；未走消歧为 null。
 * @param prefetch 首访预取 / 热路径缓存判定；未到链选中棒为 null。
 */
data class KernelTrace(
    val slot: Slot?,
    val family: BubbleFamily?,
    val verdictBranch: String?,
    val prefetch: BubblePrefetch?,
)

/**
 * 闭环密封结论（sealed 六分支；调用方按态分支，不允许把任一态读成 `null` 兜底）。
 *
 * 视觉排布、半屏 sheet、缓存与真实跳转不在本件，归后置 app 接线层。
 */
sealed class KernelOutcome {

    /**
     * 命中态：类型可受理、消歧唯一或直命中，气泡内容与动作齐备。
     *
     * @param content 装配好的气泡内容。
     * @param actions 四子类动作清单。
     * @param artifact 名物动作载体；非名物为 null。
     * @param prefetch 预取判定。
     * @param trace 闭环留痕。
     */
    data class Resolved(
        val content: BubbleContent,
        val actions: List<BubbleAction>,
        val artifact: ArtifactDispatch?,
        val prefetch: BubblePrefetch,
        val trace: KernelTrace,
    ) : KernelOutcome()

    /**
     * 歧义多命中出口：消歧并列领先不足，或语境不足待二次确认；候选清单供一键切换。
     *
     * @param content 可上屏气泡（候选已回填）。
     * @param candidates 链上多义 / 并列候选写法。
     * @param ordered 消歧排序后的候选实体（含打分留痕）。
     * @param reason 歧义 / 待确认依据留痕。
     * @param trace 闭环留痕。
     */
    data class Ambiguous(
        val content: BubbleContent,
        val candidates: List<AmbiguousCandidate>,
        val ordered: List<ScoredEntity>,
        val reason: String,
        val trace: KernelTrace,
    ) : KernelOutcome()

    /**
     * 无命中出口：六级皆空 / 消歧无候选 / 事实整包缺失；必带兜底动作集。
     *
     * @param reason 未命中定位说明；非空。
     * @param actions 兜底动作集（查网络 / 加入生字本 / 仅显示字义）。
     */
    data class Missing(
        val reason: String,
        val actions: List<MissingAction>,
    ) : KernelOutcome()

    /**
     * 超长词条出口：词长超出家族上限；不在内核截断，交上层回退更短词窗或单字槽。
     *
     * @param token 超长短语面。
     * @param length 实际字数。
     * @param maxLength 家族上限字数。
     * @param family 判定家族。
     */
    data class Overlong(
        val token: String,
        val length: Int,
        val maxLength: Int,
        val family: BubbleFamily,
    ) : KernelOutcome()

    /**
     * 不可受理态：输入非法（空段 / 越界 / 标点位 / 词面空白）；不补默认字词结论。
     *
     * @param reason 非法定位说明；非空。
     * @param pos 被点偏移。
     * @param paragraphLength 段落实际长度。
     */
    data class Rejected(
        val reason: String,
        val pos: Int,
        val paragraphLength: Int,
    ) : KernelOutcome()

    /**
     * 数据不足态：有命中信号但全部未过准入闸；不硬出字词，留痕交上层补数据后重查。
     *
     * @param reason 不足原因；非空。
     * @param rejected 逐条淘汰留痕。
     * @param anchorMissing 是否因年代锚缺失导致地名槽不可受理。
     * @param actions 兜底动作集。
     */
    data class DataInsufficient(
        val reason: String,
        val rejected: List<RejectedCandidate>,
        val anchorMissing: Boolean,
        val actions: List<MissingAction>,
    ) : KernelOutcome()
}
