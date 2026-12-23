package io.legado.app.core.index.toc.nav

/**
 * 目录定位纯规则内核：按章序或标题模糊匹配；匹配不到回落最近条目。
 *
 * 为什么归 core/index：命中打分与就近回落是给定扁平条目表与查询词后的纯规则，可在纯 JVM 下
 * 单测；本件不读时钟 / 网络、不调搜索链路，不引用平台包与视觉层包。检索词归一归
 * `core/search` 链路，本件只做目录内浅匹配。
 *
 * 〔口径冻结〕
 * - 章序定位：表内存在即命中；不存在回落位次最近条目（章序差值绝对值最小，同差取靠前）。
 * - 标题匹配两档：归一后全等 [MatchKind.Exact]；互为包含 [MatchKind.Contains]；都不中回落
 *   相似度最高条目，全零回落首条。归一 = trim + 小写 + 去空白与常见标点，不走区域性大小写规则。
 * - 空表 → [LocateResult.EmptyCatalog]；空查询词 → [LocateResult.EmptyCatalog]，不猜默认条。
 * - 回落条目仍出章序与标题，附回落原因；禁 `null` 兜底、禁抛运行时异常。
 */
object TocLocate {

    /** 命中档位：全等 / 包含；回落条目不记命中档。 */
    enum class MatchKind {
        Exact,
        Contains,
    }

    /** 定位封闭结果：命中 / 回落最近 / 空目录 三态互斥，禁 `null`。 */
    sealed interface LocateResult {
        /**
         * 命中条目。
         *
         * @param index 表内 0 起始下标。
         * @param chapterNo 命中章序。
         * @param title 命中标题原文。
         * @param match 命中档位。
         */
        data class Found(
            val index: Int,
            val chapterNo: Int,
            val title: String,
            val match: MatchKind,
        ) : LocateResult

        /**
         * 回落最近条目：未命中查询，[index] 为兜底条目下标；[reason] 记回落依据。
         */
        data class Fallback(
            val index: Int,
            val chapterNo: Int,
            val title: String,
            val reason: String,
        ) : LocateResult

        /** 空目录 / 空查询态：上层必须走空态分支。 */
        data class EmptyCatalog(val reason: String) : LocateResult
    }

    /** 标题归一：trim + 小写 + 剔空白标点；全角不归并（归一口径与搜索链路对齐留接线层）。 */
    private fun normalize(raw: String): String {
        val stripped = PUNCT.replace(raw.trim(), "")
        return stripped.lowercase()
    }

    private val PUNCT = Regex("[\\s，。！？、：；“”‘’《》〈〉「」『』·…—\\-_（）()\\[\\]【】]+")

    /** 按章序定位；越序回落位次最近条目。 */
    fun byChapterNo(items: List<TocCursor.NavChapter>, chapterNo: Int): LocateResult {
        if (items.isEmpty()) return LocateResult.EmptyCatalog("目录为空：无条目可按章序定位")
        val direct = items.indexOfFirst { it.chapterNo == chapterNo }
        if (direct >= 0) {
            val item = items[direct]
            return LocateResult.Found(direct, item.chapterNo, item.title, MatchKind.Exact)
        }
        val nearest = items.indices.minByOrNull { kotlin.math.abs(items[it].chapterNo - chapterNo) }!!
        val item = items[nearest]
        return LocateResult.Fallback(
            index = nearest,
            chapterNo = item.chapterNo,
            title = item.title,
            reason = "章序 $chapterNo 不在目录内，回落位次最近条目章序 ${item.chapterNo}",
        )
    }

    /** 按标题模糊匹配；先全等后包含，均不中回落相似度最高条目。 */
    fun byTitle(items: List<TocCursor.NavChapter>, query: String): LocateResult {
        if (items.isEmpty()) return LocateResult.EmptyCatalog("目录为空：无条目可按标题定位")
        if (query.isBlank()) return LocateResult.EmptyCatalog("查询标题为空：不猜默认条目")

        val q = normalize(query)
        val exact = items.indexOfFirst { normalize(it.title) == q }
        if (exact >= 0) {
            val item = items[exact]
            return LocateResult.Found(exact, item.chapterNo, item.title, MatchKind.Exact)
        }

        val contains = items.indexOfFirst {
            val t = normalize(it.title)
            t.isNotEmpty() && (q in t || t in q)
        }
        if (contains >= 0) {
            val item = items[contains]
            return LocateResult.Found(contains, item.chapterNo, item.title, MatchKind.Contains)
        }

        val scored = items.mapIndexed { index, item -> index to similarity(normalize(item.title), q) }
        val best = scored.maxByOrNull { it.second }!!
        val item = items[best.first]
        return if (best.second > 0.0) {
            LocateResult.Fallback(
                index = best.first,
                chapterNo = item.chapterNo,
                title = item.title,
                reason = "标题无全等 / 包含命中，回落字符相似度最高条目「${item.title}」",
            )
        } else {
            LocateResult.Fallback(
                index = 0,
                chapterNo = items[0].chapterNo,
                title = items[0].title,
                reason = "标题与查询无公共字符，回落首条「${items[0].title}」",
            )
        }
    }

    /** 字符集合交并比；空串对空串记 0。 */
    private fun similarity(a: String, b: String): Double {
        if (a.isEmpty() || b.isEmpty()) return 0.0
        val union = a.toSet().union(b.toSet()).size
        return if (union == 0) 0.0 else a.toSet().intersect(b.toSet()).size.toDouble() / union
    }
}
