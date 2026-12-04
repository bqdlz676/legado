package io.legado.app.core.bootstrap

import io.legado.app.core.book.catalog.BookCatalog
import io.legado.app.core.chronicle.ganzhi.GanzhiConverter
import io.legado.app.core.data.budget.DeviceBudget
import io.legado.app.core.data.source.AssetSource
import io.legado.app.core.data.source.DegradationLog
import io.legado.app.core.dict.char.CharLookup
import io.legado.app.core.dict.ci.CiLookup
import io.legado.app.core.lexicon.allusion.AllusionIndex
import io.legado.app.core.lexicon.allusion.AllusionLookup
import io.legado.app.core.lexicon.ref.RefIndex
import io.legado.app.core.lexicon.ref.RefQuery
import io.legado.app.core.lexicon.skeleton.SkeletonLookup
import io.legado.app.core.person.disambiguate.Disambiguator
import io.legado.app.core.person.events.EventsIndex
import io.legado.app.core.person.events.EventsPath
import io.legado.app.core.pack.PackDiskPort
import io.legado.app.core.pack.wire.PackWiring
import io.legado.app.core.port.PersistencePort
import io.legado.app.core.reading.position.PositionRestore
import io.legado.app.core.session.SessionSnapshotStore
import io.legado.app.core.search.suggest.SuggestionMerger
import io.legado.app.core.pack.wire.PackAssetResolver
import io.legado.app.core.text.glossary.GlossaryScanner
import io.legado.app.core.text.glossary.LineReader
import io.legado.app.core.text.glossary.wire.AssetLineReader
import io.legado.app.core.text.glossary.wire.GlossaryWiring
import io.legado.app.core.text.sentence.SentenceSplitter
import io.legado.app.core.text.sortkey.SortKeys
import java.nio.charset.StandardCharsets

/**
 * core 侧统一装配门面启动器：按 [CoreWiringTable.ORDER] 逐域接线，出 [CoreServices] 只读门面。
 *
 * 隔离口径：每个域单独 try/catch——一个域抛异常只让该域落 [DomainStatus.Failed]，
 * 不穿透到兄弟域；预算超限的域标 [DomainStatus.Skipped] 跳过。装配期不碰 Android / UI 类型，
 * 纯 JVM 可测。
 *
 * 预算口径：[elapsedMs] 由调用方按域注入实测耗时；达到 [DOMAIN_BUDGET_MS] 即跳过该域。
 * [budget] 为设备内存预算快照；快照非法（[DeviceBudget.sane] = false）时记一条降级留痕，
 * 仍按钳制后口径继续装配，不在装配段崩断。
 */
object CoreBootstrap {

    /** 单域装配耗时阈值（毫秒）：注入实测耗时达到此值即跳过该域。 */
    const val DOMAIN_BUDGET_MS: Long = 1500L

    /** 骨架缺口表现盘路径；core 包内未发布对应常量，按资产台账路径接入（偏差记入交付报告）。 */
    private const val GAP_PATH = "lexicon/book_gaps.tsv"

    /**
     * 整轮装配入口。
     *
     * @param assets 资产源接缝；缺件 / 读失败由各内核回落空表，不向本启动器穿透
     * @param degradationLog 降级缓冲；缺件 / 漂移 / 预算快照非法统一留痕
     * @param disk 数据包磁盘口；null 表示无外置磁盘，包层按内置源回落
     * @param persistence 会话快照持久化口；null 表示未接持久化，会话快照槽位置 null 走降级
     * @param budget 设备内存预算快照；null 表示调用方未给预算口径
     * @param elapsedMs 各域实测耗时毫秒（调用方计时注入）；未实测按 0 不判超预算
     */
    fun boot(
        assets: AssetSource,
        degradationLog: DegradationLog = DegradationLog(),
        disk: PackDiskPort? = null,
        persistence: PersistencePort? = null,
        budget: DeviceBudget? = null,
        elapsedMs: Map<String, Long> = emptyMap(),
    ): BootResult {
        if (budget != null && !budget.sane) {
            degradationLog.record("core-bootstrap", "设备预算快照非法：按钳制后口径继续装配")
        }

        val slots = LinkedHashMap<String, Any?>()
        val reports = ArrayList<DomainReport>()

        fun skip(domain: String, reason: String) {
            reports += DomainReport(domain, DomainStatus.Skipped(reason), 0L)
        }

        fun wire(domain: String, builder: () -> Any?) {
            val used = elapsedMs[domain] ?: 0L
            if (used >= DOMAIN_BUDGET_MS) {
                reports += DomainReport(
                    domain,
                    DomainStatus.Skipped("单域耗时 ${used}ms 超预算 ${DOMAIN_BUDGET_MS}ms"),
                    used,
                )
                return
            }
            val (value, report) = executeDomain(domain, builder)
            slots[domain] = value
            reports += report
        }

        // 1 字书底表：排序键主音回调后续挂它。
        wire(CoreWiringTable.DICT_CHAR) { CharLookup.parse(lineReader(assets, degradationLog), degradationLog) }

        // 2 词条库：与字书平行，互不持表。
        wire(CoreWiringTable.DICT_CI) { CiLookup.parse(byteReader(assets), degradationLog) }

        // 3 归一映射：台账读取件尚未落 core，不放假归一器，置 null 待数据侧补接。
        skip(
            CoreWiringTable.NORMALIZE,
            "归一映射表资产装载口未就绪：core 未发布 normalize 台账读取件，置 null 待补接",
        )

        // 4 排序键：前置字书缺失则跳过，不拿空回调硬造音序键。
        if (slots[CoreWiringTable.DICT_CHAR] == null) {
            skip(CoreWiringTable.SORTKEY, "前置域 dictChar 未接上，音序键失去主音来源")
        } else {
            wire(CoreWiringTable.SORTKEY) {
                val charLookup = slots[CoreWiringTable.DICT_CHAR] as CharLookup
                SortKeys(
                    pinyinOf = { ch -> charLookup.pinyinOf(ch).firstOrNull() },
                    strokesOf = { null },
                    radicalOf = { null },
                )
            }
        }

        // 5 句读切分：纯档位构造，不读资产。
        wire(CoreWiringTable.SENTENCE) { SentenceSplitter() }

        // 6 跨类词条扫描：体检 → 剔除不合格源 → 流式装载。
        wire(CoreWiringTable.GLOSSARY) { GlossaryWiring.build(assets, emptySet(), degradationLog) }

        // 7 卷篇骨架：骨架表 + 缺口表两文本解析后合并。
        wire(CoreWiringTable.SKELETON) {
            SkeletonLookup.parse(
                text(assets, BookCatalog.SKELETON_PATH) ?: "",
                text(assets, GAP_PATH) ?: "",
            )
        }

        // 8 典故索引：正反向两表入账，再挂查询门面。
        wire(CoreWiringTable.ALLUSION) {
            val index = AllusionIndex.build(
                text(assets, AllusionIndex.FORWARD_PATH),
                text(assets, AllusionIndex.REVERSE_PATH),
                degradationLog,
            )
            AllusionLookup.build(index)
        }

        // 9 典章 / 类书引用索引：reader 行序列注入，再挂查询门面。
        wire(CoreWiringTable.REF) {
            RefQuery.build(RefIndex.build(lineReader(assets, degradationLog), degradationLog))
        }

        // 10 注疏锚索引：需逐篇表路径清单，AssetSource 无目录列举口，跳过待接线层按清单注入。
        skip(
            CoreWiringTable.NOTES,
            "注疏表路径清单需目录列举接缝：AssetSource 仅支持 open/exists/bytes，core 未发布注疏表常量清单",
        )

        // 11 位置恢复：纯算术对象，不读资产。
        wire(CoreWiringTable.POSITION) { PositionRestore }

        // 12 会话快照：持久化端口由接线层注入；缺端口跳过置 null，不放假存储兜底。
        if (persistence == null) {
            skip(
                CoreWiringTable.SESSION_SNAPSHOT,
                "持久化端口未注入：会话快照槽位置 null，待接线层接生产适配器",
            )
        } else {
            wire(CoreWiringTable.SESSION_SNAPSHOT) { SessionSnapshotStore(persistence) }
        }

        // 13 人物出场分片：装配期只读 _index.json，单片查询期再按需加载。
        wire(CoreWiringTable.EVENTS) { EventsIndex.parse(text(assets, EventsPath.INDEX_PATH)) }

        // 13 同名消歧：纯函数打分对象，不持大表。
        wire(CoreWiringTable.DISAMBIGUATE) { Disambiguator }

        // 14 书目元数据目录：三表行序列注入解析合并。
        wire(CoreWiringTable.BOOK_CATALOG) { BookCatalog.build(lineReader(assets, degradationLog), degradationLog) }

        // 15 专题目录：TopicSource.listTopicDirs 无法由 AssetSource 适配，跳过。
        skip(
            CoreWiringTable.TOPICS,
            "专题目录需目录列举口：TopicSource.listTopicDirs 无法由 AssetSource 适配",
        )

        // 16 神祇层：对应 core 包未落盘，无类型可引，保留空槽位。
        skip(CoreWiringTable.DEITY, "astro/deity 对应 core 包尚未落盘，无类型可引，保留空槽位")

        // 17 搜索建议合并器：纯函数编排对象，候选域 provider 由后续接线层注入。
        wire(CoreWiringTable.SUGGEST) { SuggestionMerger }

        // 18 数据包解析器：store / manifest 缺省由包层给最小只读实现，内置源与磁盘口注入。
        wire(CoreWiringTable.PACK_RESOLVER) {
            PackWiring.build(
                store = null,
                manifest = null,
                builtinSource = assets,
                log = degradationLog,
                disk = disk,
            )
        }

        // 19 干支 ↔ 公历年换算：纯算术对象，默认锚点公元 4 年甲子。
        wire(CoreWiringTable.GANZHI) { GanzhiConverter() }

        val services = CoreServices(
            dictChar = slots[CoreWiringTable.DICT_CHAR] as? CharLookup,
            dictCi = slots[CoreWiringTable.DICT_CI] as? CiLookup,
            normalize = null,
            sortkey = slots[CoreWiringTable.SORTKEY] as? SortKeys,
            sentence = slots[CoreWiringTable.SENTENCE] as? SentenceSplitter,
            glossary = slots[CoreWiringTable.GLOSSARY] as? GlossaryScanner,
            skeleton = slots[CoreWiringTable.SKELETON] as? SkeletonLookup,
            allusion = slots[CoreWiringTable.ALLUSION] as? AllusionLookup,
            ref = slots[CoreWiringTable.REF] as? RefQuery,
            notes = null,
            position = slots[CoreWiringTable.POSITION] as? PositionRestore,
            sessionSnapshot = slots[CoreWiringTable.SESSION_SNAPSHOT] as? SessionSnapshotStore,
            events = slots[CoreWiringTable.EVENTS] as? EventsIndex,
            disambiguate = slots[CoreWiringTable.DISAMBIGUATE] as? Disambiguator,
            bookCatalog = slots[CoreWiringTable.BOOK_CATALOG] as? BookCatalog,
            topics = null,
            deity = null,
            suggest = slots[CoreWiringTable.SUGGEST] as? SuggestionMerger,
            packResolver = slots[CoreWiringTable.PACK_RESOLVER] as? PackAssetResolver,
            ganzhi = slots[CoreWiringTable.GANZHI] as? GanzhiConverter,
        )

        val report = BootReport(
            domains = reports,
            totalElapsedMs = reports.sumOf { it.elapsedMs },
        )
        val guardCheck = CoreBootstrapCheck.check(report, services)
        return BootResult(services, report, guardCheck)
    }

    /**
     * 单域执行器：构造包在 try/catch 内；抛异常只落 Failed，不影响兄弟域。
     * 内部可见，供单测直接钉住隔离口径。
     */
    internal fun <T> executeDomain(domain: String, builder: () -> T): Pair<T?, DomainReport> {
        val start = System.nanoTime()
        return try {
            val value = builder()
            value to DomainReport(domain, DomainStatus.Wired, elapsedSince(start))
        } catch (t: Throwable) {
            val reason = "${t.javaClass.simpleName}: ${t.message ?: "无消息"}"
            null to DomainReport(domain, DomainStatus.Failed(reason), elapsedSince(start))
        }
    }

    /** 行序列读取口：复用资产行流适配件，缺件记降级并返空序列。 */
    private fun lineReader(assets: AssetSource, log: DegradationLog): LineReader =
        AssetLineReader(assets, log).asLineReader()

    /** 字节读取口：缺件 / 读失败返 null，不抛穿透。 */
    private fun byteReader(assets: AssetSource): (String) -> ByteArray? = { path ->
        runCatching { assets.open(path)?.use { it.readBytes() } }.getOrNull()
    }

    /** 全文读取口：缺件 / 解码失败返 null；仅小表 / 索引件使用，大表禁走此口。 */
    private fun text(assets: AssetSource, path: String): String? =
        runCatching {
            assets.open(path)?.use { it.readBytes().toString(StandardCharsets.UTF_8) }
        }.getOrNull()

    private fun elapsedSince(start: Long): Long = (System.nanoTime() - start) / 1_000_000L
}

/**
 * 装配产物：门面 + 逐域报告 + 最低保障自检结论。
 */
data class BootResult(
    val services: CoreServices,
    val report: BootReport,
    val guardCheck: CoreBootstrapCheck.CheckResult,
)
