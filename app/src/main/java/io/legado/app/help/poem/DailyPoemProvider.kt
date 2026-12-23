package io.legado.app.help.poem

import io.legado.app.help.data.DataAssets
import java.util.Calendar

/**
 * 每日一诗 · 展示模型。
 *
 * @property title 诗题；资产缺题时回退正文首句，不留空题。
 * @property author 作者；资产缺失时为空串，由画面层隐藏作者行，不猜作者。
 * @property dynasty 朝代；资产未校订时为空串，由画面层隐藏朝代行，不猜纪年。
 * @property body 正文（首联起的可读句段）。
 * @property fromAsset true = 来自内置 / 数据包语料；false = 内置兜底诗（语料缺件时保底）。
 */
data class DailyPoem(
    val title: String,
    val author: String,
    val dynasty: String,
    val body: String,
    val fromAsset: Boolean,
)

/**
 * 每日一诗 · 选诗供应口（纯 JVM，零 Compose / 零 Activity 依赖，便于单测断言确定性）。
 *
 * 〔为什么放 help/poem〕语料读取统一走唯一门面 [DataAssets]（包优先 → 内置 → 缺件 null，
 * 不抛 FileNotFoundException）；选诗规则与兜底诗收口在本对象，书架卡片只负责渲染，不自己解析 TSV。
 *
 * 〔确定性口径〕同一天（公历年 + 年内日序）多次打开必须选出同一首：种子由 year 与 dayOfYear
 * 派生，不混入时分秒；候选表为空 / 解析异常 / 资产缺件时一律回落到内置兜底诗，绝不空白、不 TODO。
 *
 * 〔缺件兜底〕
 *  - `poetry/poetry_shi.tsv` 读不到或零有效行 → 退读 `poetry/poetry_index.tsv`；
 *  - 两路都空 / 解析抛错 → [FALLBACK_POEM]（唐·李白《静夜思》），作者 / 朝代 / 正文齐全。
 */
object DailyPoemProvider {

    /** 七言 / 五言诗目次（含作者、朝代猜测、正文句段）。 */
    private const val SHI_TSV = "poetry/poetry_shi.tsv"

    /** 全量诗词索引（无朝代列）：shi 目次缺件时的第二路来源。 */
    private const val INDEX_TSV = "poetry/poetry_index.tsv"

    /** 兜底诗：语料整体缺件 / 解析失败时展示，作者、朝代、正文齐全，不空白。 */
    private val FALLBACK_POEM = DailyPoem(
        title = "静夜思",
        author = "李白",
        dynasty = "唐",
        body = "床前明月光，疑是地上霜。举头望明月，低头思故乡。",
        fromAsset = false,
    )

    /**
     * 取当日诗。默认按设备当前时间；测试可注入 year / dayOfYear 校验确定性。
     *
     * 缺数据时的确定性表现：候选表为空 → 兜底诗；任一步异常被 runCatching 兜住，不向 UI 抛。
     */
    fun today(now: Long = System.currentTimeMillis()): DailyPoem {
        val calendar = Calendar.getInstance().apply { timeInMillis = now }
        val year = calendar.get(Calendar.YEAR)
        val dayOfYear = calendar.get(Calendar.DAY_OF_YEAR)
        val candidates = loadCandidates()
        val picked = pick(candidates, year, dayOfYear) ?: return FALLBACK_POEM
        return DailyPoem(
            title = picked.title.ifBlank { picked.body.substringBefore('，').substringBefore('。') },
            author = picked.author,
            dynasty = picked.dynasty,
            body = picked.body,
            fromAsset = true,
        )
    }

    /** 内置兜底诗：卡片首帧 / 语料缺件时的保底展示，作者、朝代、正文齐全。 */
    fun fallback(): DailyPoem = FALLBACK_POEM

    /** 内部候选行：解析后只保留选诗真正用到的字段。 */
    private data class Candidate(
        val title: String,
        val author: String,
        val dynasty: String,
        val body: String,
    )

    /**
     * 确定性选一首：种子 = 年 × 1000 + 年内日序；取模落在候选表内。
     * 同一 (year, dayOfYear) 恒得同一首；空表返 null 由调用方落兜底。
     */
    // Candidate 是对象私有类型；选诗口只在本对象内调用，收口为 private，不向外暴露私有类型。
    private fun pick(candidates: List<Candidate>, year: Int, dayOfYear: Int): Candidate? {
        if (candidates.isEmpty()) return null
        val seed = (year.toLong() * 1000L + dayOfYear.toLong()).and(0x7FFFFFFF).toInt()
        return candidates[seed % candidates.size]
    }

    /** 两路目次依次解析；全部失败返空表，由 [today] 落兜底诗。 */
    private fun loadCandidates(): List<Candidate> {
        parseShi(DataAssets.readText(SHI_TSV))?.let { if (it.isNotEmpty()) return it }
        parseIndex(DataAssets.readText(INDEX_TSV))?.let { if (it.isNotEmpty()) return it }
        return emptyList()
    }

    /** 解析 shi 目次：列序 id/book/start_line/end_line/char_offset/genre/title/author/tune/first_line/char_count/dynasty/src。 */
    private fun parseShi(text: String?): List<Candidate>? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val out = ArrayList<Candidate>(512)
            text.lineSequence().forEach { line ->
                if (line.isBlank() || line.startsWith('#')) return@forEach
                val col = line.split('\t')
                if (col.size < 10) return@forEach
                val body = col[9].trim()
                if (body.isBlank()) return@forEach
                out += Candidate(
                    title = col[6].trim(),
                    author = col[7].trim(),
                    dynasty = col.getOrNull(11).orEmpty().trim(),
                    body = body,
                )
            }
            out
        }.getOrNull()
    }

    /** 解析全量索引：列序 id/book/genre/title/author/tune/first_line/src（无朝代列）。 */
    private fun parseIndex(text: String?): List<Candidate>? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val out = ArrayList<Candidate>(512)
            text.lineSequence().forEach { line ->
                if (line.isBlank() || line.startsWith('#')) return@forEach
                val col = line.split('\t')
                if (col.size < 7) return@forEach
                val body = col[6].trim()
                if (body.isBlank()) return@forEach
                out += Candidate(
                    title = col[3].trim(),
                    author = col[4].trim(),
                    dynasty = "",
                    body = body,
                )
            }
            out
        }.getOrNull()
    }
}
