package br.com.kobbo.gara.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class UrlInputTest {

    private val search = "https://busca.exemplo/?q=%s"

    @Test
    fun `endereco completo fica como esta`() {
        assertEquals("https://kobbo.com.br/a?b=1", UrlInput.toUrl("https://kobbo.com.br/a?b=1", search))
        assertEquals("about:config", UrlInput.toUrl("about:config", search))
    }

    @Test
    fun `dominio sem esquema ganha https`() {
        assertEquals("https://github.com", UrlInput.toUrl("github.com", search))
        assertEquals("https://localhost:8080", UrlInput.toUrl("localhost:8080", search))
    }

    @Test
    fun `texto com espaco vira busca`() {
        assertEquals("https://busca.exemplo/?q=gecko+view+android", UrlInput.toUrl("gecko view android", search))
        assertEquals("https://busca.exemplo/?q=gara", UrlInput.toUrl("  gara ", search))
    }

    @Test
    fun `barra vazia abre pagina em branco`() {
        assertEquals("about:blank", UrlInput.toUrl("   ", search))
    }

    @Test
    fun `dominio para exibir sem www`() {
        assertEquals("kobbo.com.br", UrlInput.displayHost("https://www.kobbo.com.br/servicos?x=1"))
        assertEquals("", UrlInput.displayHost(null))
    }
}
