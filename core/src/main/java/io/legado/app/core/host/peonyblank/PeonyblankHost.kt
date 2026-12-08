package io.legado.app.core.host.peonyblank

/**
 * 牡丹纹压印·空态巡检主机（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径（按优先级从上到下短路）：
 * 1. 瓣数、花径、层数任一为负先落 Failed。
 * 2. 瓣数为零：空态类别 [KIND_PETAL_ZERO]，文案键 peonyblank-petal-zero。
 * 3. 花径为零或超 [MAX_DIAMETER]：空态类别 [KIND_DIAMETER_INVALID]，文案键 peonyblank-diameter-invalid。
 * 4. 层数为零：空态类别 [KIND_LAYER_ZERO]，文案键 peonyblank-layer-zero。
 * 5. 瓣数为一：降级提示单瓣不成纹；参数齐备落 Ready。
 * 6. 纯 JVM，无平台依赖与协程；nowMs 仅入参透传；包间互不 import。
 */
class PeonyblankHost {

    /** 当前巡检结果（不可变，外部只读）。 */
    var state: BlankResult = BlankResult(
        emptyKind = KIND_NONE,
        copyKey = "",
        suggestion = "",
        petalCount = 0,
        flowerDiameter = 0,
        layerCount = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: BlankStage = BlankStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: BlankMark = BlankMark.READY
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: PeonyblankStats = PeonyblankStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口。 */
    fun dispatch(event: BlankEvent): BlankResult {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is BlankEvent.Inspect -> onInspect(event)
            BlankEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: BlankEvent.Inspect): BlankResult {
        if (e.petalCount < 0 || e.flowerDiameter < 0 || e.layerCount < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = BlankMark.INVALID
            reasonCode = CODE_INVALID_INPUT
            stage = BlankStage.Failed
            return state
        }
        if (e.petalCount == 0) {
            return settleEmpty(
                kind = KIND_PETAL_ZERO,
                mark = BlankMark.PETAL_ZERO,
                copyKey = "peonyblank-petal-zero",
                suggestion = "添瓣后再压牡丹纹",
                e = e,
            )
        }
        if (e.flowerDiameter == 0 || e.flowerDiameter > MAX_DIAMETER) {
            return settleEmpty(
                kind = KIND_DIAMETER_INVALID,
                mark = BlankMark.DIAMETER_INVALID,
                copyKey = "peonyblank-diameter-invalid",
                suggestion = "花径须在一至一千之间",
                e = e,
            )
        }
        if (e.layerCount == 0) {
            return settleEmpty(
                kind = KIND_LAYER_ZERO,
                mark = BlankMark.LAYER_ZERO,
                copyKey = "peonyblank-layer-zero",
                suggestion = "补一层花瓣再排纹",
                e = e,
            )
        }
        if (e.petalCount == 1) {
            state = BlankResult(
                emptyKind = KIND_NONE,
                copyKey = "peonyblank-single",
                suggestion = "单瓣不成纹，建议至少两瓣",
                petalCount = e.petalCount,
                flowerDiameter = e.flowerDiameter,
                layerCount = e.layerCount,
            )
            configured = true
            reasonCode = 0
            stats = stats.copy(
                singleCount = stats.singleCount + 1,
                petalTotal = stats.petalTotal + e.petalCount,
                diameterTotal = stats.diameterTotal + e.flowerDiameter,
                layerTotal = stats.layerTotal + e.layerCount,
            )
            lastMark = BlankMark.SINGLE
            stage = BlankStage.Degraded
            return state
        }

        state = BlankResult(
            emptyKind = KIND_NONE,
            copyKey = "",
            suggestion = "",
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            layerCount = e.layerCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(
            petalTotal = stats.petalTotal + e.petalCount,
            diameterTotal = stats.diameterTotal + e.flowerDiameter,
            layerTotal = stats.layerTotal + e.layerCount,
        )
        lastMark = BlankMark.READY
        stage = BlankStage.Ready
        return state
    }

    private fun settleEmpty(
        kind: Int,
        mark: BlankMark,
        copyKey: String,
        suggestion: String,
        e: BlankEvent.Inspect,
    ): BlankResult {
        state = BlankResult(
            emptyKind = kind,
            copyKey = copyKey,
            suggestion = suggestion,
            petalCount = e.petalCount,
            flowerDiameter = e.flowerDiameter,
            layerCount = e.layerCount,
        )
        configured = true
        reasonCode = 0
        stats = stats.copy(emptyCount = stats.emptyCount + 1)
        lastMark = mark
        stage = BlankStage.Empty
        return state
    }

    private fun onReset(): BlankResult {
        state = BlankResult(
            emptyKind = KIND_NONE,
            copyKey = "",
            suggestion = "",
            petalCount = 0,
            flowerDiameter = 0,
            layerCount = 0,
        )
        configured = false
        stage = BlankStage.Empty
        reasonCode = 0
        lastMark = BlankMark.READY
        return state
    }

    companion object {
        /** 非空态类别。 */
        const val KIND_NONE = 0

        /** 瓣数为零类别。 */
        const val KIND_PETAL_ZERO = 1

        /** 花径非法类别。 */
        const val KIND_DIAMETER_INVALID = 2

        /** 层数为零类别。 */
        const val KIND_LAYER_ZERO = 3

        /** 花径合法上限：与瓣面包同口径，超此值判非法空态。 */
        const val MAX_DIAMETER = 1000

        const val CODE_INVALID_INPUT = 1
    }
}
