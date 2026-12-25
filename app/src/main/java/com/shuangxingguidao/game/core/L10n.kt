package com.shuangxingguidao.game.core

import androidx.compose.runtime.mutableStateOf
import java.util.Locale

enum class AppLanguage { ZH, EN }

object L10n {
    private val language = mutableStateOf(AppLanguage.ZH)

    fun setLanguage(value: AppLanguage) {
        language.value = value
    }

    fun current(): AppLanguage = language.value

    fun tr(zh: String, enText: String, vararg args: Any?): String {
        val pattern = if (language.value == AppLanguage.EN) enText else zh
        return if (args.isEmpty()) pattern else String.format(Locale.US, pattern, *args)
    }
}

/** Localizes static UI text using the generated Chinese-to-English table. */
fun i18n(zh: String): String =
    if (L10n.current() == AppLanguage.EN) EnglishStrings[zh] ?: zh else zh

/** Localizes a text with interpolation while preserving the Chinese source text as a template. */
fun i18n(zh: String, enText: String, vararg args: Any?): String = L10n.tr(zh, enText, *args)
