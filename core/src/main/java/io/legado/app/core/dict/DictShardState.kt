package io.legado.app.core.dict

/**
 * 词库分片切分结论的状态模型与封闭集（A 段纯新增，只落本文件与对应单测）。
 *
 * 为什么存在：一批待转储 / 待加载的词条条目体量可能很大，上层需要按「目标分片字节上限」
 * 把条目按输入顺序切成若干分片，末片可不满；单片自身超上限时单独成片并回报溢出，
 * 分片数超上限则整批拒绝并回报所需最小分片数，而不是静默截断、静默丢条目或猜默认上限。
 * 本件只承载「条目模型 / 分片模型 / sealed 结论 / 事件留痕 / 阈值集中」，累计与起片
 * 规则在 [DictSharder]。
 *
 * 〔分工边界〕
 * - 本件只承载模型与留痕；不做查询缓存淘汰（那是 [DictCachePolicy] 职责）、不做释义
 *   例句抽取（那是 [DictExampleExtractor] 职责）、不做词库索引构建与倒排分桶（那是
 *   索引构建域职责）；不解析字典原文二进制、不查表、不接查词链路与 ui 展示层。
 * - 上游把一批词条落成 [DictShardEntry] 清单喂给 [DictSharder] 即可；本件不引用上述
 *   既有件的内部符号。
 *
 * 〔封闭集锚点（W21 兜底）〕
 * 现有词库转储格式 `docs/数据-词库格式与索引-20261202.md:39` 只登记条目二进制布局
 * （`key\trest\n`，UTF-8，键按码位序）与全库条数 / 字节总量，规格切片与数据源索引
 * 均未登记「分片字节预算 / 分片数上限 / 单次喂入条目数上限」；故三个阈值均为兜底定义，
 * 取值理由见 [DictShardLimits]。改口径只改本对象对应常量，切分器与调用方不散落魔法数。
 *
 * 纯 JVM 内核：不 import `android.*` / `androidx.*` / `io.legado.app.ui.*`，
 * 可被纯 JVM 单测与未来任何宿主复用。
 */

/**
 * 分片阈值集中处：目标分片字节 / 分片数上限 / 单次条目数上限只在此处出现一次，
 * 改口径只改本对象，不在切分器与调用方散落魔法数（W21）。
 */
object DictShardLimits {

    /**
     * 单个分片允许累计的目标字节上限；当前片再加入下一条目会超出即另起新片。
     *
     * 兜底理由：规格无条目（见本文件 KDoc 锚点）。取 64 KiB（65536 B）：单分片体量
     * 可由上层一次性装入内存顺序处理；条目自身字节数超本上限时单独成片并记溢出留痕，
     * 不静默截断条目内容。
     */
    const val TARGET_SHARD_BYTES: Int = 65_536

    /**
     * 一次切分允许产出的分片数上限；实际所需片数超出即整批拒绝，并回报所需片数，
     * 由上游抬高上限或缩减喂入批次，不在内核静默合并尾部分片。
     *
     * 兜底理由：规格无条目。取 32 片覆盖常规词库分组 / 分页量级；超出视为批次口径
     * 不当，交上游核对。
     */
    const val MAX_SHARD_COUNT: Int = 32

    /**
     * 单次喂入切分器的条目数上限；超出即整批拒绝，避免误把整库一次性灌入单次分片。
     *
     * 兜底理由：规格无条目。全库 zh_ci 实测 279,003 条（`docs/数据-词库格式与索引
     * -20261202.md:19`）为全量总量；本件承接的是待分片的一批条目，取 100,000 条
     * 一批，挡住整库直灌同时不约束正常分批喂入。
     */
    const val MAX_ENTRY_COUNT: Int = 100_000
}

/**
 * 待分片条目模型：一个词条键与其已测得的字节数。
 *
 * @param key 词条键；仅作标识与回源用，字节数以 [byteCount] 为准，本件不再重算编码长度
 * @param byteCount 该条目占有的字节数（UTF-8 口径，由上游测得）；必须为正，非正走拒绝态
 */
data class DictShardEntry(
    val key: String,
    val byteCount: Int,
)

/**
 * 分片模型：一次起片后装入的一组条目及其汇总计数。
 *
 * @param index 分片序号，从 1 起，按起片次序编号；输出升序稳定排列
 * @param entries 本分片条目清单；顺序即输入顺序，不做重排
 * @param entryCount 本分片条目数，与 [entries] 长度一致
 * @param byteTotal 本分片条目字节合计；守恒口径：各分片 [byteTotal] 之和等于输入字节总量
 */
data class DictShard(
    val index: Int,
    val entries: List<DictShardEntry>,
    val entryCount: Int,
    val byteTotal: Int,
)

/**
 * 切分过程事件留痕：提交 / 分片闭合 / 单条目超上限溢出逐条记录；
 * 成功态带事件清单，字段为空列表表示该类未发生。
 */
sealed interface DictShardEvent {

    /** 条目批次已进入切分器；记录条目数与字节总量（裁剪 / 起片前）。 */
    data class Submitted(
        val entryCount: Int,
        val totalBytes: Int,
    ) : DictShardEvent

    /** 一个分片闭合落定；记序号、条目数与字节合计，供回源核对分片边界。 */
    data class ShardClosed(
        val index: Int,
        val entryCount: Int,
        val byteTotal: Int,
    ) : DictShardEvent

    /** 单条目自身字节数超目标上限：该条目单独成片；记序号、键、自身字节数与上限，不静默截断。 */
    data class EntryOverflow(
        val index: Int,
        val key: String,
        val byteCount: Int,
        val targetBytes: Int,
    ) : DictShardEvent
}

/**
 * 拒绝逐条记录：定位到出问题的序号 / 键，供上游核对脏数据；不猜意图、不降级成默认分片。
 */
data class ShardOffense(

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    val kind: Kind,

    /** 出问题的条目序号（从 1 起）；类别与条目无关时为 `null`。 */
    val index: Int?,

    /** 出问题的条目键；类别与条目无关时为 `null`。 */
    val key: String?,

    /** 具体原因一句话，可直接回源核对。 */
    val reason: String,

    /** 分片数超上限时给出实际所需分片数（即接受本批所需的最小上限）；其余类别为 `null`。 */
    val requiredShards: Int?,
) {

    /** 拒绝类别封闭枚举；新增类别只在此处追加。 */
    enum class Kind {

        /** 条目清单为空：无条目可切分。 */
        EMPTY_ENTRIES,

        /** 目标分片字节上限非正（0 或负数），无合法起片口径。 */
        TARGET_LIMIT_NON_POSITIVE,

        /** 条目字节数非正（0 或负数）：脏数据，不猜默认字节数。 */
        ENTRY_BYTES_NON_POSITIVE,

        /** 实际所需分片数超 [DictShardLimits.MAX_SHARD_COUNT] 上限；回报所需片数。 */
        SHARD_COUNT_EXCEEDED,

        /** 单次喂入条目数超 [DictShardLimits.MAX_ENTRY_COUNT] 上限。 */
        ENTRY_COUNT_EXCEEDED,
    }
}

/**
 * 分片切分结论（sealed 三态；调用方按态分支，不允许把任一态读成 `null` 或空列表兜底）。
 *
 * 三态互斥：
 * - [Split]：总量超目标上限或含单条目溢出，产出两个及以上分片；带分片数、最大分片字节、
 *   条目总数、字节总量与全过程留痕；
 * - [SingleShard]：总量未超目标上限（含恰好等于上限），整批落单片；带单片汇总与留痕；
 * - [Rejected]：条目为空 / 上限非正 / 条目字节非正 / 片数超上限 / 条目数超上限，
 *   整批拒绝，逐条带原因。
 */
sealed interface DictShardResult {

    /**
     * 已切分态：产出两个及以上分片（含单条目溢出单独成片的情形）；输出按起片次序
     * 升序稳定排列，不依赖 hash 序。
     *
     * @param shards 分片清单；顺序即起片顺序，序号从 1 起
     * @param shardCount 分片数，与 [shards] 长度一致
     * @param maxShardBytes 字节合计最大的分片体量，供上层估算单分片内存占用
     * @param totalEntries 输入条目总数，与各分片 [DictShard.entryCount] 之和一致
     * @param totalBytes 输入字节总量，与各分片 [DictShard.byteTotal] 之和一致
     * @param events 全过程留痕事件清单（含起片 / 溢出留痕）
     */
    data class Split(
        val shards: List<DictShard>,
        val shardCount: Int,
        val maxShardBytes: Int,
        val totalEntries: Int,
        val totalBytes: Int,
        val events: List<DictShardEvent>,
    ) : DictShardResult

    /**
     * 单片态：总量未超目标上限（含恰好等于上限），整批一个分片，末片即单片、自然不满。
     *
     * @param shard 唯一分片；条目顺序与输入一致
     * @param totalEntries 输入条目总数
     * @param totalBytes 输入字节总量
     * @param events 全过程留痕事件清单
     */
    data class SingleShard(
        val shard: DictShard,
        val totalEntries: Int,
        val totalBytes: Int,
        val events: List<DictShardEvent>,
    ) : DictShardResult

    /**
     * 拒绝态：输入不合法，整批不做切分；逐条记下非法记录，交上游修正数据源或抬高上限。
     *
     * @param reason 整批拒绝原因概述
     * @param offenses 逐条非法记录清单（类别 / 序号 / 键 / 原因 / 所需片数）
     */
    data class Rejected(
        val reason: String,
        val offenses: List<ShardOffense>,
    ) : DictShardResult
}
