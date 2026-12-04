package io.legado.app.core.a2.textutil

/** 单字转换结果；[unmapped] 为 true 时 [char] 原样返回，禁止按形近字猜写。 */
data class CjkResult(val char: Char, val unmapped: Boolean)

/** 整串转换结果：未映射字数计数，供统计层对账。 */
data class CjkBatch(val text: String, val unmappedCount: Int)

/**
 * 繁简与异体归并映射表（繁 → 简方向）。
 * 为什么表外原样返回：缺映射时猜一个形近字会把本义改错，文本层静默失真比留原字更糟；
 * 未映射逐条留痕计数，上层可据此回补表目。
 */
object Cjk {

    private val MAP: Map<Char, Char> = buildMap {
        val pairs = listOf(
            // 言字旁：言 → 讠
            '說' to '说', '話' to '话', '請' to '请', '謝' to '谢', '認' to '认',
            '識' to '识', '詞' to '词', '詩' to '诗', '語' to '语', '記' to '记',
            '訪' to '访', '評' to '评', '詛' to '诅', '詰' to '诘', '誇' to '夸',
            '誌' to '志', '誘' to '诱', '誦' to '诵', '誤' to '误', '諸' to '诸',
            '諜' to '谍', '謀' to '谋', '謂' to '谓', '謨' to '谟', '謠' to '谣',
            '謙' to '谦', '講' to '讲', '謬' to '谬', '謹' to '谨', '譁' to '哗',
            '譜' to '谱', '證' to '证', '譯' to '译', '議' to '议', '護' to '护',
            '讚' to '赞', '詔' to '诏', '託' to '托', '訓' to '训',
            // 貝字旁：貝 → 贝
            '財' to '财', '貸' to '贷', '貿' to '贸', '貴' to '贵', '貧' to '贫',
            '購' to '购', '贈' to '赠', '貞' to '贞', '負' to '负', '貢' to '贡',
            '貨' to '货', '販' to '贩', '貪' to '贪', '貫' to '贯', '責' to '责',
            '貯' to '贮', '費' to '费', '貲' to '赀', '貳' to '贰', '貶' to '贬',
            '賁' to '贲', '賊' to '贼', '賓' to '宾', '賞' to '赏', '賠' to '赔',
            '賦' to '赋', '賭' to '赌', '賴' to '赖', '賣' to '卖', '買' to '买',
            // 糸字旁：糸 → 纟
            '紀' to '纪', '約' to '约', '紅' to '红', '級' to '级', '紛' to '纷',
            '紙' to '纸', '結' to '结', '統' to '统', '給' to '给', '絕' to '绝',
            '綱' to '纲', '網' to '网', '維' to '维', '綻' to '绽', '綠' to '绿',
            '線' to '线', '緩' to '缓', '緣' to '缘', '編' to '编', '緻' to '致',
            '縣' to '县', '糾' to '纠',
            // 車字旁：車 → 车
            '軌' to '轨', '軍' to '军', '軒' to '轩', '轉' to '转', '輪' to '轮',
            '輩' to '辈', '輛' to '辆', '車' to '车',
            // 禽兽虫鱼
            '魚' to '鱼', '鳥' to '鸟', '馬' to '马', '龍' to '龙', '鳳' to '凤',
            '雞' to '鸡', '鴨' to '鸭', '鵝' to '鹅', '貓' to '猫', '豬' to '猪',
            '蟲' to '虫', '螞' to '蚂', '蟬' to '蝉', '蝸' to '蜗',
            // 门户见
            '門' to '门', '關' to '关', '開' to '开', '見' to '见', '觀' to '观',
            '覽' to '览', '觸' to '触', '親' to '亲',
            // 人文常用成对字
            '後' to '后', '裡' to '里', '麼' to '么', '對' to '对', '雙' to '双',
            '難' to '难', '題' to '题', '過' to '过', '還' to '还', '進' to '进',
            '遠' to '远', '運' to '运', '動' to '动', '場' to '场', '塊' to '块',
            '聲' to '声', '處' to '处', '備' to '备', '複' to '复', '雜' to '杂',
            '兩' to '两', '萬' to '万', '億' to '亿', '釋' to '释', '變' to '变',
            '亂' to '乱', '夠' to '够', '這' to '这', '時' to '时', '歲' to '岁',
            '曆' to '历', '歷' to '历', '歸' to '归', '邊' to '边', '藝' to '艺',
            '節' to '节', '築' to '筑', '構' to '构', '樓' to '楼', '橋' to '桥',
            '樑' to '梁', '樹' to '树', '機' to '机', '權' to '权', '條' to '条',
            '樣' to '样', '極' to '极', '棟' to '栋', '榮' to '荣', '樂' to '乐',
            '窮' to '穷', '實' to '实', '寶' to '宝', '蓋' to '盖', '盤' to '盘',
            '盜' to '盗', '規' to '规', '覓' to '觅', '觴' to '觞', '濤' to '涛',
            '濕' to '湿', '濟' to '济', '淵' to '渊', '溝' to '沟', '瀉' to '泻',
            '澤' to '泽', '淨' to '净', '漸' to '渐', '漁' to '渔', '溫' to '温',
            '滿' to '满', '滲' to '渗', '濱' to '滨', '澆' to '浇', '燈' to '灯',
            '燒' to '烧', '燦' to '灿', '煥' to '焕', '煩' to '烦', '煙' to '烟',
            '營' to '营', '獸' to '兽', '獨' to '独', '獵' to '猎', '獻' to '献',
            '電' to '电', '舊' to '旧', '堅' to '坚', '墾' to '垦', '墜' to '坠',
            '墳' to '坟', '壓' to '压', '壞' to '坏', '壇' to '坛', '頭' to '头',
            '夢' to '梦', '齊' to '齐', '齒' to '齿', '鄉' to '乡', '鄧' to '邓',
            '鄰' to '邻', '醞' to '酝', '製' to '制', '辦' to '办', '辭' to '辞',
            '農' to '农', '畫' to '画', '寫' to '写', '讀' to '读', '學' to '学',
            '覺' to '觉', '書' to '书',
        )
        for ((traditional, simplified) in pairs) put(traditional, simplified)
    }

    /** 表规模：测试据此断言 ≥200 对；上层不依赖具体条数。 */
    val tableSize: Int get() = MAP.size

    /** 单字转换：命中表则归并，表外原样返回并标 [CjkResult.unmapped]。 */
    fun convert(char: Char): CjkResult {
        val hit = MAP[char]
        return if (hit == null) CjkResult(char, true) else CjkResult(hit, false)
    }

    /** 整串逐字转换；返回未映射字数，不跳过、不猜写。 */
    fun convert(text: String): CjkBatch {
        val out = StringBuilder(text.length)
        var unmapped = 0
        for (ch in text) {
            val result = convert(ch)
            if (result.unmapped) unmapped++
            out.append(result.char)
        }
        return CjkBatch(out.toString(), unmapped)
    }
}
