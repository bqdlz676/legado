package io.legado.app.core.host.dougongform

/**
 * 斗拱出跳—铺作推算的输入模型。
 *
 * 为什么把出跳数与材等收进一个数据类：
 * 这两个口径必须成对出现，裸传两个 Int 时调用方容易把“跳数”和“材等”填反；
 * 落进模型后字段名固定，录入与推算两侧都能自查。
 *
 * 适用条件：本模型只覆盖宋式大木作外跳铺作；内跳、昂尾压在梁下的厅堂构架不在此列。
 */
data class DougongFormModel(
    /** 华拱外跳数（抄数）：0 为不出跳的单斗支替，1..5 对应一抄至五抄。 */
    val chuTiao: Int,
    /** 材等编号：1..8 对应一等材至八等材，号越小用材越大。 */
    val caiDeng: Int
) {

    // 出跳数是否落在合法区间。宋式大木作外跳最多五跳，超出视为图样讹误，
    // 宿主层不抛异常，而是回错误码，把非法值留在输入字段里供回查。
    val chuTiaoValid: Boolean
        get() = chuTiao in MIN_CHU_TIAO..MAX_CHU_TIAO

    // 材等是否落在八等材制内。编号越界同样回错误码，不猜默认材等。
    val caiDengValid: Boolean
        get() = caiDeng in MIN_CAI_DENG..MAX_CAI_DENG

    // 双项同时合法，宿主才放行几何推算；任一项越界都走兜底分支。
    val valid: Boolean
        get() = chuTiaoValid && caiDengValid

    // 材等分档：一二等为大式（殿身），三四五等为中式（厅堂），六七八等为小式（亭榭）。
    // 为什么按材等切三档：大木作选材先定建筑等级，再定材等，档名回显给录入侧做提示。
    val sizeClass: Int
        get() = when {
            !caiDengValid -> 0
            caiDeng in MIN_CAI_DENG..DA_MAX_DENG -> SIZE_DA
            caiDeng in (DA_MAX_DENG + 1)..ZHONG_MAX_DENG -> SIZE_ZHONG
            else -> SIZE_XIAO
        }

    companion object {
        // 出跳数下限：0 表示栌斗上不再出华拱，仍属合法的最简铺作。
        const val MIN_CHU_TIAO = 0
        // 出跳数上限：五抄为宋制外跳常用极限，再大非本模型口径。
        const val MAX_CHU_TIAO = 5
        // 材等下限：一等材，用材最大。
        const val MIN_CAI_DENG = 1
        // 材等上限：八等材，用材最小。
        const val MAX_CAI_DENG = 8

        // 八等材广（寸）定值表。为什么写表而不写等比公式：
        // 《营造法式》材等递减并非严格等比，记表比公式更少歧义；日后换清制口径也只改这张表。
        val CAI_GUANG_CUN = doubleArrayOf(
            9.0, 8.25, 7.5, 7.2, 6.6, 6.0, 5.25, 4.5
        )

        // 八等材厚（寸）定值表。材厚约为材广的三分之二，逐等同比例收分，表内直接落定值。
        val CAI_HOU_CUN = doubleArrayOf(
            6.0, 5.5, 5.0, 4.8, 4.4, 4.0, 3.5, 3.0
        )

        // 各等材的惯用名分，仅用于结果回显；不参与几何推算，避免名分改动牵动算律。
        val CAI_NAME = arrayOf(
            "一等材", "二等材", "三等材", "四等材",
            "五等材", "六等材", "七等材", "八等材"
        )

        // 三档用材编号：大式殿身、中式厅堂、小式亭榭。档号只回显，不参与几何推算。
        const val SIZE_DA = 1
        const val SIZE_ZHONG = 2
        const val SIZE_XIAO = 3

        // 大式材等区间的上界：一等、二等。
        const val DA_MAX_DENG = 2
        // 中式材等区间：三等至五等。
        const val ZHONG_MAX_DENG = 5

        // 各等材的斗口取值（寸）：斗口约当材厚的二分之一，取表内定值便于直接对照。
        val DOU_KOU_CUN = doubleArrayOf(
            3.0, 2.75, 2.5, 2.4, 2.2, 2.0, 1.75, 1.5
        )

        // 按材等编号取斗口；越界回 0.0，与材广、材厚同口径，不在本函数抛异常。
        fun douKouOf(caiDeng: Int): Double {
            val idx = caiDeng - 1
            if (idx < 0 || idx >= DOU_KOU_CUN.size) return 0.0
            return DOU_KOU_CUN[idx]
        }

        // 材等分档名回显：非法材等回“未定档”，保证回显文本恒非空。
        fun sizeClassNameOf(caiDeng: Int): String {
            return when {
                caiDeng in 1..DA_MAX_DENG -> "大式"
                caiDeng in (DA_MAX_DENG + 1)..ZHONG_MAX_DENG -> "中式"
                caiDeng in (ZHONG_MAX_DENG + 1)..MAX_CAI_DENG -> "小式"
                else -> "未定档"
            }
        }

        // 按材等编号取材广；越界返回 0.0，由宿主层判错，本函数不自己抛异常。
        fun caiGuangOf(caiDeng: Int): Double {
            val idx = caiDeng - 1
            if (idx < 0 || idx >= CAI_GUANG_CUN.size) return 0.0
            return CAI_GUANG_CUN[idx]
        }

        // 按材等编号取材厚；口径与材广一致，越界回 0.0。
        fun caiHouOf(caiDeng: Int): Double {
            val idx = caiDeng - 1
            if (idx < 0 || idx >= CAI_HOU_CUN.size) return 0.0
            return CAI_HOU_CUN[idx]
        }

        // 按材等编号取名分；越界回“未知材等”，保证回显文本永远有值。
        fun caiNameOf(caiDeng: Int): String {
            val idx = caiDeng - 1
            if (idx < 0 || idx >= CAI_NAME.size) return "未知材等"
            return CAI_NAME[idx]
        }

        // 一材广折十五分°：宋制材广十五分°、厚十分°，这里给分°与寸的换算系数。
        // 为什么单独提出来：跳长、斗口都用分°计量，系数集中一处，换口径只改这一行。
        const val FEN_PER_GUANG = 15.0

        // 把寸换算成分°；输入非法（非正）时回 0.0，避免负尺寸渗进排序与渲染。
        fun cunToFen(cun: Double): Double {
            if (cun.isNaN() || cun <= 0.0) return 0.0
            return cun / CAI_GUANG_CUN[0] * FEN_PER_GUANG
        }
    }
}
