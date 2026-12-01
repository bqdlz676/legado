package io.legado.app.core.compute

/**
 * 形近字 / 部件检索键纯 JVM 生成器（A 段纯新增，只落本文件与对应单测）。
 *
 * 为每个汉字生成容错检索键使形近字互检。键三段拼成：**部首 / 部件编号 + 全字笔画数 +
 * 剩余结构签名**（结构形式 + 除去部首后的剩余笔画数）。两字键相同即形近可互检；同键 /
 * 近键多字按部件重合度与笔画差排序给近似度；整串转键序列后在正文找键逐位相同的位置。
 *
 * 〔分工〕**W98** `GlyphVariantsNormalizer` 把异体 / 繁体 / 通假归正体，本件不归字、不查
 * 繁简异体表，只在给定字形上生成键，不反向调用 W98。**W119** `SearchRankFusion` 做多路
 * 召回 id 的 RRF 名次融合；本件只出单字键与候选近似度，不融合名次、不消费召回 id、不读索引，
 * 跨路总序交 W119，片段切分交 W85。
 *
 * 〔边界〕sealed 四态，禁 null 兜底 / 静默降级 / 空白态：空输入、非汉字、两表全缺、阈越界
 * → [GlyphSearchKeyResult.InsufficientData]；汉字未入表 → [GlyphSearchKeyResult.Degraded]
 * （码位签名键，无笔画 / 部件依据）；表内有过阈兄弟 → [GlyphSearchKeyResult.Approximated]；
 * 表内无过阈兄弟 → [GlyphSearchKeyResult.Keyed]。
 *
 * 纯 JVM：不 import Android / Compose / ui，不联网，不读外部字表；部首表 / 字表均内置常量，
 * 依据《说文解字》部首体系简化（取常用部首子集），笔画数为参考口径，全量笔画 / 部件库另单扩充。
 */
object GlyphSearchKey {

    // ---- 阈值与权重常量（集中一处，改口径只改这里并回读 KDoc 依据） ----

    /**
     * 默认近似度阈：相似度 ≥ 此值才列入兄弟清单。相似度由部件重合度（Jaccard）与笔画
     * 接近度加权合成，取值 [0,1]；取 0.35 让共享核心部件、笔画相近的形近字入围，挡住不相干同部生字。
     */
    const val DEFAULT_THRESHOLD: Double = 0.35

    /** 近似度阈下界；小于此值属配置非法，显式拒绝。 */
    const val MIN_THRESHOLD: Double = 0.0

    /** 近似度阈上界；大于此值属配置非法，显式拒绝。 */
    const val MAX_THRESHOLD: Double = 1.0

    /** 单字近似兄弟候选上界；超出后只保留前 [MAX_CANDIDATES] 条，防表污染刷长清单。 */
    const val MAX_CANDIDATES: Int = 16

    /** 相似度权重：部件重合度项；与 [WEIGHT_STROKE] 之和为 1.0。 */
    const val WEIGHT_OVERLAP: Double = 0.6

    /** 相似度权重：笔画接近度项；笔画差越大该项越低。 */
    const val WEIGHT_STROKE: Double = 0.4

    // ---- 内置表（常量集中区，改口径只改这里并回读 KDoc 依据） ----

    /**
     * 部首 / 部件 → 编号表。依据《说文》540 部 / 《康熙》214 部常用部首简化子集；编号只在
     * 本层键内稳定使用，不等同国标部首序号。未列入的部首不猜编号，落降级分支。
     */
    val RADICAL_TABLE: Map<String, String> = mapOf(
        "氵" to "R001", // 水部：三点水
        "亻" to "R002", // 人部：单人旁
        "木" to "R003", // 木部
        "扌" to "R004", // 手部：提手旁
        "口" to "R005", // 口部
        "忄" to "R006", // 心部：竖心旁
        "日" to "R007", // 日部
        "讠" to "R008", // 言部：言字旁
        "女" to "R009", // 女部
        "火" to "R010", // 火部
        "土" to "R011", // 土部
        "石" to "R012", // 石部
        "田" to "R013", // 田部
        "山" to "R014", // 山部
        "王" to "R015", // 玉部：王字旁
        "门" to "R016", // 門部：门字框
        "宀" to "R017", // 宀部：宝盖头
    )

    /**
     * 汉字档案表：常用高频字的部首、笔画、部件、结构。部首依《说文》体系简化；笔画为阅读
     * 参考口径，未做全量字级校订；部件取常用结构切分。未收录字走 [GlyphSearchKeyResult.Degraded]，
     * 不猜部首 / 笔画；表内数据只服务同键与排序，不声称字学定论。
     */
    val CHAR_TABLE: Map<Char, GlyphProfile> = mapOf(
        '林' to GlyphProfile('林', "R003", "木", 4, 8, listOf("木", "木"), StructureForm.LEFT_RIGHT),
        '松' to GlyphProfile('松', "R003", "木", 4, 8, listOf("木", "公"), StructureForm.LEFT_RIGHT),
        '河' to GlyphProfile('河', "R001", "氵", 3, 8, listOf("氵", "可"), StructureForm.LEFT_RIGHT),
        '湖' to GlyphProfile('湖', "R001", "氵", 3, 12, listOf("氵", "胡"), StructureForm.LEFT_RIGHT),
        '清' to GlyphProfile('清', "R001", "氵", 3, 11, listOf("氵", "青"), StructureForm.LEFT_RIGHT),
        '请' to GlyphProfile('请', "R008", "讠", 2, 10, listOf("讠", "青"), StructureForm.LEFT_RIGHT),
        '晴' to GlyphProfile('晴', "R007", "日", 4, 12, listOf("日", "青"), StructureForm.LEFT_RIGHT),
        '情' to GlyphProfile('情', "R006", "忄", 3, 11, listOf("忄", "青"), StructureForm.LEFT_RIGHT),
        '何' to GlyphProfile('何', "R002", "亻", 2, 7, listOf("亻", "可"), StructureForm.LEFT_RIGHT),
        '你' to GlyphProfile('你', "R002", "亻", 2, 7, listOf("亻", "尔"), StructureForm.LEFT_RIGHT),
        '明' to GlyphProfile('明', "R007", "日", 4, 8, listOf("日", "月"), StructureForm.LEFT_RIGHT),
        '岩' to GlyphProfile('岩', "R014", "山", 3, 8, listOf("山", "石"), StructureForm.TOP_BOTTOM),
        '男' to GlyphProfile('男', "R013", "田", 5, 7, listOf("田", "力"), StructureForm.TOP_BOTTOM),
        '尘' to GlyphProfile('尘', "R011", "土", 3, 6, listOf("小", "土"), StructureForm.TOP_BOTTOM),
        '灾' to GlyphProfile('灾', "R017", "宀", 3, 7, listOf("宀", "火"), StructureForm.TOP_BOTTOM),
        '灯' to GlyphProfile('灯', "R010", "火", 4, 6, listOf("火", "丁"), StructureForm.LEFT_RIGHT),
        '地' to GlyphProfile('地', "R011", "土", 3, 6, listOf("土", "也"), StructureForm.LEFT_RIGHT),
        '块' to GlyphProfile('块', "R011", "土", 3, 7, listOf("土", "夬"), StructureForm.LEFT_RIGHT),
        '王' to GlyphProfile('王', "R015", "王", 4, 4, listOf("王"), StructureForm.SINGLE),
        '玉' to GlyphProfile('玉', "R015", "王", 4, 5, listOf("王", "丶"), StructureForm.SINGLE),
        '门' to GlyphProfile('门', "R016", "门", 3, 3, listOf("门"), StructureForm.SINGLE),
    )

    /** 内置表汇总快照；调用方不传表时走此默认快照，本层不持有可变状态。 */
    val DEFAULT_TABLES: GlyphTables = GlyphTables(RADICAL_TABLE, CHAR_TABLE)

    /**
     * 单字检索键入口。@param ch 待键字符，非汉字走 InsufficientData；@param tables 字表快照，
     * 缺省默认表，两表全空显式拒绝；@param threshold 近似度阈 [0,1]，越界拒绝。
     * @return 四态封闭结论，不返回 null，不取首条候选冒充唯一形近字。
     */
    fun describe(
        ch: Char,
        tables: GlyphTables = DEFAULT_TABLES,
        threshold: Double = DEFAULT_THRESHOLD,
    ): GlyphSearchKeyResult {
        // 边界分支一：近似度阈越界；阈值是排序的分母口径，非法则近似清单无意义。
        if (threshold < MIN_THRESHOLD || threshold > MAX_THRESHOLD) {
            return GlyphSearchKeyResult.InsufficientData(
                "近似度阈越界：threshold=$threshold（须在 [$MIN_THRESHOLD, $MAX_THRESHOLD] 之间）",
            )
        }

        // 边界分支二：两表全部缺失；未灌表时既无部首依据也无笔画依据，属配置坏数据，显式拒绝。
        if (tables.isEmpty()) {
            return GlyphSearchKeyResult.InsufficientData("部首表与字表全部缺失，无检索键依据")
        }

        // 边界分支三：字符非汉字；标点 / 拉丁 / 数字不参与字形检索，不造伪键。
        if (!isHan(ch)) {
            return GlyphSearchKeyResult.InsufficientData(
                "字符「$ch」非汉字（码位 U+%04X），不参与形近检索".format(ch.code),
            )
        }

        val profile = tables.chars[ch]
            ?: return GlyphSearchKeyResult.Degraded(
                key = degradedKey(ch),
                reason = "汉字「$ch」未收录入内置字表，部件 / 笔画依据缺失，降级为码位签名键",
            )

        val key = buildKey(profile)
        val siblings = rankSiblings(profile, tables, threshold)

        return if (siblings.isEmpty()) {
            // 无过阈兄弟：键确定，部件清单随结果回传供上层展示构形。
            GlyphSearchKeyResult.Keyed(key = key, parts = profile.parts)
        } else {
            GlyphSearchKeyResult.Approximated(
                key = key,
                candidates = siblings,
                reason = "同键 / 近键下另有 ${siblings.size} 个过阈形近候选，按近似度降序排列",
            )
        }
    }

    /**
     * 整串转键序列：逐字转检索键结论，供滑动窗口对位正文。@param raw 查询串，空 / 纯空白拒绝；
     * @param tables 字表快照；@param threshold 近似度阈 [0,1]。@return Sequenced（逐字条目）
     * 或 InsufficientData（空串 / 表全缺 / 阈越界 / 串内含非汉字）。
     */
    fun sequenceOf(
        raw: String,
        tables: GlyphTables = DEFAULT_TABLES,
        threshold: Double = DEFAULT_THRESHOLD,
    ): KeySequenceResult {
        val text = raw.trim()

        // 边界分支一：空串 / 纯空白；无字符可转键序列，不造空白态。
        if (text.isEmpty()) {
            return KeySequenceResult.InsufficientData("查询串为空或纯空白，无可转键内容")
        }

        // 边界分支二：表全缺，与单字入口同一口径拒绝。
        if (tables.isEmpty()) {
            return KeySequenceResult.InsufficientData("部首表与字表全部缺失，无检索键依据")
        }

        // 边界分支三：阈越界；先于逐字扫描拦截，避免半条序列落库。
        if (threshold < MIN_THRESHOLD || threshold > MAX_THRESHOLD) {
            return KeySequenceResult.InsufficientData(
                "近似度阈越界：threshold=$threshold（须在 [$MIN_THRESHOLD, $MAX_THRESHOLD] 之间）",
            )
        }

        val entries = mutableListOf<KeySequenceEntry>()
        text.forEachIndexed { index, ch ->
            val perChar = describe(ch, tables, threshold)
            // 串内任一字符非汉字 / 缺依据，整串拒绝：查询键序列不允许夹伪键参与对位。
            if (perChar is GlyphSearchKeyResult.InsufficientData) {
                return KeySequenceResult.InsufficientData(
                    "查询串第 ${index + 1} 位字符「$ch」：${perChar.reason}",
                )
            }
            entries += KeySequenceEntry(index = index, char = ch, result = perChar)
        }
        return KeySequenceResult.Sequenced(entries = entries.toList())
    }

    /**
     * 正文命中：查询串转键序列后在正文滑动对位，返回键逐位相同的位置。只做**键相等**对位：
     * 跨部首形近字（清 / 情）键不同不在此召回，经 [describe] 兄弟清单交上层放宽；片段切分 /
     * 高亮不属本件。@param body 正文、@param query 查询串，空 / 纯空白拒绝；@param tables 字表
     * 快照；@param threshold 阈 [0,1]。@return Matched / NoMatch / InsufficientData。
     */
    fun matchIn(
        body: String,
        query: String,
        tables: GlyphTables = DEFAULT_TABLES,
        threshold: Double = DEFAULT_THRESHOLD,
    ): GlyphMatchResult {
        val bodyText = body.trim()
        val queryText = query.trim()

        // 边界分支一：正文或查询为空；无对位材料，显式拒绝而非返回空命中列表冒充正常。
        if (bodyText.isEmpty() || queryText.isEmpty()) {
            return GlyphMatchResult.InsufficientData("正文或查询串为空 / 纯空白，无对位材料")
        }

        val querySeq = sequenceOf(queryText, tables, threshold)
        if (querySeq is KeySequenceResult.InsufficientData) {
            return GlyphMatchResult.InsufficientData(querySeq.reason)
        }
        val queryEntries = (querySeq as KeySequenceResult.Sequenced).entries
        // 序列已通过入口校验，条目结论均带键；keyOf 的 null 分支在此不可达，取非空键序列。
        val queryKeys = queryEntries.map { keyOf(it.result)!! }

        // 正文逐字转键；非汉字 / 缺依据位记 null，该位不参与键相等对位。
        val bodyKeys = bodyText.map { ch ->
            when (val r = describe(ch, tables, threshold)) {
                is GlyphSearchKeyResult.Keyed -> r.key
                is GlyphSearchKeyResult.Approximated -> r.key
                is GlyphSearchKeyResult.Degraded -> r.key
                is GlyphSearchKeyResult.InsufficientData -> null
            }
        }

        val hits = mutableListOf<GlyphHit>()
        val qLen = queryKeys.size
        for (start in 0..bodyText.length - qLen) {
            var matched = true
            for (offset in 0 until qLen) {
                val bodyKey = bodyKeys[start + offset]
                if (bodyKey == null || bodyKey != queryKeys[offset]) {
                    matched = false
                    break
                }
            }
            if (matched) {
                hits += GlyphHit(
                    start = start,
                    length = qLen,
                    matchedChars = bodyText.substring(start, start + qLen),
                    keys = queryKeys,
                )
            }
        }

        return if (hits.isEmpty()) {
            GlyphMatchResult.NoMatch("正文未出现与查询键序列逐位相同的位置")
        } else {
            GlyphMatchResult.Matched(hits = hits.toList())
        }
    }

    // ---- 内部实现 ----

    /** 汉字判定：收 CJK 统一表意 / 扩展 A / 兼容表意三块 BMP 码位；增补区超 Char 码位，留全量字表片。 */
    private fun isHan(ch: Char): Boolean = when (ch) {
        in '\u4e00'..'\u9fff' -> true
        in '\u3400'..'\u4dbf' -> true
        in '\uf900'..'\ufaff' -> true
        else -> false
    }

    /** 组装全量检索键：部首编号 + 全字笔画数 + 结构形式 + 剩余笔画签名。 */
    private fun buildKey(profile: GlyphProfile): String {
        val residual = if (profile.strokes >= profile.radicalStrokes) {
            profile.strokes - profile.radicalStrokes
        } else {
            0
        }
        return "${profile.radicalCode}:${profile.strokes}:${profile.structure.code}:$residual"
    }

    /** 降级键：未收录字无笔画 / 部件依据，仅按码位签名占位，不与全量键混淆。 */
    private fun degradedKey(ch: Char): String = "D:U+%04X".format(ch.code)

    /** 取单字结论对外暴露的键；InsufficientData 无键，返回 null（仅内部对位用）。 */
    private fun keyOf(result: GlyphSearchKeyResult): String? = when (result) {
        is GlyphSearchKeyResult.Keyed -> result.key
        is GlyphSearchKeyResult.Approximated -> result.key
        is GlyphSearchKeyResult.Degraded -> result.key
        is GlyphSearchKeyResult.InsufficientData -> null
    }

    /**
     * 枚举同键 / 近键兄弟候选并排序。召回：键完全相同优先，其次近键（同部首，或同结构签名且
     * 剩余笔画相同）。过阈候选按相似度降序，同分先笔画差升序、再重合度降序、最后字典序，保证次序确定。
     */
    private fun rankSiblings(
        target: GlyphProfile,
        tables: GlyphTables,
        threshold: Double,
    ): List<RankedCandidate> {
        val targetKey = buildKey(target)
        val ranked = tables.chars.values
            .filter { it.char != target.char }
            .filter { sameKey(targetKey, it) || nearKey(target, it) }
            .map { other ->
                val overlap = overlap(target.parts, other.parts)
                val strokeDiff = strokeDiff(target.strokes, other.strokes)
                val similarity = similarity(overlap, strokeDiff, target.strokes, other.strokes)
                RankedCandidate(
                    char = other.char,
                    key = buildKey(other),
                    strokes = other.strokes,
                    strokeDiff = strokeDiff,
                    overlap = overlap,
                    similarity = similarity,
                )
            }
            .filter { it.similarity >= threshold }
            .sortedWith(
                compareByDescending<RankedCandidate> { it.similarity }
                    .thenBy { it.strokeDiff }
                    .thenByDescending { it.overlap }
                    .thenBy { it.char.toString() },
            )
        return if (ranked.size > MAX_CANDIDATES) ranked.take(MAX_CANDIDATES) else ranked
    }

    /** 键完全相同判定：三段签名逐位一致。 */
    private fun sameKey(targetKey: String, other: GlyphProfile): Boolean =
        buildKey(other) == targetKey

    /** 近键判定：同部首，或同结构形式且剩余笔画相同（共享同一核心部件轮廓）。 */
    private fun nearKey(target: GlyphProfile, other: GlyphProfile): Boolean {
        if (target.radicalCode == other.radicalCode) return true
        val targetResidual = residualStrokes(target)
        val otherResidual = residualStrokes(other)
        return target.structure == other.structure && targetResidual == otherResidual
    }

    /** 除去部首后的剩余笔画数；部首笔画不大于全字笔画，负值夹回 0。 */
    private fun residualStrokes(profile: GlyphProfile): Int =
        if (profile.strokes >= profile.radicalStrokes) profile.strokes - profile.radicalStrokes else 0

    /** 部件重合度：Jaccard 系数 = 交集 / 并集；部件清单为空时重合度记 0。 */
    private fun overlap(a: List<String>, b: List<String>): Double {
        val union = (a + b).distinct()
        if (union.isEmpty()) return 0.0
        val intersection = a.toSet().intersect(b.toSet()).size
        return intersection.toDouble() / union.size
    }

    /** 笔画差绝对值；手写差值避免引入 math 包依赖。 */
    private fun strokeDiff(a: Int, b: Int): Int = if (a >= b) a - b else b - a

    /** 相似度合成：重合度加权 + 笔画接近度加权；接近度以较长字笔画归一分母，取值 [0,1]。 */
    private fun similarity(overlap: Double, strokeDiff: Int, a: Int, b: Int): Double {
        val longer = maxOf(a, b, 1)
        val strokeCloseness = 1.0 - strokeDiff.toDouble() / longer
        return WEIGHT_OVERLAP * overlap + WEIGHT_STROKE * strokeCloseness
    }
}

/**
 * 单字字形档案（不可变纯数据）。@param char 汉字；@param radicalCode 部首编号见 [GlyphSearchKey.RADICAL_TABLE]；
 * @param radicalChar 部首字形；@param radicalStrokes 部首笔画；@param strokes 全字笔画（参考口径）；
 * @param parts 构成部件清单（重合度 Jaccard 用）；@param structure 整字结构，见 [StructureForm]。
 */
data class GlyphProfile(
    val char: Char,
    val radicalCode: String,
    val radicalChar: String,
    val radicalStrokes: Int,
    val strokes: Int,
    val parts: List<String>,
    val structure: StructureForm,
)

/**
 * 整字结构形式；结构签名是检索键第三段的一部分，左右 / 上下 / 独体 / 包围分列。
 */
enum class StructureForm(val code: String) {
    /** 左右结构：左旁右旁分列。 */
    LEFT_RIGHT("LR"),

    /** 上下结构：上件下件堆叠。 */
    TOP_BOTTOM("TB"),

    /** 独体结构：不可再拆为左右 / 上下部件。 */
    SINGLE("DG"),

    /** 包围结构：外框包内件；本单内置表暂未收录，预留分支供全量字表片补入。 */
    ENCLOSED("EN"),
}

/**
 * 部首 / 字表可注入快照；调用方可在测试或上层库表折形时传入自定义表，不传即走默认表。
 * 两表允许只挂其一，但两表全空由入口显式拒绝。
 */
data class GlyphTables(
    val radicals: Map<String, String>,
    val chars: Map<Char, GlyphProfile>,
) {
    /** 两表全空判定；只挂一表合法，逐字路径自然落降级。 */
    fun isEmpty(): Boolean = radicals.isEmpty() && chars.isEmpty()
}

/**
 * 一条形近兄弟候选（不可变纯数据，可解释）。@param char 候选字；@param key 候选键；@param strokes
 * 候选笔画；@param strokeDiff 与目标笔画差绝对值；@param overlap 部件重合度 Jaccard [0,1]；
 * @param similarity 合成相似度 [0,1]，降序主键。
 */
data class RankedCandidate(
    val char: Char,
    val key: String,
    val strokes: Int,
    val strokeDiff: Int,
    val overlap: Double,
    val similarity: Double,
)

/**
 * 单字检索键结论（sealed 四态；每个分支携带定位信息与非空理由，供上层逐态消费）。
 */
sealed interface GlyphSearchKeyResult {

    /** 键确定：字在表内且无过阈兄弟；[key] 三段检索键，[parts] 构成部件清单。 */
    data class Keyed(
        val key: String,
        val parts: List<String>,
    ) : GlyphSearchKeyResult

    /** 近似并列：表内同键 / 近键另有过阈候选；[candidates] 降序，[reason] 说明口径，不擅定正体。 */
    data class Approximated(
        val key: String,
        val candidates: List<RankedCandidate>,
        val reason: String,
    ) : GlyphSearchKeyResult

    /** 降级：汉字未被字表覆盖；[key] 码位签名降级键（无笔画 / 部件信息，不与全量键混比），[reason] 说明缺失依据。 */
    data class Degraded(
        val key: String,
        val reason: String,
    ) : GlyphSearchKeyResult

    /** 数据 / 参数不足：空输入、非汉字、表全缺、阈越界；[reason] 非空，带定位口径。 */
    data class InsufficientData(val reason: String) : GlyphSearchKeyResult
}

/** 整串转键序列中的单字条目（不可变纯数据）。@param index 原串下标（0 起）；@param char 原字符；@param result 四态键结论。 */
data class KeySequenceEntry(
    val index: Int,
    val char: Char,
    val result: GlyphSearchKeyResult,
)

/**
 * 整串转键序列结论（sealed 两态）。
 */
sealed interface KeySequenceResult {

    /** 转换成功：[entries] 按原串下标升序，每字带单字结论。 */
    data class Sequenced(val entries: List<KeySequenceEntry>) : KeySequenceResult

    /** 数据 / 参数不足：空串、表全缺、阈越界、串内含非汉字；[reason] 非空带定位。 */
    data class InsufficientData(val reason: String) : KeySequenceResult
}

/** 一条正文命中（不可变纯数据）。@param start 起始下标（0 起）；@param length 跨度字数；@param matchedChars 命中片段；@param keys 对位键序列，与片段逐位对应。 */
data class GlyphHit(
    val start: Int,
    val length: Int,
    val matchedChars: String,
    val keys: List<String>,
)

/**
 * 正文对位结论（sealed 三态）。
 */
sealed interface GlyphMatchResult {

    /** 命中：[hits] 按正文出现位置升序。 */
    data class Matched(val hits: List<GlyphHit>) : GlyphMatchResult

    /** 未命中：正文无键逐位相同的位置；[reason] 说明口径，非空白态。 */
    data class NoMatch(val reason: String) : GlyphMatchResult

    /** 数据 / 参数不足：空正文 / 空查询、表全缺、阈越界、查询串内含非汉字。 */
    data class InsufficientData(val reason: String) : GlyphMatchResult
}
