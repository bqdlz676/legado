package io.legado.app.contrast.data

/** 单字字典条目（来源：assets/dict/char_dict_cn.tsv 子集，GL-031 每条带 source/confidence）。 */
data class DictEntry(
    val ch: String,
    val pinyin: String,
    val meaning: String,
    val source: String,
    val confidence: String,
)

/** 国名/朝代/今简称实体（用于「点晋→春秋晋国」的消歧）。year 负数=公元前。 */
data class StateEntity(
    val name: String,
    val kind: String,
    val start: Int,
    val end: Int,
    val capital: String,
    val today: String,
    val source: String,
    val confidence: String,
) {
    /** 区间文案：负数出「前」。 */
    fun spanLabel(): String {
        val s = if (start < 0) "前${-start}" else "$start"
        val e = if (end < 0) "前${-end}" else "$end"
        return "$s—$e"
    }
}

/** 纪年条目：鲁隐公元年 → 公元前722年 · 己未 · 羊。 */
data class EraEntry(
    val label: String,
    val state: String,
    val ruler: String,
    val yearBce: Int,
    val ganzhi: String,
    val zodiac: String,
    val source: String,
    val confidence: String,
)

/** 内置书。asset 是 assets 下的相对路径。 */
data class Book(
    val id: String,
    val title: String,
    val author: String,
    val era: String,
    val asset: String,
    val blurb: String,
)

/** 资产表解析器：纯函数，单测直接喂字符串（不依赖 Android）。 */
object SeedParsers {

    fun parseCharDict(text: String): Map<String, DictEntry> {
        val out = LinkedHashMap<String, DictEntry>()
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 5) continue
            out[p[0]] = DictEntry(p[0], p[1], p[2], p[3], p[4])
        }
        return out
    }

    fun parseStates(text: String): List<StateEntity> {
        val out = ArrayList<StateEntity>()
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 8) continue
            val start = p[2].toIntOrNull() ?: continue
            val end = p[3].toIntOrNull() ?: continue
            out.add(StateEntity(p[0], p[1], start, end, p[4], p[5], p[6], p[7]))
        }
        return out
    }

    fun parseEras(text: String): List<EraEntry> {
        val out = ArrayList<EraEntry>()
        for (raw in text.lineSequence()) {
            val line = raw.trimEnd('\r')
            if (line.isEmpty() || line.startsWith("#")) continue
            val p = line.split('\t')
            if (p.size < 8) continue
            val year = p[3].toIntOrNull() ?: continue
            out.add(EraEntry(p[0], p[1], p[2], year, p[4], p[5], p[6], p[7]))
        }
        return out
    }
}