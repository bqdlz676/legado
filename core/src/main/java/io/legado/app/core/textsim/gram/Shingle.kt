package io.legado.app.core.textsim.gram

// 单个 n-gram 指纹：hash 为窗口字符的稳定哈希，position 为其在原文中的起始下标，供回溯定位
data class Shingle(val hash: Int, val position: Int)
