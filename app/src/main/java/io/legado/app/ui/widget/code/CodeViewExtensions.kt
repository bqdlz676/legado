@file:Suppress("unused")

package io.legado.app.ui.widget.code

import java.util.regex.Pattern

val legadoPattern: Pattern = Pattern.compile("\\|\\||&&|%%|@js:|@Json:|@css:|@@|@XPath:|@webjs:")
val jsonPattern: Pattern = Pattern.compile("\"[A-Za-z0-9]*?\"\\:|\"|\\{|\\}|\\[|\\]")
val wrapPattern: Pattern = Pattern.compile("\\\\n")
val operationPattern: Pattern =
    Pattern.compile(":|==|>|<|!=|>=|<=|->|=|%|-|-=|%=|\\+|\\-|\\-=|\\+=|\\^|\\&|\\|::|\\?|\\*")
val jsPattern: Pattern = Pattern.compile(
    "\\b(?:var|let|const|function|return|if|else|for|while|do|break|continue|switch|case|default|" +
        "try|catch|finally|throw|new|delete|typeof|instanceof|in|of|void|this|true|false|null|undefined)\\b"
)

fun CodeView.addLegadoPattern() {
    addSyntaxPattern(legadoPattern, 0xFFE65100.toInt())
}

fun CodeView.addJsonPattern() {
    addSyntaxPattern(jsonPattern, 0xFF1565C0.toInt())
}

fun CodeView.addJsPattern() {
    addSyntaxPattern(wrapPattern, 0xFF607D8B.toInt())
    addSyntaxPattern(operationPattern, 0xFFE65100.toInt())
    addSyntaxPattern(jsPattern, 0xFF039BE5.toInt())
}

