package br.com.kobbo.gara.browser

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.WebExtension

/** Uma aba: uma GeckoSession mais o estado que a interface mostra. */
class Tab(val session: GeckoSession, val isPrivate: Boolean) {

    val id: Long = nextId++

    var url by mutableStateOf<String?>(null)
    var title by mutableStateOf("")
    var progress by mutableIntStateOf(100)
    var loading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)
    var isSecure by mutableStateOf(false)
    var desktopMode by mutableStateOf(false)
    var scrollY by mutableIntStateOf(0)
    var refreshing by mutableStateOf(false)
    var fullscreen by mutableStateOf(false)

    /** Vídeo em tela cheia mais largo que alto: gira a tela. */
    var videoLandscape by mutableStateOf(false)

    /** A página parece um artigo: o botão do leitor aparece. */
    var readerable by mutableStateOf(false)
    var readerActive by mutableStateOf(false)

    /** Conversa com o leitor nesta página (muda a cada página carregada). */
    var readerPort: WebExtension.Port? = null

    /** Miniatura da página para o gerenciador de abas. */
    var thumbnail by mutableStateOf<ImageBitmap?>(null)

    /** Estado serializado da sessão (histórico de navegação), para restaurar a aba. */
    var sessionState: String? = null

    /** Aba restaurada que ainda não foi aberta: abre e restaura quando for escolhida. */
    var needsRestore = false

    /** Aba sem página carregada: mostra a tela de nova aba. */
    val isHome: Boolean
        get() = url.isNullOrBlank() || url == "about:blank"

    val host: String
        get() = UrlInput.displayHost(url)

    /** Título para listas: o da página, ou o domínio, ou "Nova aba". */
    val label: String
        get() = when {
            isHome -> "Nova aba"
            title.isNotBlank() -> title
            else -> host
        }

    private companion object {
        var nextId = 0L
    }
}
