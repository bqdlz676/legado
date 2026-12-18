package io.legado.app.help.bubble

import io.legado.app.constant.AppLog
import io.legado.app.help.allusion.AllusionAnchorProvider
import io.legado.app.help.artifact.provider.RegistryEntityProvider
import io.legado.app.help.chrono.Chronology
import io.legado.app.help.chrono.ContextAnchor
import io.legado.app.help.dict.ChineseDict
import android.content.Context
import java.util.LinkedHashMap
import kotlinx.coroutines.CancellationException

/**
 * 气泡系统唯一解析入口（规格切片-02 §2「识别优先级」）。
 *
 * 优先级链（顺序不可调；同位置多命中取更高优先级；同优先级取更长词）。
 * 槽位与优先级数值的唯一常量表见 [BubbleSlot]；本段只述各槽语义：
 *  1. 纪年 / 干支 / 朔望 —— [date]，正则先扫，最快；
 *  2. 典故 —— [allusion]，2~4 字，已下划线优先；
 *  3. 人名 —— [person]，档案 / 别名印证，同名按锚点消歧；
 *  3a. 同场人物 —— [CoPresenceProvider]（W06）：先定身份再答同场；在场名册是当场事实源，
 *      信息确定性在三件新槽位中最高；
 *  3b. 首末次出场 —— [AppearIndexProvider]（W06）：取自整本出场表的历史共现记录，
 *      确定性次于当场名册；
 *  4. 地名 —— [place]，按 [ContextAnchor] 年代选层；
 *  4a. 国学宇宙观词条 —— [cosmo]，节气 / 月令 / 干支 / 星宿 / 五行多字词白名单整词命中，
 *      出「观」入口走道相路由；单字不高亮（切片-27 缺口 27-8）；
 *  5. 名物 —— [artifact]，D16 通用 EntityProvider 承接的草木 / 鸟兽 / 药名 / 器物 / 建筑 /
 *     天文 / 饮食 / 服饰 / 山川等专名；人物 / 地名 / 典故不在此槽重复查询；
 *  6. 多字词 —— [word]，2~5 字，长词优先；
 *     B35：5 与 6 为邻接仲裁对，两侧候选一并取回后由 [SlotArbitrator] 单源裁决
 *     （长词优先；等长保持名物领域优先），不再由 artifact 前置位次 first-hit 直接截胡；
 *  6a. 常见词前缀 / 指称回指 —— [CommonPrefixProvider]（W07）：依赖历史词条池与指称措辞
 *      匹配，回指对象可能歧义，确定性在三件新槽位中最低；
 *  7. 单字 —— [char]，字义 + 说文 + 用例；
 *  8. Missing —— [missing] 兜底，允许联网检索 / 加入生字本。
 *
 * 性能（规格 §5 / 切片-08）：冷启动首触气泡 ≤ 300ms（含加载），热路径 ≤ 80ms。
 * 命中结果按「段落 + 位置 + 锚点年」进 LRU 缓存；Provider 内部只走索引 / 二分查表，
 * 不整表线性扫。任何一路异常都被兜住，最终至少返回一张 Missing 气泡，不留空白态、不崩溃。
 *
 * @param date     纪年 / 干支 / 朔望 Provider
 * @param allusion 典故 Provider
 * @param person   人名 Provider
 * @param place    地名 Provider
 * @param cosmo    国学宇宙观词条 Provider（节气 / 月令 / 干支 / 星宿 / 五行；默认 [CosmoProvider]）
 * @param artifact D16 名物适配 Provider（通用 EntityProvider 泛化入口；默认接内存种子的 RegistryEntityProvider，
 *                  仍可注入空实现 / 桩件做兜底与编排验收）
 * @param word     多字词 Provider
 * @param char     单字 Provider
 * @param missing  兜底 Provider
 * @param cacheSize 热路径缓存条数（够一章反复点按）
 */
class BubbleResolverImpl(
    private val date: BubbleProvider,
    private val allusion: BubbleProvider,
    private val person: BubbleProvider,
    private val place: BubbleProvider,
    private val word: BubbleProvider,
    private val char: BubbleProvider,
    private val missing: BubbleProvider,
    private val cosmo: BubbleProvider = CosmoProvider,
    private val artifact: BubbleProvider = ArtifactBubbleProvider(RegistryEntityProvider()),
    private val cacheSize: Int = 64,
) {

    private val cache = object : LinkedHashMap<String, BubbleContent>(cacheSize, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, BubbleContent>?): Boolean =
            size > cacheSize
    }

    /**
     * 点击段落 [paragraph] 的第 [pos] 个字，按优先级产出气泡。
     * [anchor] 为当前书 / 章 / 候选年代锚点，供同名消歧与按年代选层。
     * 冻结签名返回可空；实现侧永不返回 null——全空时由 Missing 兜出一张气泡。
     */
    fun resolve(paragraph: String, pos: Int, anchor: ContextAnchor = ContextAnchor): BubbleContent? {
        if (paragraph.isEmpty()) return missing("", anchor)

        val safePos = pos.takeIf { it in paragraph.indices } ?: paragraph.indices.lastOrNull() ?: -1
        val tokenFallback = paragraph.getOrNull(safePos)?.toString().orEmpty()

        val key = cacheKey(paragraph, safePos, anchor)
        synchronized(cache) { cache[key]?.let { return it } }

        val result = try {
            dispatch(paragraph, safePos, anchor)
        } catch (e: CancellationException) {
            // 协程取消必须原样上抛：吞掉会让后台取消失效，旧结果回填到已取消 / 已销毁页面。
            throw e
        } catch (e: Throwable) {
            // 其余异常按既有口径兜成 Missing 气泡；记一条日志便于回溯坏数据，正常路径不刷日志。
            AppLog.put("气泡解析失败：${e.localizedMessage}", e)
            null
        } ?: missing(tokenFallback, anchor)

        synchronized(cache) { cache[key] = result }
        return result
    }

    /** 非段落场景（搜索栏 / 生字本回看 / 候选切换）按整词走 Provider 查询链；全空返回 null。 */
    fun queryToken(token: String, anchor: ContextAnchor = ContextAnchor): BubbleContent? {
        val clean = BubbleSupport.cleanToken(token)
        if (clean.isEmpty()) return null
        safe { date.query(clean, anchor) }?.let { return it }
        safe { allusion.query(clean, anchor) }?.let { return it }
        safe { person.query(clean, anchor) }?.let { return it }
        safe { place.query(clean, anchor) }?.let { return it }
        // 4a. 国学宇宙观词条（节气 / 月令 / 干支 / 星宿 / 五行整词；单字不命中）
        safe { cosmo.query(clean, anchor) }?.let { return it }
        // B35：名物槽与多字词槽候选一并取回，交唯一仲裁器 [SlotArbitrator] 按长词优先裁决，
        // 不再由前置位次 first-hit 直接截胡；同整词等长时仍保持名物领域优先。
        val artifactHit = safe { artifact.query(clean, anchor) }
        val wordHit = safe { word.query(clean, anchor) }
        return SlotArbitrator.chooseArtifactOrWord(artifactHit, wordHit)
            ?: safe { char.query(clean, anchor) }
    }

    /** 清空热路径缓存（翻章 / 换书 / 锚点变更时调用）。 */
    fun clearCache() {
        synchronized(cache) { cache.clear() }
    }

    // ---------- 内部 ----------

    private fun dispatch(paragraph: String, pos: Int, anchor: ContextAnchor): BubbleContent? {
        if (pos < 0) return null
        safe { date.hitAt(paragraph, pos, anchor) }?.let { return it }
        safe { allusion.matchAllusion(paragraph, pos, anchor) }?.let { return it }
        safe { person.hitAt(paragraph, pos, anchor) }?.let { return it }
        safe { place.hitAt(paragraph, pos, anchor) }?.let { return it }
        // 4a. 国学宇宙观词条（节气 / 月令 / 干支 / 星宿 / 五行整词；单字不命中）
        safe { cosmo.hitAt(paragraph, pos, anchor) }?.let { return it }
        // B35：名物槽与多字词槽候选一并取回，交唯一仲裁器 [SlotArbitrator] 按长词优先裁决；
        // 两槽不再各自 first-hit 直接 return，避免名物短词截胡更长的普通多字词。
        val artifactHit = safe { artifact.hitAt(paragraph, pos, anchor) }
        val wordHit = safe { word.matchWord(paragraph, pos, anchor) }
        SlotArbitrator.chooseArtifactOrWord(artifactHit, wordHit)?.let { return it }
        safe { char.hitAt(paragraph, pos, anchor) }?.let { return it }
        return null
    }

    private fun missing(token: String, anchor: ContextAnchor): BubbleContent =
        missing.query(token, anchor) ?: BubbleContent(
            kind = BubbleKind.MISSING,
            token = token.ifBlank { "此处" },
            phonetic = null,
            headline = token.ifBlank { "此处" },
            body = "本地字词典未收录，可联网检索，或先收入生字本待日后复查。",
            detail = "未命中任何字典 / 人物 / 地名 / 纪年条目；此处不强行释义。",
            actions = emptyList(),
            candidates = emptyList(),
            source = "本地词库未命中",
            allowWebSearch = true,
            allowNotebook = true,
        )

    /**
     * 单槽位查询兜底：[CancellationException] 原样上抛保证协程取消失效不被掩盖；
     * 其余异常记日志后回 null 交下一个优先级槽，不抛进 Resolver、不中断整条优先级链。
     */
    private inline fun safe(block: () -> BubbleContent?): BubbleContent? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.put("气泡槽位查询失败：${e.localizedMessage}", e)
            null
        }

    private fun cacheKey(paragraph: String, pos: Int, anchor: ContextAnchor): String =
        "${paragraph.hashCode()}:${paragraph.length}:$pos:${anchor.getYear()}:${anchor.state}"

    /**
     * 装配注册链（W06b）：槽位 + 优先级元数据，由 [BubbleProviderRegistry] 纯装配产出。
     * 本链只承载注册与优先级编排信息；首命中调度仍走 [dispatch] 的既有骨架次序，
     * 新槽位的首命中调用衔接与指称通道词条池注入留待后续接线单（见交付报告未验证项）。
     */
    internal val registeredChain: List<BubbleRegistration> =
        BubbleProviderRegistry.assemble(BubbleProviderRegistry.defaultRegistrations())
}

// ---------- W06b 注册与优先级链（纯装配，不触达 Provider 内部状态） ----------

/**
 * 气泡 Provider 槽位与优先级常量表。
 *
 * 数值越小越先被调度；全部优先级集中本表定义，链上任何位置禁止散落魔法数。
 * 排序依据 = 信息确定性从高到低（切片-02 §2 识别优先级；W06/W07 三件新增槽位口径）：
 *  - 既有骨架：纪年（正则最快、形状确定）→ 典故（词表命中）→ 人名（档案 + 别名印证）→
 *    地名（按年代选层）→ 名物 / 多字词（B35 仲裁器并列裁决）→ 单字 → Missing 兜底；
 *  - [CO_PRESENCE] 同场人物：在场名册是当下场景事实源，再经人物档案印证，确定性最高，
 *    紧接人名槽之后（先定身份再答同场）；
 *  - [APPEAR_INDEX] 首末次出场：取自整本出场表的历史共现记录，确定性次于当场名册；
 *  - [COMMON_PREFIX] 常见词前缀：依赖历史词条池与指称措辞匹配，回指对象可能歧义，
 *    确定性最低，排在普通多字词之后、单字之前。
 * 三件相对次序（W06b 冻结）：同场人物 > 首末次出场 > 常见词前缀。
 */
internal enum class BubbleSlot(val priority: Int, val description: String) {
    DATE(10, "纪年 / 干支 / 朔望"),
    ALLUSION(20, "典故"),
    PERSON(30, "人名"),
    CO_PRESENCE(35, "同场人物（W06）"),
    APPEAR_INDEX(40, "首末次出场（W06）"),
    PLACE(50, "地名"),
    COSMO(55, "国学宇宙观词条（节气 / 月令 / 干支 / 星宿 / 五行）"),
    ARTIFACT(60, "名物"),
    WORD(70, "多字词"),
    COMMON_PREFIX(75, "常见词前缀 / 指称回指（W07）"),
    CHAR(80, "单字"),
    MISSING(90, "Missing 兜底"),
}

/**
 * 一条注册记录：[slot] 定位槽位与优先级，[provider] 为装配实例。
 *
 * [provider] 类型放宽为 [Any]：W07 的 [CommonPrefixProvider] 走独立指称通道、未实现
 * [BubbleProvider] 接口；其余槽位实例均为 [BubbleProvider]。注册表只做引用登记，
 * 不向下调用，故不区分两条通道。
 */
internal data class BubbleRegistration(
    val slot: BubbleSlot,
    val provider: Any?,
)

/**
 * Provider 注册表与链装配（W06b）。
 *
 * 全部函数纯输入输出：不读 Provider 内部状态、不持 Context，宿主 JVM 单测可直接验收。
 * 生产装配只走 [defaultRegistrations] + [assemble]；优先级比较收口在 [compareSlots]。
 */
internal object BubbleProviderRegistry {

    /**
     * 默认装配全量注册：既有骨架 + W06 同场 / 首末出场 + W07 指称前缀。
     * 返回序是登记序；实际调度序以 [assemble] 按 [BubbleSlot.priority] 常量表重排为准。
     */
    fun defaultRegistrations(): List<BubbleRegistration> = listOf(
        BubbleRegistration(BubbleSlot.DATE, DateProvider),
        BubbleRegistration(BubbleSlot.ALLUSION, WordProvider),
        BubbleRegistration(BubbleSlot.PERSON, PersonProvider),
        BubbleRegistration(BubbleSlot.CO_PRESENCE, CoPresenceProvider),
        BubbleRegistration(BubbleSlot.APPEAR_INDEX, AppearIndexProvider),
        BubbleRegistration(BubbleSlot.PLACE, PlaceProvider),
        BubbleRegistration(BubbleSlot.COSMO, CosmoProvider),
        BubbleRegistration(BubbleSlot.ARTIFACT, DefaultArtifactBubbleProvider),
        BubbleRegistration(BubbleSlot.WORD, WordProvider),
        BubbleRegistration(BubbleSlot.COMMON_PREFIX, CommonPrefixProvider),
        BubbleRegistration(BubbleSlot.CHAR, CharProvider),
        BubbleRegistration(BubbleSlot.MISSING, MissingProvider),
    )

    /** 纯优先级比较：[a] 在前返回负值；同级返回 0，次序交给 [assemble] 的稳定排序。 */
    fun compareSlots(a: BubbleSlot, b: BubbleSlot): Int = a.priority.compareTo(b.priority)

    /**
     * 纯链装配：去重 + 排序。
     *
     * - 幂等：同一槽位重复注册只保留先注册的一条（后到重复项丢弃，不抛异常、不覆盖先登记件）；
     * - 排序：按 [priorityOf] 升序；优先级相同时保持输入注册先后（Kotlin 排序稳定）；
     * - 空输入返回空链，不补默认兜底件；
     * - [priorityOf] 默认读槽位常量表；抽出形参仅为让「同级稳定次序」可在单测直接验收，
     *   生产装配不允许另传优先级口径。
     */
    fun assemble(
        registrations: List<BubbleRegistration>,
        priorityOf: (BubbleRegistration) -> Int = { it.slot.priority },
    ): List<BubbleRegistration> {
        val dedup = LinkedHashMap<BubbleSlot, BubbleRegistration>()
        registrations.forEach { dedup.putIfAbsent(it.slot, it) }
        return dedup.values.sortedWith(compareBy(priorityOf))
    }
}

/**
 * 名物槽共享装配实例：默认装配与注册表同引一件。
 * 为什么单独提出来：[RegistryEntityProvider] 内部惰性建索引缓存，双实例会各建一份，
 * 注册表登记与首命中调度必须看到同一个名物 Provider。
 */
private val DefaultArtifactBubbleProvider = ArtifactBubbleProvider(RegistryEntityProvider())

/**
 * 默认装配：真实骨架 Provider。后续数据表接入时只替换各 Provider 内部实现，
 * 优先级编排与本入口不动。典故槽与多字词槽共用 [WordProvider]，由其内部
 * [BubbleProvider.matchAllusion] / [BubbleProvider.matchWord] 分流出典故事与普通词。
 *
 * 名物槽 [ArtifactBubbleProvider] 在此装配处实例化 [RegistryEntityProvider]（内存种子：既有十七类
 * 基线样本 + deity 46 条）；人物 / 地名 / 典故按 [io.legado.app.help.artifact.ArtifactSlots] 登记表
 * 走既有槽，不在名物槽重复查询。后续全量数据落地只替换 EntityProvider 注入实现，编排不动；
 * 空数据实现仍保留为可注入入口，供兜底与编排桩件验收。
 */
val DefaultBubbleResolver = BubbleResolverImpl(
    date = DateProvider,
    allusion = WordProvider,
    person = PersonProvider,
    place = PlaceProvider,
    word = WordProvider,
    char = CharProvider,
    missing = MissingProvider,
    cosmo = CosmoProvider,
    artifact = DefaultArtifactBubbleProvider,
)

/** 全局唯一入口对象，委托给默认装配。 */
object BubbleResolver {

    /** 预热：注入应用 Context 并触达各字典惰性加载（App 启动协程里调用，失败不阻启动）。 */
    fun preload(context: Context) {
        BubbleEnv.preload(context)
        runCatching { ChineseDict.preload() }
        runCatching { Chronology.ensureLoaded(context) }
        // 预热后显式重绑人物消歧入口：防止遗留扁平层后注册把共享总线的 personProvider 覆盖掉。
        runCatching { PersonProvider.bindAnchorProvider() }
        // 预热后显式重绑典故消歧入口：与人物路同口径，防对象初始化时序晚于首查导致总线空缺。
        runCatching { AllusionAnchorProvider.bindAnchorProvider() }
        // D3 世界地名批量预载：world_places_merged.tsv 解析灌 D3 目录；缺件 / 异常静默降级为空，不阻启动。
        runCatching { io.legado.app.help.place.WorldPlacesLoader.ensureLoaded() }
        // D2 / D3 / D4 为纯内存种子，首次查询时惰性建索引；此处仅占位便于后续资产预载扩展。
    }

    fun resolve(paragraph: String, pos: Int, anchor: ContextAnchor = ContextAnchor): BubbleContent? =
        DefaultBubbleResolver.resolve(paragraph, pos, anchor)

    fun queryToken(token: String, anchor: ContextAnchor = ContextAnchor): BubbleContent? =
        DefaultBubbleResolver.queryToken(token, anchor)

    fun clearCache() = DefaultBubbleResolver.clearCache()

    /** 默认装配的注册链（槽位 + 优先级序），供编排验收与上层查表；纯元数据，不触发任何 Provider 查询。 */
    internal fun registeredChain(): List<BubbleRegistration> = DefaultBubbleResolver.registeredChain
}
