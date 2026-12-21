package br.com.kobbo.gara.browser

import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaCallback
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource

/** Um site pedindo acesso a algo (localização, notificações, câmera, microfone…). */
sealed class SitePermissionRequest {
    abstract val uri: String

    class Content(
        val permission: ContentPermission,
        val result: GeckoResult<Int>,
    ) : SitePermissionRequest() {
        override val uri: String get() = permission.uri
    }

    class Media(
        override val uri: String,
        val video: Array<MediaSource>?,
        val audio: Array<MediaSource>?,
        val callback: MediaCallback,
    ) : SitePermissionRequest()
}

/** Pedido de permissão do próprio Android (câmera, microfone, localização, notificações). */
class AndroidPermissionRequest(val permissions: Array<String>, val onResult: (Boolean) -> Unit)
