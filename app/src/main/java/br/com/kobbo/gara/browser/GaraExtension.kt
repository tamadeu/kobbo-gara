package br.com.kobbo.gara.browser

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.kobbo.gara.data.DataSaverMode
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.WebExtension

/**
 * A extensão embutida do Gara (assets/extensions/gara): leitor de página e economia de dados.
 *
 * O GeckoView instala a extensão a partir dos assets do app. O leitor conversa com cada aba
 * por uma porta nativa; a economia de dados é ligada no script de fundo.
 */
class GaraExtension(private val context: Context, private val runtime: GeckoRuntime) {

    var extension: WebExtension? = null
        private set

    /** Economia de dados valendo agora (depende do modo e da rede). */
    var dataSaverActive by mutableStateOf(false)
        private set

    /** Quantos domínios de anúncio a lista tem (0 enquanto não carregou). */
    var adListDomains by mutableStateOf(0)
        private set

    private var adBlock = false
    private var adBlockAllowed: Set<String> = emptySet()
    private var mode = DataSaverMode.OFF
    private var metered = false
    private var backgroundPort: WebExtension.Port? = null
    private val waiting = mutableListOf<(WebExtension) -> Unit>()

    fun install(initialMode: DataSaverMode, adBlockEnabled: Boolean, allowed: Set<String>) {
        mode = initialMode
        adBlock = adBlockEnabled
        adBlockAllowed = allowed
        watchNetwork()
        runtime.webExtensionController.ensureBuiltIn(URL, ID).accept({ ext ->
            if (ext == null) return@accept
            Log.i("Gara", "Extensão do Gara instalada: ${ext.id}")
            extension = ext
            runtime.webExtensionController.setAllowedInPrivateBrowsing(ext, true)
            ext.setMessageDelegate(object : WebExtension.MessageDelegate {
                override fun onConnect(port: WebExtension.Port) {
                    Log.i("Gara", "Economia de dados conectada")
                    backgroundPort = port
                    port.setDelegate(object : WebExtension.PortDelegate {
                        override fun onPortMessage(message: Any, port: WebExtension.Port) {
                            val json = message as? JSONObject ?: return
                            when (json.optString("type")) {
                                "adlist" -> adListDomains = json.optInt("domains")
                                "adlistError" -> Log.w("Gara", "Lista de anúncios: ${json.optString("message")}")
                            }
                        }

                        override fun onDisconnect(port: WebExtension.Port) {
                            if (backgroundPort === port) backgroundPort = null
                        }
                    })
                    sendDataSaver()
                    sendAdBlock()
                }
            }, NATIVE_APP)
            waiting.forEach { it(ext) }
            waiting.clear()
        }, { error ->
            Log.e("Gara", "Não foi possível instalar a extensão do Gara", error)
        })
    }

    /** Roda [block] quando a extensão estiver instalada (na hora, se já estiver). */
    fun whenReady(block: (WebExtension) -> Unit) {
        val ext = extension
        if (ext != null) block(ext) else waiting.add(block)
    }

    fun setDataSaverMode(value: DataSaverMode) {
        mode = value
        sendDataSaver()
    }

    fun setAdBlock(enabled: Boolean, allowed: Set<String>) {
        adBlock = enabled
        adBlockAllowed = allowed
        sendAdBlock()
    }

    /** Baixa a lista de anúncios de novo, sem esperar a semana. */
    fun updateAdList() {
        backgroundPort?.postMessage(JSONObject().put("action", "updateList"))
    }

    private fun sendAdBlock() {
        backgroundPort?.postMessage(
            JSONObject()
                .put("action", "adblock")
                .put("enabled", adBlock)
                .put("allow", JSONArray(adBlockAllowed.toList()))
        )
    }

    private fun sendDataSaver() {
        val active = mode == DataSaverMode.ALWAYS || (mode == DataSaverMode.METERED && metered)
        dataSaverActive = active
        backgroundPort?.postMessage(JSONObject().put("action", "dataSaver").put("enabled", active))
    }

    // Acompanha se a rede atual é paga por uso (dados móveis, ponto de acesso).
    private fun watchNetwork() {
        val connectivity = context.getSystemService(ConnectivityManager::class.java) ?: return
        metered = connectivity.isActiveNetworkMetered
        try {
            connectivity.registerDefaultNetworkCallback(object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                    val nowMetered = !capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    if (nowMetered != metered) {
                        metered = nowMetered
                        android.os.Handler(android.os.Looper.getMainLooper()).post { sendDataSaver() }
                    }
                }
            })
        } catch (e: Exception) {
            // Sem permissão ou sem serviço de rede: fica com o valor inicial.
        }
    }

    companion object {
        const val ID = "gara@kobbo.com.br"
        const val URL = "resource://android/assets/extensions/gara/"
        const val NATIVE_APP = "gara"
    }
}
