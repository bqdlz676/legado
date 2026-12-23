package io.legado.app.core.host.magnolblank

/**
 * 玉兰纹空态分诊状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：瓣数、花数负值落 Failed；瓣数为零且花数为零落 DOUBLE_BLANK（Degraded）；
 * 瓣数为零落 PETAL_ZERO，花数为零落 FLOWER_ZERO，花径 ≤0 落 DIAMETER_INVALID；三者皆非零落 Ready。
 * 分诊只出稳定文案键与建议键，不绑死字面提示语。nowMs 仅入参透传，不取系统时钟。
 */
class MagnolblankHost {

    var state: BlankResolution = defaultResolution()
        private set

    var stage: BlankStage = BlankStage.Empty
        private set

    var reasonCode: Int = 0
        private set

    var lastMark: BlankMark = BlankMark.NONE
        private set

    var lastHint: String = ""
        private set

    var stats: MagnolblankStats = MagnolblankStats.Empty
        private set

    fun dispatch(event: BlankEvent): BlankResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResolution {
        if (e.petalCount < 0 || e.flowerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            lastHint = "magnolblank-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0 && e.flowerCount == 0) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1, doubleBlankCount = stats.doubleBlankCount + 1)
            lastMark = BlankMark.DOUBLE_BLANK
            lastHint = "magnolblank-double-blank"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DOUBLE_BLANK, messageKey = "magnolblank-double-blank",
                adviceKey = "magnolblank-advice-both", resolved = false,
                petalCount = 0, flowerDiameter = e.flowerDiameter, flowerCount = 0, hitCode = CODE_DOUBLE,
            )
            stage = BlankStage.Degraded
            return state
        }
        if (e.petalCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, petalZeroCount = stats.petalZeroCount + 1)
            lastMark = BlankMark.PETAL_ZERO
            lastHint = "magnolblank-petal-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.PETAL_ZERO, messageKey = "magnolblank-petal-zero",
                adviceKey = "magnolblank-advice-set-petal", resolved = false,
                petalCount = 0, flowerDiameter = e.flowerDiameter, flowerCount = e.flowerCount,
                hitCode = CODE_PETAL_ZERO,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerCount == 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, flowerZeroCount = stats.flowerZeroCount + 1)
            lastMark = BlankMark.FLOWER_ZERO
            lastHint = "magnolblank-flower-zero"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.FLOWER_ZERO, messageKey = "magnolblank-flower-zero",
                adviceKey = "magnolblank-advice-set-flower", resolved = false,
                petalCount = e.petalCount, flowerDiameter = e.flowerDiameter, flowerCount = 0,
                hitCode = CODE_FLOWER_ZERO,
            )
            stage = BlankStage.Empty
            return state
        }
        if (e.flowerDiameter <= 0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1, diameterInvalidCount = stats.diameterInvalidCount + 1)
            lastMark = BlankMark.DIAMETER_INVALID
            lastHint = "magnolblank-diameter-invalid"
            reasonCode = 0
            state = BlankResolution(
                reason = BlankReason.DIAMETER_INVALID, messageKey = "magnolblank-diameter-invalid",
                adviceKey = "magnolblank-advice-check-diameter", resolved = false,
                petalCount = e.petalCount, flowerDiameter = e.flowerDiameter, flowerCount = e.flowerCount,
                hitCode = CODE_DIAMETER_INVALID,
            )
            stage = BlankStage.Empty
            return state
        }
        stats = stats.copy(readyCount = stats.readyCount + 1)
        lastMark = BlankMark.NONE
        lastHint = ""
        reasonCode = 0
        state = BlankResolution(
            reason = BlankReason.NONE, messageKey = "magnolblank-none",
            adviceKey = "magnolblank-advice-none", resolved = true,
            petalCount = e.petalCount, flowerDiameter = e.flowerDiameter, flowerCount = e.flowerCount,
            hitCode = CODE_NONE,
        )
        stage = BlankStage.Ready
        return state
    }

    private fun onReset(): BlankResolution {
        state = defaultResolution()
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.NONE
        lastHint = ""
        return state
    }

    private fun defaultResolution(): BlankResolution = BlankResolution(
        reason = BlankReason.NONE, messageKey = "", adviceKey = "", resolved = false,
        petalCount = 0, flowerDiameter = 0, flowerCount = 0, hitCode = CODE_NONE,
    )

    companion object {
        const val CODE_INVALID_INPUT = 1
        const val CODE_NONE = 0
        const val CODE_PETAL_ZERO = 1
        const val CODE_DIAMETER_INVALID = 2
        const val CODE_FLOWER_ZERO = 3
        const val CODE_DOUBLE = 4
    }
}
