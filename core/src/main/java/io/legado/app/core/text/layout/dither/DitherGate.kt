package io.legado.app.core.text.layout.dither

/**
 * 抖动区域开关：按版面区域与内容类型决定是否施加抖动。
 *
 * 〔为什么按区域关掉〕抖动颗粒会打碎笔画边缘；正文文字一旦被抖动，字口发毛、
 * 可读性下降，故文字区关闭；渐变与绢帛底纹存在色带，颗粒需要保留，故开启。
 * 〔未知口径〕识别不出的区域默认关闭并标 [GateStatus.UNKNOWN]，宁可不抖也不在文字上冒颗粒。
 * 本件只给开关裁决，不回写像素。
 */
object DitherGate {

    /**
     * 裁决某区域是否抖动。
     *
     * @param region 版面区域。
     * @param kind 区域内内容类型；与区域不一致时以内容类型为准收紧。
     */
    fun gate(region: Region, kind: ContentKind): GateResult {
        if (region == Region.UNKNOWN) {
            return GateResult(region, kind, enabled = false, status = GateStatus.UNKNOWN)
        }
        if (region == Region.BODY_TEXT) {
            return GateResult(region, kind, enabled = false, status = GateStatus.OFF)
        }
        // 渐变 / 图片区默认开启，但内容被识别成文字时仍收紧关闭。
        val on = kind != ContentKind.TEXT && kind != ContentKind.UNKNOWN
        return GateResult(region, kind, enabled = on, status = if (on) GateStatus.ON else GateStatus.OFF)
    }
}

/** 版面区域：正文文字、渐变过渡、图片、未识别。 */
enum class Region {
    /** 正文文字区：笔画边缘必须干净，关闭抖动。 */
    BODY_TEXT,

    /** 渐变过渡区：暖金 / 绢帛明暗易出色带，开启抖动。 */
    GRADIENT,

    /** 图片区：照片与底纹过渡处开启抖动。 */
    IMAGE,

    /** 未识别区域：默认关闭并标 unknown，待上层补分类。 */
    UNKNOWN,
}

/** 内容类型：用于在区域裁决后再收紧一道，防止文字混在渐变里被抖。 */
enum class ContentKind {
    /** 文字：笔画清晰优先，关闭抖动。 */
    TEXT,

    /** 渐变：连续明暗过渡，开启抖动。 */
    GRADIENT,

    /** 图片：位图内容，开启抖动。 */
    IMAGE,

    /** 未识别内容：按关闭处理。 */
    UNKNOWN,
}

/** 开关裁决状态：开启 / 关闭 / 未知区域关闭。 */
enum class GateStatus {
    /** 该区域允许抖动。 */
    ON,

    /** 该区域明确关闭抖动。 */
    OFF,

    /** 区域未识别，默认关闭。 */
    UNKNOWN,
}

/**
 * 一次区域裁决结果。
 *
 * @property region 入参区域。
 * @property kind 入参内容类型。
 * @property enabled 是否允许抖动。
 * @property status 裁决状态；[GateStatus.UNKNOWN] 表示区域未识别。
 */
data class GateResult(
    val region: Region,
    val kind: ContentKind,
    val enabled: Boolean,
    val status: GateStatus,
)
