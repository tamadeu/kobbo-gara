package br.com.kobbo.gara

import android.app.Application
import br.com.kobbo.gara.account.KobboAccount
import br.com.kobbo.gara.browser.GaraExtension
import br.com.kobbo.gara.data.DownloadNotifier
import br.com.kobbo.gara.data.GaraSettings
import br.com.kobbo.gara.data.LibraryRepository
import br.com.kobbo.gara.data.LoginStore
import br.com.kobbo.gara.data.NotificationChannels
import br.com.kobbo.gara.data.ThemeMode
import br.com.kobbo.gara.data.TrackingLevel
import br.com.kobbo.gara.data.WebNotifications
import org.mozilla.geckoview.ContentBlocking
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoRuntimeSettings

class GaraApp : Application() {

    val settings by lazy { GaraSettings(this) }

    val library by lazy { LibraryRepository(this) }

    val logins by lazy { LoginStore(this) }

    val webNotifications by lazy { WebNotifications(this) }

    val downloadNotifier by lazy { DownloadNotifier(this) }

    val account by lazy { KobboAccount(this) }

    /** Leitor de página e economia de dados. Instalada na primeira vez que é pedida. */
    val extension by lazy { GaraExtension(this, runtime).also {
            it.install(settings.dataSaver, settings.adBlock, settings.adBlockAllowed)
        } }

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
            .antiTracking(antiTrackingFor(settings.tracking))
            .enhancedTrackingProtectionLevel(etpLevelFor(settings.tracking))
            .cookieBehavior(ContentBlocking.CookieBehavior.ACCEPT_FIRST_PARTY_AND_ISOLATE_OTHERS)
            .safeBrowsing(ContentBlocking.SafeBrowsing.DEFAULT)
            .build()

        val geckoSettings = GeckoRuntimeSettings.Builder()
            .contentBlocking(blocking)
            .preferredColorScheme(colorSchemeFor(settings.theme))
            .loginAutofillEnabled(true)
            .consoleOutput(BuildConfig.DEBUG)
            .build()

        GeckoRuntime.create(this, geckoSettings).also { runtime ->
            runtime.autocompleteStorageDelegate = logins
            runtime.webNotificationDelegate = webNotifications
        }
    }

    fun applyTracking(level: TrackingLevel) {
        val blocking = runtime.settings.contentBlocking
        blocking.setAntiTracking(antiTrackingFor(level))
        blocking.setEnhancedTrackingProtectionLevel(etpLevelFor(level))
    }

    /** As páginas seguem o tema do app (prefers-color-scheme). */
    fun applyTheme(mode: ThemeMode) {
        runtime.settings.setPreferredColorScheme(colorSchemeFor(mode))
    }

    private fun antiTrackingFor(level: TrackingLevel) = when (level) {
        TrackingLevel.STRICT -> ContentBlocking.AntiTracking.STRICT
        TrackingLevel.STANDARD -> ContentBlocking.AntiTracking.DEFAULT
    }

    private fun etpLevelFor(level: TrackingLevel) = when (level) {
        TrackingLevel.STRICT -> ContentBlocking.EtpLevel.STRICT
        TrackingLevel.STANDARD -> ContentBlocking.EtpLevel.DEFAULT
    }

    private fun colorSchemeFor(mode: ThemeMode) = when (mode) {
        ThemeMode.SYSTEM -> GeckoRuntimeSettings.COLOR_SCHEME_SYSTEM
        ThemeMode.LIGHT -> GeckoRuntimeSettings.COLOR_SCHEME_LIGHT
        ThemeMode.DARK -> GeckoRuntimeSettings.COLOR_SCHEME_DARK
    }
}
