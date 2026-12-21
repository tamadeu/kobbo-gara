package br.com.kobbo.gara.browser

import java.net.URLEncoder

/** Decide se o que foi digitado na barra é um endereço ou uma busca. */
object UrlInput {

    private val schemes = listOf(
        "http://", "https://", "about:", "file://", "data:", "view-source:", "resource://",
    )

    /**
     * @param searchTemplate URL de busca com `%s` no lugar do texto, por exemplo
     * `https://duckduckgo.com/?q=%s`.
     */
    fun toUrl(raw: String, searchTemplate: String): String {
        val text = raw.trim()
        if (text.isEmpty()) return "about:blank"

        val lower = text.lowercase()
        if (schemes.any { lower.startsWith(it) }) return text

        val looksLikeHost = !text.contains(' ') &&
            (text.contains('.') || lower == "localhost" || lower.startsWith("localhost:"))
        if (looksLikeHost) return "https://$text"

        return searchTemplate.replace("%s", URLEncoder.encode(text, "UTF-8"))
    }

    /** Endereço curto para mostrar na barra: só o domínio, sem "www.". */
    fun displayHost(url: String?): String {
        if (url.isNullOrBlank()) return ""
        val afterScheme = url.substringAfter("://", url)
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.substringAfter('@').removePrefix("www.")
    }
}
