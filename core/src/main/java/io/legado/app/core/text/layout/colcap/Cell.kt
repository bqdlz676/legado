package io.legado.app.core.text.layout.colcap

/**
 * 格单位种类。
 *
 * 〔口径〕
 * - [FULL] 全角字：占 1 格；[HALF] 半角标点：占 0.5 格；
 *   [SMALL] 小字注：按可注入比例折算；[MARK] 圈点等记号：占 0。
 * - [UNKNOWN] 仅作兜底哨兵：调用方传入未识别种类时，归 [FULL] 并标 [Cell.assumed]，
 *   不把未识别种类带进当量累加。
 */
enum class CellKind { FULL, HALF, SMALL, MARK, UNKNOWN }

/**
 * 格单位：种类 + 注入比例，附脏值标记。
 *
 * 〔口径〕
 * - [invalid]：种类未识别，或比例越出合法区间，几何量不可信，只能按兜底口径参与累加。
 * - [assumed]：种类未知，已归全角兜底（未识别种类不允许按原样进列容量）。
 * - [clamped]：比例越出 (0,1]（记号类越出 [0,1]），已回落该种类默认比例。
 */
data class Cell(
    val kind: CellKind,
    val spanRatio: Double,
    val invalid: Boolean,
    val assumed: Boolean,
    val clamped: Boolean,
) {

    /** 折算成全角字当量：全角 1、半角 0.5、小字按比例、记号 0。 */
    val cells: Double
        get() = when (kind) {
            CellKind.FULL -> 1.0
            CellKind.HALF -> 0.5
            CellKind.SMALL -> spanRatio
            CellKind.MARK -> 0.0
            CellKind.UNKNOWN -> 1.0
        }

    companion object {

        /** 各种类默认注入比例：全角 1、半角 0.5、小字注 0.5、记号 0。 */
        private fun defaultRatio(kind: CellKind): Double = when (kind) {
            CellKind.FULL -> 1.0
            CellKind.HALF -> 0.5
            CellKind.SMALL -> 0.5
            CellKind.MARK -> 0.0
            CellKind.UNKNOWN -> 1.0
        }

        /**
         * 构造格单位。
         *
         * 未知种类：归 [CellKind.FULL]、比例回落 1.0，标 [invalid] 与 [assumed]。
         * 比例非法：非有限、越出 (0,1]（记号类越出 [0,1]）时回落该种类默认比例，
         * 标 [invalid] 与 [clamped]；不抛异常，避免单格脏值打断整列折算。
         */
        fun of(kind: CellKind, spanRatio: Double): Cell {
            if (kind == CellKind.UNKNOWN) {
                return Cell(CellKind.FULL, 1.0, invalid = true, assumed = true, clamped = false)
            }
            val finite = spanRatio.isFinite()
            val ratioOk = when (kind) {
                CellKind.MARK -> finite && spanRatio >= 0.0 && spanRatio <= 1.0
                else -> finite && spanRatio > 0.0 && spanRatio <= 1.0
            }
            if (!ratioOk) {
                return Cell(kind, defaultRatio(kind), invalid = true, assumed = false, clamped = true)
            }
            return Cell(kind, spanRatio, invalid = false, assumed = false, clamped = false)
        }
    }
}
