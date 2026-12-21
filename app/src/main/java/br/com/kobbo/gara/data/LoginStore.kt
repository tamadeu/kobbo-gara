package br.com.kobbo.gara.data

import android.content.Context
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import org.json.JSONArray
import org.json.JSONObject
import org.mozilla.geckoview.Autocomplete
import org.mozilla.geckoview.Autocomplete.LoginEntry
import org.mozilla.geckoview.GeckoResult
import java.io.File
import java.security.KeyStore
import java.util.UUID
import java.util.concurrent.Executors
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Senhas salvas. Ficam num arquivo do app criptografado com AES-GCM; a chave mora no
 * Android Keystore e não sai do aparelho.
 *
 * O GeckoView chama [onLoginFetch] para preencher formulários e [onLoginSave] depois que a
 * pessoa aceita salvar uma senha.
 */
class LoginStore(context: Context) : Autocomplete.StorageDelegate {

    private val file = File(context.filesDir, "logins.bin")
    private val io = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())
    private var cache: MutableList<LoginEntry>? = null

    // ---- Chamadas do GeckoView ----

    override fun onLoginFetch(domain: String): GeckoResult<Array<LoginEntry>> {
        val result = GeckoResult<Array<LoginEntry>>()
        io.execute {
            val matches = entries().filter { matchesDomain(it, domain) }.toTypedArray()
            main.post { result.complete(matches) }
        }
        return result
    }

    override fun onLoginSave(login: LoginEntry) {
        io.execute { save(login) }
    }

    // ---- Tela de senhas salvas ----

    /** Bloqueia: chame fora da thread principal. */
    fun all(): List<LoginEntry> = entries().sortedBy { host(it.origin) }

    /** Bloqueia: chame fora da thread principal. */
    fun delete(guid: String?) {
        synchronized(this) {
            val list = entries()
            list.removeAll { it.guid == guid }
            persist(list)
        }
    }

    // ---- Armazenamento ----

    private fun save(login: LoginEntry) = synchronized(this) {
        val list = entries()
        val index = list.indexOfFirst {
            (login.guid != null && it.guid == login.guid) ||
                (it.origin == login.origin && it.username == login.username)
        }
        val entry = LoginEntry.Builder()
            .guid(login.guid ?: list.getOrNull(index)?.guid ?: UUID.randomUUID().toString())
            .origin(login.origin)
            .formActionOrigin(login.formActionOrigin)
            .httpRealm(login.httpRealm)
            .username(login.username)
            .password(login.password)
            .build()
        if (index >= 0) list[index] = entry else list.add(entry)
        persist(list)
    }

    @Synchronized
    private fun entries(): MutableList<LoginEntry> = cache ?: read().also { cache = it }

    private fun read(): MutableList<LoginEntry> {
        if (!file.exists()) return mutableListOf()
        return try {
            val bytes = file.readBytes()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_SIZE))
            val json = String(cipher.doFinal(bytes, IV_SIZE, bytes.size - IV_SIZE), Charsets.UTF_8)
            val array = JSONArray(json)
            MutableList(array.length()) { i -> fromJson(array.getJSONObject(i)) }
        } catch (e: Exception) {
            mutableListOf()
        }
    }

    private fun persist(list: List<LoginEntry>) {
        cache = list.toMutableList()
        val json = JSONArray().apply { list.forEach { put(toJson(it)) } }.toString()
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val data = cipher.iv + cipher.doFinal(json.toByteArray(Charsets.UTF_8))
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeBytes(data)
        tmp.renameTo(file)
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun matchesDomain(entry: LoginEntry, domain: String): Boolean {
        val host = host(entry.origin)
        return host == domain || host.endsWith(".$domain") || domain.endsWith(".$host")
    }

    private fun toJson(e: LoginEntry) = JSONObject().apply {
        put("guid", e.guid)
        put("origin", e.origin)
        put("formActionOrigin", e.formActionOrigin)
        put("httpRealm", e.httpRealm)
        put("username", e.username)
        put("password", e.password)
    }

    private fun fromJson(o: JSONObject): LoginEntry = LoginEntry.Builder()
        .guid(o.optString("guid").ifEmpty { null })
        .origin(o.optString("origin"))
        .formActionOrigin(o.optString("formActionOrigin").ifEmpty { null })
        .httpRealm(o.optString("httpRealm").ifEmpty { null })
        .username(o.optString("username"))
        .password(o.optString("password"))
        .build()

    companion object {
        private const val KEY_ALIAS = "gara_logins"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_SIZE = 12

        fun host(origin: String?): String =
            origin?.let { Uri.parse(it).host }?.removePrefix("www.") ?: origin.orEmpty()
    }
}
