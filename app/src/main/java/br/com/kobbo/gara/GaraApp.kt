package br.com.kobbo.gara

import android.app.Application
import br.com.kobbo.gara.data.DownloadNotifier
import br.com.kobbo.gara.data.LibraryRepository
import br.com.kobbo.gara.data.LoginStore
import br.com.kobbo.gara.data.NotificationChannels
import br.com.kobbo.gara.data.WebNotifications
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

class GaraApp : Application() {

    val library by lazy { LibraryRepository(this) }

    val logins by lazy { LoginStore(this) }

    val webNotifications by lazy { WebNotifications(this) }

    val downloadNotifier by lazy { DownloadNotifier(this) }

    override fun onCreate() {
        super.onCreate()
        NotificationChannels.create(this)
    }

    /**
     * Só pode existir um GeckoRuntime por processo. Ele é criado na primeira vez que
     * alguém pede, sempre no processo principal (os processos filhos do Gecko não passam por aqui).
     */
    val runtime: GeckoRuntime by lazy {
        val blocking = ContentBlocking.Settings.Builder()
            .antiTracking(ContentBlocking.AntiTracking.STRICT)
            .enhancedTrackingProtectionLevel(ContentBlocking.EtpLevel.STRICT)
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .build()

        val settings = GeckoRuntimeSettings.Builder()
            .contentBlocking(blocking)
            .loginAutofillEnabled(true)
            .consoleOutput(BuildConfig.DEBUG)
            .build()

        GeckoRuntime.create(this, settings).also { runtime ->
            runtime.autocompleteStorageDelegate = logins
            runtime.webNotificationDelegate = webNotifications
        }
    }
}
