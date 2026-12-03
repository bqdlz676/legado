package io.legado.app.core.text.layout.ladder

/**
 * 标题装饰阶梯四档：卷 / 篇 / 章 / 节，depth 1..4；depth 越小题级越高、字号越大。
 *
 * 〔分工口径〕本枚举只承担阶梯档位与层级序；另页、右页等版式硬规则归 heading 包，
 * 本层不背，避免两处各判一遍出现不一致。
 */
enum class HeadingLevel(val depth: Int) {
    /** 卷：最高档，双线框加大字。 */
    VOLUME(1),

    /** 篇：次高档，单线加中字。 */
    BOOK(2),

    /** 章：第三档，只靠字号差与上间距区分。 */
    CHAPTER(3),

    /** 节：最低档，几乎与正文同。 */
    SECTION(4);

    companion object {

        private val BY_DEPTH: Map<Int, HeadingLevel> = values().associateBy { it.depth }

        /**
         * 按 depth 落档；越界钳到 1..4 并置 [LevelResolution.clamped]。
         *
         * 为什么不抛异常：坏 depth 是上游解析噪音，拖垮整条分页链路的代价远大于钳档落版。
         */
        fun depthOf(depth: Int): LevelResolution {
            BY_DEPTH[depth]?.let { return LevelResolution(it) }
            val clampedDepth = depth.coerceIn(1, 4)
            return LevelResolution(BY_DEPTH.getValue(clampedDepth), clamped = true)
        }

        /**
         * 按名字或数字串解码；未知档位回落 [SECTION] 并置 [LevelResolution.invalid]。
         *
         * 〔口径〕名字匹配忽略大小写；数字串转 depth 走 [depthOf]，越界记 clamped 不记 invalid；
         * 空串、非名非数才记 invalid。
         */
        fun decode(token: String?): LevelResolution {
            val raw = token?.trim().orEmpty()
            if (raw.isEmpty()) return LevelResolution(SECTION, invalid = true)
            values().firstOrNull { it.name.equals(raw, ignoreCase = true) }?.let {
                return LevelResolution(it)
            }
            raw.toIntOrNull()?.let { return depthOf(it) }
            return LevelResolution(SECTION, invalid = true)
        }
    }
}

/**
 * 档位解析回执：落定档位 + 两个坏输入标记，二者可同时成立（数字越界既钳档又记坏）。
 *
 * @property level 落定档位；clamped 时为边界档，invalid 时为 [HeadingLevel.SECTION]。
 * @property clamped 原始 depth 越界被钳到 1..4。
 * @property invalid 输入档位无法识别，已回落 SECTION。
 */
data class LevelResolution(
    val level: HeadingLevel,
    val clamped: Boolean = false,
    val invalid: Boolean = false,
)
