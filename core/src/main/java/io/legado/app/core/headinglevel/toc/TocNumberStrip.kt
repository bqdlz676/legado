package io.legado.app.core.headinglevel.toc

// 标题去编号：剥离「第十二章 」「第3节：」这类序号前缀与紧随空白，空标题兜底回退原串
object TocNumberStrip {

    // 编号字符集：中文数字 + 阿拉伯数字，覆盖「十二」「3」等常见写法
    private val numerals = "零一二三四五六七八九十百千两0-9"

    // 编号单元：章/回/卷/部/节/序；支持「第+数字+单元」与「单元+数字」两种前置写法
    private val pattern = Regex(
        "^\\s*(?:第[$numerals]+[章回卷部节序]|[章回卷部节序][$numerals]+)[\\s：:、．.]*"
    )

    // strip：先剥前导编号与分隔空白；剥后为空则回退原串，保证目录条目始终有可见标题
    fun strip(raw: String): String {
        val stripped = pattern.replace(raw, "")
        return if (stripped.isEmpty()) raw else stripped
    }
}
