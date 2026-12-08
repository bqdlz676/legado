package io.legado.app.core.host.socketblank

import kotlin.math.isFinite

/**
 * 六种兜底情形的入口。
 *
 * 设计原则：任何坏输入都落成一个字段齐全的 BlankFallback；
 * 缺省几何量取 BlankDefault 标准小烛台值，原始坏值写进 raw 留痕。
 * 本类不抛异常、不返回 null，调用方拿到对象即可继续走台账流程。
 */
class SocketblankHost {

    /** 与形制包一致的工艺上限，用于识别极巨件。 */
    private val baseMax = 500.0
    private val shaftMax = 800.0
    private val socketMax = 120.0

    /** 极微下限：正但小于此值视为极微件。 */
    private val tinyMin = 1.0e-3

    /** 数值容差：贴零按零处理。 */
    private val eps = 1.0e-6

    /**
     * 按原始三元尺寸判定兜底情形。
     * 判定顺序：NaN → 零底盘 → 负立杆 → 极巨 → 极微 → 正常；
     * 顺序即优先级，先命中先归类，避免一个坏值同时解释成多种兜底。
     */
    fun resolve(baseD: Double, shaftH: Double, socketD: Double): BlankFallback {
        return when (kindOf(baseD, shaftH, socketD)) {
            BlankKind.ALL_NAN -> allNan()
            BlankKind.ZERO_BASE -> zeroBase()
            BlankKind.NEGATIVE_SHAFT -> negativeShaft()
            BlankKind.HUGE -> huge()
            BlankKind.TINY -> tiny()
            BlankKind.EMPTY -> empty()
            BlankKind.NORMAL -> BlankFallback(
                kind = BlankKind.NORMAL,
                recovered = false,
                baseD = baseD,
                shaftH = shaftH,
                socketD = socketD,
                raw = "",
                message = BlankReason.NORMAL
            )
        }
    }

    /**
     * 只判定情形标识，不回填尺寸。
     * 适用条件：上游先分流再决定是否取缺省值；判定与回填解耦，便于单测边界。
     */
    fun kindOf(baseD: Double, shaftH: Double, socketD: Double): BlankKind {
        // 参数全 NaN：任一非有限先归此类，算术入口拿到 NaN 没有继续判档位的意义。
        if (!baseD.isFinite() || !shaftH.isFinite() || !socketD.isFinite()) {
            return BlankKind.ALL_NAN
        }
        // 零座盘径：底盘无实体，优先于杆身问题判。
        if (baseD <= eps) {
            return BlankKind.ZERO_BASE
        }
        // 负立杆高：杆身方向非法。
        if (shaftH < 0.0) {
            return BlankKind.NEGATIVE_SHAFT
        }
        // 极巨：任一尺寸超工艺上限。
        if (baseD > baseMax || shaftH > shaftMax || socketD > socketMax) {
            return BlankKind.HUGE
        }
        // 极微：任一正尺寸低于下限，件小到失去台式烛台意义。
        if (baseD < tinyMin || shaftH < tinyMin || socketD < tinyMin) {
            return BlankKind.TINY
        }
        return BlankKind.NORMAL
    }

    /**
     * 批量兜底：逐件走 resolve 口径，单件情形不变。
     * 适用条件：脏数据批量入库；空列表返回空表，不抛异常。
     */
    fun resolveAll(inputs: List<Triple<Double, Double, Double>>): List<BlankFallback> {
        val out = ArrayList<BlankFallback>(inputs.size)
        for (item in inputs) {
            out.add(resolve(item.first, item.second, item.third))
        }
        return out
    }

    /** 全部兜底情形枚举，按定义顺序列出；NORMAL 为内部标记，不对外作坏输入展示。 */
    fun allKinds(): List<BlankKind> {
        return BlankKind.values().toList()
    }

    /** 情形中文标签回查；与枚举 label 保持一致，供报告表头使用。 */
    fun kindLabel(kind: BlankKind): String {
        return kind.label
    }

    /**
     * 生成单件兜底台账说明。
     * 正常件复述未兜底；兜底件写明情形与缺省尺寸，文字不参与后续判定。
     */
    fun describe(item: BlankFallback): String {
        if (!item.recovered) {
            return "正常：${item.message}"
        }
        return "兜底[${item.kind.label}]：${item.message}，缺省底盘${item.baseD}mm"
    }

    /** 判定该情形是否需要回落缺省尺寸；只有六类坏输入为 true。 */
    fun needsDefault(kind: BlankKind): Boolean {
        return kind != BlankKind.NORMAL
    }

    /** 判定是否为正常尺寸标记；与 recovered 标志互为对照口径。 */
    fun isNormal(kind: BlankKind): Boolean {
        return kind == BlankKind.NORMAL
    }

    /** 标准缺省三元组，供批量回填时统一取尺寸；与 BlankDefault 同源。 */
    fun defaultTriple(): Triple<Double, Double, Double> {
        return Triple(BlankDefault.BASE, BlankDefault.SHAFT, BlankDefault.SOCKET)
    }

    /** 批量说明：逐件生成台账文字，顺序与输入一致；空列表返回空表。 */
    fun describeAll(items: List<BlankFallback>): List<String> {
        return items.map { describe(it) }
    }

    /** 情形枚举总数：六类坏输入加内部 NORMAL 标记。 */
    fun kindCount(): Int {
        return allKinds().size
    }

    /** 六类坏输入标签列表；NORMAL 为内部标记，不列入对外兜底清单。 */
    fun fallbackKindLabels(): List<String> {
        return allKinds().filter { it != BlankKind.NORMAL }.map { it.label }
    }

    /** 空烛台：整记录无尺寸，回落标准缺省值。 */
    fun empty(): BlankFallback {
        return BlankFallback(
            kind = BlankKind.EMPTY,
            recovered = true,
            baseD = BlankDefault.BASE,
            shaftH = BlankDefault.SHAFT,
            socketD = BlankDefault.SOCKET,
            raw = "",
            message = BlankReason.EMPTY
        )
    }

    /** 零座盘径：底盘直径为零，缺省底盘径参与后续展示。 */
    fun zeroBase(): BlankFallback {
        return BlankFallback(
            kind = BlankKind.ZERO_BASE,
            recovered = true,
            baseD = BlankDefault.BASE,
            shaftH = BlankDefault.SHAFT,
            socketD = BlankDefault.SOCKET,
            raw = "baseD=0",
            message = BlankReason.ZERO_BASE
        )
    }

    /** 负立杆高：杆身高度非法，回落缺省杆高。 */
    fun negativeShaft(): BlankFallback {
        return BlankFallback(
            kind = BlankKind.NEGATIVE_SHAFT,
            recovered = true,
            baseD = BlankDefault.BASE,
            shaftH = BlankDefault.SHAFT,
            socketD = BlankDefault.SOCKET,
            raw = "shaftH<0",
            message = BlankReason.NEGATIVE_SHAFT
        )
    }

    /** 参数全 NaN：算术不可用，整组尺寸回落缺省值。 */
    fun allNan(): BlankFallback {
        return BlankFallback(
            kind = BlankKind.ALL_NAN,
            recovered = true,
            baseD = BlankDefault.BASE,
            shaftH = BlankDefault.SHAFT,
            socketD = BlankDefault.SOCKET,
            raw = "all=NaN",
            message = BlankReason.ALL_NAN
        )
    }

    /** 极巨件：超工艺上限，回落缺省尺寸并留痕。 */
    fun huge(): BlankFallback {
        return BlankFallback(
            kind = BlankKind.HUGE,
            recovered = true,
            baseD = BlankDefault.BASE,
            shaftH = BlankDefault.SHAFT,
            socketD = BlankDefault.SOCKET,
            raw = "oversize",
            message = BlankReason.HUGE
        )
    }

    /** 极微件：低于下限，回落缺省尺寸并留痕。 */
    fun tiny(): BlankFallback {
        return BlankFallback(
            kind = BlankKind.TINY,
            recovered = true,
            baseD = BlankDefault.BASE,
            shaftH = BlankDefault.SHAFT,
            socketD = BlankDefault.SOCKET,
            raw = "below-min",
            message = BlankReason.TINY
        )
    }
}
