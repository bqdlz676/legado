package io.legado.app.core.a2.dash2

/**
 * 破折与连字内核：破折号 / 间隔号 / 省略号规范化、连字 `--`→`——`、重复标点压缩、非法标注。
 *
 * 为什么逐串探测而不是正则：纯字符扫描自实现，不引三方库与正则引擎；
 * 同一字形的连续 run 一次性测长，按串长分档处理，避免逐字符重复回扫。
 *
 * 纯计算：不读文件、不碰线程、不持全局可变状态；所有中间状态都是方法内局部量。
 */
object DashNormalizer2 {

    /**
     * 规范化入口。
     *
     * 扫描顺序即字符序；破折成对、间隔归一字形、省略成对、句末重复压两枚；
     * 丢弃多余字符记钳制，语境补足记推定，空串 / 纯空白判非法。
     */
    fun normalize(text: String): DashReport2 {
        if (text.isBlank()) {
            return DashReport2(
                normalized = "",
                rewrites = emptyList(),
                dashPairs = 0,
                interpuncts = 0,
                ellipses = 0,
                compressedRuns = 0,
                mark = DashMark2.INVALID,
                invalid = true,
            )
        }

        val out = StringBuilder(text.length)
        val rewrites = mutableListOf<DashRewrite2>()
        var dashPairs = 0
        var interpuncts = 0
        var ellipses = 0
        var compressedRuns = 0
        var assumed = false
        var clamped = false

        var i = 0
        val n = text.length
        while (i < n) {
            val c = text[i]

            // 连字符串：单连字符保留；双连字补成对破折；超长串钳为一对。
            if (c == '-') {
                var j = i
                while (j < n && text[j] == '-') j++
                val run = j - i
                when {
                    run == 1 -> out.append('-')
                    run == 2 -> {
                        out.append("——")
                        dashPairs++
                        rewrites += DashRewrite2(
                            index = i, kind = DashKind2.EM_DASH, raw = "--", fixed = "——",
                            dropped = 0, reason = "连字双连字符补为成对破折号",
                        )
                    }
                    else -> {
                        out.append("——")
                        dashPairs++
                        val dropped = run - 2
                        clamped = true
                        rewrites += DashRewrite2(
                            index = i, kind = DashKind2.EM_DASH, raw = "-".repeat(run), fixed = "——",
                            dropped = dropped, reason = "超长连字符串钳制为一对破折号",
                        )
                    }
                }
                i = j
                continue
            }

            // 破折号串：单枚补足成对；双枚保留；超长串压缩为一对。
            if (c == '—') {
                var j = i
                while (j < n && text[j] == '—') j++
                val run = j - i
                when {
                    run == 1 -> {
                        out.append("——")
                        dashPairs++
                        assumed = true
                        rewrites += DashRewrite2(
                            index = i, kind = DashKind2.EM_DASH, raw = "—", fixed = "——",
                            dropped = 0, reason = "单破折号补足成对",
                        )
                    }
                    run == 2 -> {
                        out.append("——")
                        dashPairs++
                    }
                    else -> {
                        out.append("——")
                        dashPairs++
                        val dropped = run - 2
                        clamped = true
                        rewrites += DashRewrite2(
                            index = i, kind = DashKind2.EM_DASH, raw = "—".repeat(run), fixed = "——",
                            dropped = dropped, reason = "超长破折号串压缩为一对",
                        )
                    }
                }
                i = j
                continue
            }

            // 间隔号异写归一中点。
            if (DashGlyph2.isInterpunct(c)) {
                out.append(DashGlyph2.canonicalInterpunct())
                interpuncts++
                rewrites += DashRewrite2(
                    index = i, kind = DashKind2.INTERPUNCT, raw = c.toString(), fixed = "·",
                    dropped = 0, reason = "间隔号异写归一中点",
                )
                i++
                continue
            }

            // 英文句点串：三点及以上补成对省略号；一两点保留。
            if (c == '.') {
                var j = i
                while (j < n && text[j] == '.') j++
                val run = j - i
                if (run >= 3) {
                    out.append("……")
                    ellipses++
                    rewrites += DashRewrite2(
                        index = i, kind = DashKind2.ELLIPSIS, raw = ".".repeat(run), fixed = "……",
                        dropped = 0, reason = "三点省略号补为成对省略号",
                    )
                } else {
                    for (k in i until j) out.append('.')
                }
                i = j
                continue
            }

            // 省略号串：单枚补足成对；多枚压缩为成对。
            if (c == '…') {
                var j = i
                while (j < n && text[j] == '…') j++
                val run = j - i
                if (run == 1) {
                    out.append("……")
                    ellipses++
                    assumed = true
                    rewrites += DashRewrite2(
                        index = i, kind = DashKind2.ELLIPSIS, raw = "…", fixed = "……",
                        dropped = 0, reason = "单省略号补足成对",
                    )
                } else {
                    out.append("……")
                    ellipses++
                    val dropped = run - 2
                    clamped = true
                    rewrites += DashRewrite2(
                        index = i, kind = DashKind2.ELLIPSIS, raw = "…".repeat(run), fixed = "……",
                        dropped = dropped, reason = "超长省略号串压缩为成对",
                    )
                }
                i = j
                continue
            }

            // 句末重复标点：超上限压缩为两枚，多余字符丢弃。
            if (DashGlyph2.isTerminalRepeat(c)) {
                var j = i
                while (j < n && text[j] == c) j++
                val run = j - i
                if (run > DashGlyph2.REPEAT_CAP) {
                    repeat(DashGlyph2.REPEAT_CAP) { out.append(c) }
                    val dropped = run - DashGlyph2.REPEAT_CAP
                    clamped = true
                    compressedRuns++
                    rewrites += DashRewrite2(
                        index = i, kind = DashKind2.REPEAT_PUNCT,
                        raw = c.toString().repeat(run), fixed = c.toString().repeat(DashGlyph2.REPEAT_CAP),
                        dropped = dropped, reason = "句末重复标点压缩为两枚",
                    )
                } else {
                    for (k in i until j) out.append(c)
                }
                i = j
                continue
            }

            out.append(c)
            i++
        }

        val mark = when {
            clamped -> DashMark2.CLAMPED
            assumed -> DashMark2.ASSUMED
            else -> DashMark2.PLAIN
        }

        return DashReport2(
            normalized = out.toString(),
            rewrites = rewrites,
            dashPairs = dashPairs,
            interpuncts = interpuncts,
            ellipses = ellipses,
            compressedRuns = compressedRuns,
            mark = mark,
            invalid = false,
        )
    }
}
