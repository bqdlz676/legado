package io.legado.app.core.text.sortkey

/**
 * 汉字排序模式：音序 / 笔画 / 部首 / Unicode 码位。
 *
 * 〔缺键降级序〕某字在当前模式查不到键（缺拼音 / 缺笔画 / 缺部首）时，统一退到 [UNICODE]
 * 码位序，而不是跨退到另一字典键：
 * - 为什么不退到另一字典键：拼音、笔画、部首是三套互不相承的查字口径，缺笔画并不等于知道
 *   部首，硬跨兜底会把无依据的次序塞进结果，事后无法回源核对；
 * - 为什么最后落到 Unicode：码位序对任何字符都有定义，是唯一永不缺键的底兜；缺键条目再由
 *   键内 U+FFFD 段落到同模式末尾，不插到有键条目中间；
 * - [UNICODE] 自身即兜底层，不再降级。
 */
enum class SortMode {

    /** 音序：按拼音音节 → 声调 → 原字排；缺拼音落末尾段。 */
    PINYIN,

    /** 笔画：按逐字笔画数升序；缺笔画落末尾段。 */
    STROKE,

    /** 部首：按逐字部首序号升序；缺部首落末尾段。 */
    RADICAL,

    /** Unicode：按码位字典序排，任何字符都有定义，不产生降级。 */
    UNICODE,
    ;

    companion object {
        /** 解析枚举名；大小写敏感，未知名返回 `null`。 */
        fun fromName(name: String?): SortMode? = values().firstOrNull { it.name == name }
    }
}
