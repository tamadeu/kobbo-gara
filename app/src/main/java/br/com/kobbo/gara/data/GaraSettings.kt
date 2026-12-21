package br.com.kobbo.gara.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import br.com.kobbo.gara.BuildConfig

enum class SearchEngine(val label: String, val template: String) {
    KOBBO("Kobbo Search", BuildConfig.SEARCH_URL),
    DUCKDUCKGO("DuckDuckGo", "https://duckduckgo.com/?q=%s"),
    GOOGLE("Google", "https://www.google.com/search?q=%s"),
    BING("Bing", "https://www.bing.com/search?q=%s"),
    ECOSIA("Ecosia", "https://www.ecosia.org/search?q=%s"),
}

enum class ThemeMode(val label: String) {
    SYSTEM("Igual ao sistema"),
    LIGHT("Claro"),
    DARK("Escuro"),
}

enum class TrackingLevel(val label: String, val description: String) {
    STRICT("Estrita", "Bloqueia mais rastreadores e anúncios que seguem você. Alguns sites podem não funcionar direito."),
    STANDARD("Padrão", "Bloqueia os rastreadores conhecidos sem atrapalhar os sites."),
}

enum class DataSaverMode(val label: String) {
    OFF("Desligada"),
    METERED("Só nos dados móveis"),
    ALWAYS("Sempre"),
}

/** Preferências do Gara, guardadas no aparelho e observáveis pela interface. */
class GaraSettings(context: Context) {

    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    var searchEngine by mutableStateOf(read("search", SearchEngine.KOBBO))
        private set
    var theme by mutableStateOf(read("theme", ThemeMode.SYSTEM))
        private set
    var tracking by mutableStateOf(read("tracking", TrackingLevel.STRICT))
        private set
    var hideToolbarOnScroll by mutableStateOf(prefs.getBoolean("hide_toolbar", true))
        private set
    var pullToRefresh by mutableStateOf(prefs.getBoolean("pull_to_refresh", true))
        private set
    var dataSaver by mutableStateOf(read("data_saver", DataSaverMode.OFF))
        private set
    var adBlock by mutableStateOf(prefs.getBoolean("ad_block", true))
        private set

    /** Sites em que o bloqueador de anúncios fica desligado. */
    var adBlockAllowed by mutableStateOf(prefs.getStringSet("ad_block_allow", emptySet()).orEmpty().toSet())
        private set

    fun updateAdBlock(value: Boolean) {
        adBlock = value
        prefs.edit { putBoolean("ad_block", value) }
    }

    fun setAdBlockAllowed(host: String, allowed: Boolean) {
        adBlockAllowed = if (allowed) adBlockAllowed + host else adBlockAllowed - host
        prefs.edit { putStringSet("ad_block_allow", adBlockAllowed) }
    }

    fun updateDataSaver(value: DataSaverMode) {
        dataSaver = value
        prefs.edit { putString("data_saver", value.name) }
    }

    fun updateSearchEngine(value: SearchEngine) {
        searchEngine = value
        prefs.edit { putString("search", value.name) }
    }

    fun updateTheme(value: ThemeMode) {
        theme = value
        prefs.edit { putString("theme", value.name) }
    }

    fun updateTracking(value: TrackingLevel) {
        tracking = value
        prefs.edit { putString("tracking", value.name) }
    }

    fun updateHideToolbarOnScroll(value: Boolean) {
        hideToolbarOnScroll = value
        prefs.edit { putBoolean("hide_toolbar", value) }
    }

    fun updatePullToRefresh(value: Boolean) {
        pullToRefresh = value
        prefs.edit { putBoolean("pull_to_refresh", value) }
    }

    private inline fun <reified T : Enum<T>> read(key: String, default: T): T =
        prefs.getString(key, null)?.let { name -> enumValues<T>().firstOrNull { it.name == name } } ?: default
}
