package io.legado.app.help.audio.bgm

/**
 * D26 推演 BGM 五段资产键位常量。
 *
 * 五段片段表：docs/落文-规格切片/切片-22-推演BGM.md:39 至
 * docs/落文-规格切片/切片-22-推演BGM.md:43。
 * 批 0 边界：资产缺失是常态，键位先登记；静音占位接入与逐条降级在批 1
 * （docs/路线-D26-推演BGM.md:203 至 docs/路线-D26-推演BGM.md:206）。
 */
object BgmAssetKeys {
    /** 鼓点低音节：部署 / 行军基底（docs/落文-规格切片/切片-22-推演BGM.md:39）。 */
    const val DRUM_BASS = "bgm.drum_bass"

    /** 琵琶扫弦急奏：交战爆发（docs/落文-规格切片/切片-22-推演BGM.md:40）。 */
    const val PIPA_SCRATCH = "bgm.pipa_scratch"

    /** 箫声悠远：战后 / 收尾（docs/落文-规格切片/切片-22-推演BGM.md:41）。 */
    const val XIAO_ECHO = "bgm.xiao_echo"

    /** 二胡急促短弓：行军加速（docs/落文-规格切片/切片-22-推演BGM.md:42）。 */
    const val ERHU_SHORT_BOW = "bgm.erhu_short_bow"

    /** 大提琴拨弦：败方收束（docs/落文-规格切片/切片-22-推演BGM.md:43）。 */
    const val CELLO_PIZZICATO = "bgm.cello_pizzicato"

    /** 五键全表，供遍历与计数断言；只追加既有键，不改名（docs/路线-D26-推演BGM.md:172）。 */
    val ALL: List<String> = listOf(
        DRUM_BASS,
        PIPA_SCRATCH,
        XIAO_ECHO,
        ERHU_SHORT_BOW,
        CELLO_PIZZICATO,
    )
}
