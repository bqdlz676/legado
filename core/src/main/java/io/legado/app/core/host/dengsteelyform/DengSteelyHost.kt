// W1071 戥子制秤工艺注记 · 戥杆形制宿主
// 职责：三参入注 → 支点位置、力臂比、分度间距；越界只回错误码与零值模型。
package io.legado.app.core.host.dengsteelyform

class DengSteelyHost {

    // 主入口：杆长 / 皮重 / 最大称量 → 形制模型。
    // 为什么先校验后计算：任何派生量都依赖有效入参，脏值先拦下，避免除法染上 NaN。
    fun design(rodLength: Double, tare: Double, maxLoad: Double): DengSteelyModel {
        // 1. 杆长有限性：NaN 与 Inf 无法参与比例切分，先归 ROD_INVALID。
        if (!rodLength.isFinite()) {
            return fail(DengSteelyCode.ROD_INVALID, rodLength, tare, maxLoad, "杆长非有限值，无法定支点")
        }
        // 2. 杆长必须为正：零长无臂可言，负长更无工艺意义。
        if (rodLength <= 0.0) {
            return fail(DengSteelyCode.ROD_INVALID, rodLength, tare, maxLoad, "杆长非正，戥杆不成立")
        }
        // 3. 杆长低于工艺下限：短杆无握持与刻星余量，复用 ROD_INVALID 回注（不新造码）。
        if (rodLength < DENG_MIN_ROD) {
            return fail(DengSteelyCode.ROD_INVALID, rodLength, tare, maxLoad, "杆长低于工艺下限，短杆不成立")
        }
        // 4. 杆长越上限：超长杆弯曲挠度不可控，刻度失准。
        if (rodLength > DENG_MAX_ROD) {
            return fail(DengSteelyCode.ROD_OVER, rodLength, tare, maxLoad, "杆长超上限，超出手工戥杆量程")
        }
        // 5. 皮重有限且非负：皮重是盘与杆自重的折算量，不可能为负。
        if (!tare.isFinite() || tare < 0.0) {
            return fail(DengSteelyCode.TARE_NEGATIVE, rodLength, tare, maxLoad, "皮重非法（为负或非有限）")
        }
        // 6. 最大称量必须为正且有限：零称量无星档可刻。
        if (!maxLoad.isFinite() || maxLoad <= 0.0) {
            return fail(DengSteelyCode.LOAD_INVALID, rodLength, tare, maxLoad, "最大称量非正或非有限")
        }
        // 7. 最大称量越上限：超出量程则砣行程与星档密度都不成立。
        if (maxLoad > DENG_MAX_LOAD) {
            return fail(DengSteelyCode.LOAD_OVER, rodLength, tare, maxLoad, "最大称量超上限")
        }
        // 8. 皮重压过称量：盘自重已占满量程，挂货无余量，判为形制不成立。
        if (tare > maxLoad) {
            return fail(DengSteelyCode.TARE_OVER_LOAD, rodLength, tare, maxLoad, "皮重压过最大称量，秤无余量")
        }

        // 8. 力臂比：满载力矩 (tare+maxLoad)·盘臂 由砣臂平衡；
        //    皮重为零时退化为等臂比 1.0，显式兜底避免除零与零除争议。
        val armRatio = if (tare > 0.0) (maxLoad + tare) / maxLoad else 1.0
        // 9. 支点位置：按臂比把杆长切成盘臂与砣臂；臂比恒正，分母 1+armRatio 不为零。
        //    传统戥子支点靠近盘端（短臂挂货、长臂走砣），故盘臂 ≤ 砣臂。
        val panArm = rodLength / (1.0 + armRatio)
        val tailArm = rodLength - panArm
        // 10. 分度：砣行程即砣臂，百等分；间距 = 砣臂 / 分度个数。
        //     分度个数恒为正，间距不会除零。
        val spacing = tailArm / DENG_DIVISIONS
        // 11. 单星分度值：最大称量在百等分上的均分值，用于后续校星分阶包引用。
        val divisionValue = maxLoad / DENG_DIVISIONS

        return DengSteelyModel(
            rodLength = rodLength,
            tare = tare,
            maxLoad = maxLoad,
            pivotFromPan = panArm,
            pivotFromTail = tailArm,
            armRatio = armRatio,
            divisionCount = DENG_DIVISIONS,
            spacing = spacing,
            divisionValue = divisionValue,
            errorCode = DengSteelyCode.OK,
            note = "支点按臂比切分，砣臂走百等分星档；适用皮重≤称量、杆长 5–300 寸的手工戥杆"
        )
    }

    // 批量入注：逐条独立判定，单条越界不连累整批；保留原顺序便于回溯。
    fun designAll(inputs: List<Triple<Double, Double, Double>>): List<DengSteelyModel> {
        return inputs.map { design(it.first, it.second, it.third) }
    }

    // 星档位置表：从零点起沿砣臂逐颗排出；
    // 为什么逐颗生成：刻星要对位到具体位置，只给间距无法落刀。
    // 适用条件：模型有效才出表；越界模型派生量为零，返空表避免脏位置。
    fun starPositions(model: DengSteelyModel): List<DengStar> {
        if (model.errorCode != DengSteelyCode.OK) {
            return emptyList()
        }
        val stars = ArrayList<DengStar>()
        // 序号 1–百等分，位置 = 间距 × 序号；累计分度值 = 单星值 × 序号。
        for (i in 1..model.divisionCount) {
            stars.add(
                DengStar(
                    index = i,
                    position = model.spacing * i,
                    divisionValue = model.divisionValue * i
                )
            )
        }
        return stars
    }

    // 零点砣位：皮重折算到砣臂上的起始位置；
    // 为什么要单列：空盘校零先找零点，零点不确定则全杆星档平移。
    // 适用条件：皮重为零时零点在支点处；模型越界返零。
    fun zeroPosition(model: DengSteelyModel): Double {
        if (model.errorCode != DengSteelyCode.OK) {
            return 0.0
        }
        if (model.tare <= 0.0) {
            return 0.0
        }
        // 皮重力矩按臂比折算到砣臂：零点位 = 盘臂 × 皮重 / 满载当量。
        val fullEquivalent = model.tare + model.maxLoad
        if (fullEquivalent <= 0.0) {
            return 0.0
        }
        return model.pivotFromPan * (model.tare / fullEquivalent) * model.armRatio
    }

    // 力矩复核：空盘与满载两侧是否在行程内自洽；
    // 为什么做回算：支点、臂比、行程三者互相约束，单看一项看不出矛盾。
    fun checkMoments(model: DengSteelyModel): DengMomentCheck {
        if (model.errorCode != DengSteelyCode.OK) {
            return DengMomentCheck(false, false, "模型非法，不做力矩复核")
        }
        // 空盘：零点砣位落在砣臂内即视为可压住皮重。
        val zeroPos = zeroPosition(model)
        val zeroBalanced = zeroPos >= 0.0 && zeroPos <= model.pivotFromTail
        // 满载：满量程砣位不超过砣臂减尾余量；留尾余量防止砣滑出杆尾。
        val tailLimit = model.pivotFromTail * (1.0 - DENG_TAIL_MARGIN)
        val fullLoadBalanced = model.spacing * model.divisionCount <= tailLimit
        return DengMomentCheck(
            zeroBalanced = zeroBalanced,
            fullLoadBalanced = fullLoadBalanced,
            note = "空盘零点 ${"%.2f".format(zeroPos)} 寸；满载砣位限至 ${"%.2f".format(tailLimit)} 寸"
        )
    }

    // 工艺建议：按臂比、盘臂占比、星档密度逐条给注记；
    // 为什么分级：提示只记录，留意需复看，改进要返工刻星。
    fun advise(model: DengSteelyModel): List<DengAdvice> {
        val advices = ArrayList<DengAdvice>()
        if (model.errorCode != DengSteelyCode.OK) {
            advices.add(DengAdvice("改进", "入参越界，先修形制再谈工艺建议"))
            return advices
        }
        // 盘臂占比：低于下限说明提纽太贴盘端，短臂读数不稳。
        val panRatio = model.pivotFromPan / model.rodLength
        if (panRatio < DENG_MIN_PAN_ARM_RATIO) {
            advices.add(DengAdvice("改进", "盘臂占比 ${"%.2f".format(panRatio)} 低于下限，提纽过于贴盘端，读数易晃"))
        } else {
            advices.add(DengAdvice("提示", "盘臂占比 ${"%.2f".format(panRatio)} 在握持余量内"))
        }
        // 星档间距：过密易糊星，过疏估读粗；按行程粗判。
        if (model.spacing < model.rodLength * 0.002) {
            advices.add(DengAdvice("留意", "星档偏密，刻星注意间距均匀，避免相邻星目糊"))
        } else if (model.spacing > model.rodLength * 0.02) {
            advices.add(DengAdvice("留意", "星档偏疏，估读一位的余量偏大，可酌增分度"))
        } else {
            advices.add(DengAdvice("提示", "星档间距落在常规密度区间"))
        }
        // 尾余量：满载砣位距杆尾的宽裕度。
        val tailFree = model.pivotFromTail - model.spacing * model.divisionCount
        if (tailFree < model.pivotFromTail * DENG_TAIL_MARGIN) {
            advices.add(DengAdvice("改进", "砣尾余量不足 5%，满载砣位逼近杆尾，宜缩回称量或放长砣臂"))
        }
        return advices
    }

    // 戥型分级：按单星分度值归大/中/小/毫戥；
    // 边界口径与校星分阶包呼应：0.01 以下毫戥，0.05 以下小戥，0.2 以下中戥，其余大戥。
    // 为什么只按分度值落型：档级只作注记分组，阈值复用校星口径，本包不另立分界。
    fun gradeOf(model: DengSteelyModel): String {
        if (model.errorCode != DengSteelyCode.OK) {
            return "未定型"
        }
        return when {
            model.divisionValue <= 0.01 -> DengGrade.TINY
            model.divisionValue <= 0.05 -> DengGrade.SMALL
            model.divisionValue <= 0.2 -> DengGrade.MID
            else -> DengGrade.LARGE
        }
    }

    // 越界零值模型：派生量一律置零，错误码与注记说清原因；
    // 为什么用零值而不是抛异常：上层注记台账需要逐条留痕，空指针会断批。
    private fun fail(
        code: Int,
        rodLength: Double,
        tare: Double,
        maxLoad: Double,
        reason: String
    ): DengSteelyModel {
        return DengSteelyModel(
            rodLength = rodLength,
            tare = tare,
            maxLoad = maxLoad,
            pivotFromPan = 0.0,
            pivotFromTail = 0.0,
            armRatio = 0.0,
            divisionCount = 0,
            spacing = 0.0,
            divisionValue = 0.0,
            errorCode = code,
            note = reason
        )
    }
}
