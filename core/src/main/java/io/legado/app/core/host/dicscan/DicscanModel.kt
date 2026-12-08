package io.legado.app.core.host.dicscan

/**
 * 正文扫描取词模型（纯 JVM 纯数据，不持有 UI / 平台类型；本包独立声明，不引用其他 host 包）。
 *
 * 口径：给定一段正文与光标下标，向光标前、后各取 1..N 个成字词（字母 / 数字 / 汉字），
 * 标点与空白在切词处切断；越界下标由宿主判为非法，不做静默兜底。
 */

/** 候选词相对光标的方向：光标之前 / 光标之后。 */
enum class ScanSide {
    Before,
    After,
}

/**
 * 一条扫描候选。
 *
 * @property word 去标点后的词面；长度 1..窗口上限。
 * @property side 候选来自光标哪一侧。
 * @property startIndex 词面在原文中的起始下标（越界截断后仍可回源）。
 * @property length 词面长度，与 [word] 长度一致。
 */
data class ScanCandidate(
    val word: String,
    val side: ScanSide,
    val startIndex: Int,
    val length: Int,
)

/**
 * 扫描事件回执集合。
 * 为什么动作与回执分开承载：Probe 描述入参与光标、Result 只带回候选表，链路两端各取所需不混读。
 */
sealed interface ScanEvent {

    /** 输入一次扫描：正文 [text] 与光标下标 [caret]。 */
    data class Probe(
        val text: String,
        val caret: Int,
    ) : ScanEvent

    /** 扫描结果回执：候选只读表。 */
    data class Result(
        val candidates: List<ScanCandidate>,
    ) : ScanEvent
}
