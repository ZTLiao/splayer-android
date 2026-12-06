package com.splayer.android.lyric

/**
 * 简繁转换：优先使用 Android ICU 内置转换规则，低版本或不可用时退化为原文。
 * 不引入额外 JNI 依赖，保证纯 Kotlin 实现。
 */
object ChineseConvert {

    private fun convert(rule: String, text: String): String = runCatching {
        val clazz = Class.forName("android.icu.text.Transliterator")
        val instance = clazz.getMethod("getInstance", String::class.java).invoke(null, rule)
            ?: return text
        clazz.getMethod("transliterate", String::class.java).invoke(instance, text) as? String ?: text
    }.getOrDefault(text)

    fun toSimplified(text: String): String = convert("Han-Trad-Simp", text)

    fun toTraditional(text: String): String = convert("Han-Simp-Trad", text)
}
