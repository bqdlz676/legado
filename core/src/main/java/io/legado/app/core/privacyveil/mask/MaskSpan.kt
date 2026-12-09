package io.legado.app.core.privacyveil.mask

/**
 * 遮蔽区间（半开 [start, end)），下标以码点为单位而非 char：避免把代理对字符拦腰截断。
 *
 * 为什么用码点下标：源串可能含全角字、emoji、 surrogate pair；按 char 切分会把一个
 * 码点劈成两半，遮蔽后留下半截乱码。区间语义与 [StringBuilder.appendCodePoint] 的码点口径一致。
 *
 * @param start 被遮蔽首码点下标（含）
 * @param end 被遮蔽末码点下标（不含）
 */
data class MaskSpan(val start: Int, val end: Int)
