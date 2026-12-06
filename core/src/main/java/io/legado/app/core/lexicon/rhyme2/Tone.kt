package io.legado.app.core.lexicon.rhyme2

/**
 * 中古四声归类；[INVALID] 表示调类无法判定。
 *
 * 对照口径：中古平、上、去、入四声。现代普通话无入声（旧入声字派入阴平、阳平、
 * 上、去），故现代调值映射永不产出 [RU]；需判入声时回平水韵入声目另查。
 */
enum class Tone2 {
    PING, SHANG, QU, RU, INVALID;

    companion object {

        /** 中古四声字面归类；空串与表外写法一律 [INVALID]。 */
        fun classify(raw: String): Tone2 = when (raw.trim()) {
            "平", "平声" -> PING
            "上", "上声" -> SHANG
            "去", "去声" -> QU
            "入", "入声" -> RU
            else -> INVALID
        }

        /**
         * 现代汉语调值映射：1 阴平、2 阳平归平；3 上声；4 去声；其余返 [INVALID]。
         * 现代音系无入声，本函数不提供 RU 出口。
         */
        fun modernOf(tone: Int): Tone2 = when (tone) {
            1, 2 -> PING
            3 -> SHANG
            4 -> QU
            else -> INVALID
        }
    }
}
