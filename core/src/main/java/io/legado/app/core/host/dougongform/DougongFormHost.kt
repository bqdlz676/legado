package io.legado.app.core.host.dougongform

/**
 * 斗拱铺作推算宿主。
 *
 * 只做纯函数换算：不碰 IO、不读配置、不抛异常。所有非法入参在本层兜住，
 * 错误码上行，避免非法值渗进几何尺寸后算出 NaN 宽高。
 */
class DougongFormHost {

    // 铺作数 = 4 + 外跳数。宋制出一跳为四铺作、出二跳为五铺作，依此递推。
    // 适用条件：只计外跳；内外跳同出的厅堂构架，内跳需另加，本模型不展开。
    internal fun layersOf(chuTiao: Int): Int = 4 + chuTiao

    // 每跳跳长取半材广（三十分°上下的常用口径）。为什么按材广折算：
    // 跳头宽度随材等缩放，用相对材广的系数，跨等材才能比较。
    internal fun tiaoLengthOf(caiGuang: Double): Double = caiGuang * 0.5

    // 单跳拱高取材广的零点三五：斗、拱、昂叠压收分后的平均层高，本模型只给量级估算。
    internal fun archHeightOf(caiGuang: Double): Double = caiGuang * 0.35

    // 跳头承托宽度 = 材厚 + 各跳跳长累计。材厚是斗耳贴在柱头上的底宽，
    // 跳长才是向外挑出的部分，两段相加才是承托面总宽。
    internal fun supportWidthOf(chuTiao: Int, caiGuang: Double, caiHou: Double): Double {
        val tiaoChang = tiaoLengthOf(caiGuang)
        return caiHou + chuTiao * tiaoChang
    }

    // 铺作总高 = 栌斗底托 + 各铺作层高累加。栌斗底托取材广零点四，
    // 层高系数同单跳拱高；精算需逐构件列单，不在本层展开。
    internal fun totalHeightOf(layers: Int, caiGuang: Double): Double {
        val douBase = caiGuang * 0.4
        return douBase + layers * archHeightOf(caiGuang)
    }

    // 逐跳分解表：从第一跳起累计挑出宽度，每跳一行。
    // 不出跳时返回空表；为什么累计宽放在行内：排序时直接读末行累计宽即可，不必再汇总。
    internal fun buildBreakdown(
        chuTiao: Int,
        caiGuang: Double,
        caiHou: Double
    ): List<DougongTiaoBreakdown> {
        if (chuTiao <= 0) return emptyList()
        val tiaoChang = tiaoLengthOf(caiGuang)
        val arch = archHeightOf(caiGuang)
        val out = ArrayList<DougongTiaoBreakdown>(chuTiao)
        var cumulative = caiHou
        for (i in 1..chuTiao) {
            cumulative += tiaoChang
            out.add(
                DougongTiaoBreakdown(
                    tiaoIndex = i,
                    tiaoLength = tiaoChang,
                    archHeight = arch,
                    cumulativeWidth = cumulative
                )
            )
        }
        return out
    }

    // 错误码判定：双项越界单独成码，便于录入界面分别提示跳数与材等。
    internal fun errorCodeOf(model: DougongFormModel): Int = when {
        !model.chuTiaoValid && !model.caiDengValid -> DougongFormStats.ERR_BOTH
        !model.chuTiaoValid -> DougongFormStats.ERR_CHU_TIAO
        !model.caiDengValid -> DougongFormStats.ERR_CAI_DENG
        else -> DougongFormStats.ERR_OK
    }

    /** 主入口：按模型推算铺作；任何非法入参都回确定对象，不抛异常。 */
    fun compute(model: DougongFormModel): DougongFormStats {
        val code = errorCodeOf(model)
        if (code != DougongFormStats.ERR_OK) {
            return DougongFormStats.invalid(model.chuTiao, model.caiDeng, code)
        }
        val caiGuang = DougongFormModel.caiGuangOf(model.caiDeng)
        val caiHou = DougongFormModel.caiHouOf(model.caiDeng)
        val layers = layersOf(model.chuTiao)
        val width = supportWidthOf(model.chuTiao, caiGuang, caiHou)
        val height = totalHeightOf(layers, caiGuang)
        val breakdown = buildBreakdown(model.chuTiao, caiGuang, caiHou)
        val kouCun = DougongFormModel.douKouOf(model.caiDeng)
        val sizeClass = sizeClassOf(model)
        return DougongFormStats.ok(
            chuTiao = model.chuTiao,
            caiDeng = model.caiDeng,
            layers = layers,
            supportWidth = width,
            totalHeight = height,
            widthFen = fenOf(width),
            heightFen = fenOf(height),
            kouFen = fenOf(kouCun),
            sizeClass = sizeClass,
            sizeClassName = DougongFormModel.sizeClassNameOf(model.caiDeng),
            heightWidthRatio = ratioOf(height, width),
            loadGrade = loadGradeOf(model.chuTiao),
            breakdown = breakdown
        )
    }

    // 便捷重载：调用方只给两个数时直接落模型，避免在调用现场手写数据类。
    fun compute(chuTiao: Int, caiDeng: Int): DougongFormStats =
        compute(DougongFormModel(chuTiao, caiDeng))

    /** 斗口换算（分°）：返回材厚折合的分°数；单独导出便于斗口用材对照，不必在现场重复寸到分°系数。 */
    fun douKouFen(caiDeng: Int): Double {
        val caiHou = DougongFormModel.caiHouOf(caiDeng)
        return DougongFormModel.cunToFen(caiHou)
    }

    // 高宽比：总高除以承托宽。宽为 0 时回 0.0，不在本层除零；
    // 为什么需要比值：铺作是否稳当要看高宽关系，单看绝对值跨材等不可比。
    internal fun ratioOf(height: Double, width: Double): Double {
        if (width.isNaN() || width <= 0.0) return 0.0
        return height / width
    }

    // 挑出等级：0 跳为坐斗，1..2 跳为单挑，三跳及以上为重挑。
    // 档名回显用；档界写死在本函数，便于测试等值归属。
    internal fun loadGradeOf(chuTiao: Int): String = when {
        chuTiao <= 0 -> "坐斗"
        chuTiao <= 2 -> "单挑"
        else -> "重挑"
    }

    // 分°换算兜底：输入寸值若非正或 NaN 一律回 0.0，防止分°表里出现负尺寸。
    internal fun fenOf(cun: Double): Double = DougongFormModel.cunToFen(cun)

    // 材等分档号读取；非法材等由模型落 0，宿主不另判。
    internal fun sizeClassOf(model: DougongFormModel): Int = model.sizeClass

    // 两件铺作比宽：a 宽于 b 回 1，相等回 0，否则回 -1。
    // 为什么单独给比较器：排序侧只需要序关系，不必暴露宽高数值。
    fun compareWidth(a: DougongFormStats, b: DougongFormStats): Int =
        when {
            a.supportWidth > b.supportWidth -> 1
            a.supportWidth < b.supportWidth -> -1
            else -> 0
        }

    // 两件铺作比高：口径同比宽，返回值约定一致，便于排序侧复用同一套比较逻辑。
    fun compareHeight(a: DougongFormStats, b: DougongFormStats): Int =
        when {
            a.totalHeight > b.totalHeight -> 1
            a.totalHeight < b.totalHeight -> -1
            else -> 0
        }

    // 一句话回显：合法时给铺作数与材等，非法时给错误码提示。
    // 为什么回显走宿主而不是模型：回显依赖推算结论，模型只保存录入值。
    fun describe(stats: DougongFormStats): String {
        if (!stats.valid) return "录入有误，错误码 ${stats.errorCode}"
        return "${stats.caiName}·${stats.layers} 铺作·${stats.loadGrade}"
    }
}
