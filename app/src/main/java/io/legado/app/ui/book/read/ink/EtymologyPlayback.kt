package io.legado.app.ui.book.read.ink

/** 停顿时长：甲骨文出现后停顿 600ms（规格 §6；常量单源，UI 延时与单测都取此值）。 */
internal const val ETYMOLOGY_HOLD_MS: Long = 600L

/** 单段形变时长：两时代字形 PathMorph 过渡 400ms（规格 §6）。 */
internal const val ETYMOLOGY_MORPH_MS: Long = 400L

/** 回放相位：停顿驻留 → 向下一时代形变 → 末段收束。 */
internal enum class EtymologyPhase {
    /** 当前字形静止驻留（出现 / 形变落位后）。 */
    HOLD,

    /** 当前字形正向下一时代字形形变（PathMorph 插值段）。 */
    MORPH,

    /** 五时代全部播完，收束在楷书。 */
    DONE,
}

/**
 * 字源回放状态机（纯逻辑，不持 Compose / 协程 / Android；时间推进由 UI 层延时驱动）。
 *
 * 序列（规格 §6）：甲骨文出现 → 停顿 [ETYMOLOGY_HOLD_MS] → 金文淡入并变形过渡态
 * → 停顿 → 小篆 → 隶书 → 楷书；每段形变 [ETYMOLOGY_MORPH_MS]。
 *
 * 不变式：
 *  - [stage] 恒落在 [0, glyphCount)；空表恒 0 且 [finished] 为真，不除零、不抛异常；
 *  - [advance] 是时钟拍节：HOLD 拍进 MORPH，MORPH 拍进下一阶段 HOLD；
 *  - [skipStage] 手势快进：跳过当前停顿 / 形变，直接落下一阶段起点；
 *  - [stepBack] 手势慢看：回上一阶段起点，夹到 0 不回绕；
 *  - [replay] 从头复位到甲骨文。
 */
internal class EtymologyPlayback(
    /** 可播字形数；契约为 5，空表兜底传 0。 */
    val glyphCount: Int,
    val holdMs: Long = ETYMOLOGY_HOLD_MS,
    val morphMs: Long = ETYMOLOGY_MORPH_MS,
) {
    /** 当前阶段下标（0 = 甲骨文，4 = 楷书）。 */
    var stage: Int = 0
        private set

    /** 当前相位。 */
    var phase: EtymologyPhase = EtymologyPhase.HOLD
        private set

    /** 是否播完（落楷书驻留态）。 */
    var finished: Boolean = false
        private set

    init {
        if (glyphCount <= 0) {
            phase = EtymologyPhase.DONE
            finished = true
        }
    }

    /** 时钟推进一步：HOLD → MORPH；MORPH → 下一阶段 HOLD（末段 → DONE）。 */
    fun advance() {
        if (finished || glyphCount <= 0) return
        when (phase) {
            EtymologyPhase.HOLD -> phase = EtymologyPhase.MORPH
            EtymologyPhase.MORPH -> moveToNext()
            EtymologyPhase.DONE -> finished = true
        }
    }

    /** 手势快进：跳过当前阶段，直接落下一阶段起点；末段直接收束。 */
    fun skipStage() {
        if (finished || glyphCount <= 0) return
        if (stage >= glyphCount - 1) {
            finish()
        } else {
            stage += 1
            phase = EtymologyPhase.HOLD
        }
    }

    /** 手势慢看：回上一阶段起点；已在首段钉住，不回绕。 */
    fun stepBack() {
        if (glyphCount <= 0) return
        stage = (stage - 1).coerceAtLeast(0)
        phase = EtymologyPhase.HOLD
        finished = false
    }

    /** 重播：复位到甲骨文驻留态。 */
    fun replay() {
        if (glyphCount <= 0) {
            phase = EtymologyPhase.DONE
            finished = true
            return
        }
        stage = 0
        phase = EtymologyPhase.HOLD
        finished = false
    }

    private fun moveToNext() {
        if (stage >= glyphCount - 1) {
            finish()
        } else {
            stage += 1
            phase = EtymologyPhase.HOLD
        }
    }

    private fun finish() {
        stage = (glyphCount - 1).coerceAtLeast(0)
        phase = EtymologyPhase.DONE
        finished = true
    }
}
