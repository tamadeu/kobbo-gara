package br.com.kobbo.gara.account

import android.content.Context
import android.net.Uri
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import br.com.kobbo.gara.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Quem está conectado ao Gara com a Conta Kobbo. */
data class AccountProfile(
    val sub: String,
    val name: String?,
    val email: String?,
    val emailVerified: Boolean,
) {
    val displayName: String get() = name?.takeIf { it.isNotBlank() } ?: email ?: "Conta Kobbo"
    val initial: String get() = displayName.trim().take(1).uppercase()
}

/**
 * Login com a Conta Kobbo (accounts.kobbo.com.br) por OpenID Connect, como app nativo público:
 * authorization code com PKCE S256 e retorno em `br.com.kobbo.gara:/oauth2redirect`.
 *
 * O login acontece numa aba do próprio Gara. O retorno não sai do app: o Gara intercepta a
 * navegação para o esquema dele e troca o código pelos tokens aqui. Como a sessão da Conta Kobbo
 * fica no Gara, os sites Kobbo abertos nele já entram logados.
 *
 * Refresh token e ID token ficam num arquivo do app criptografado com uma chave do Android
 * Keystore.
 */
class KobboAccount(context: Context) {

    var profile by mutableStateOf<AccountProfile?>(null)
        private set

    private val issuer = BuildConfig.KOBBO_ISSUER
    private val clientId = BuildConfig.KOBBO_CLIENT_ID
    private val store = SecureFile(File(context.filesDir, "kobbo-account.bin"), "gara_account")
    private val mutex = Mutex()

    private var refreshToken: String? = null
    private var idToken: String? = null
    private var accessToken: String? = null
    private var accessExpiresAt = 0L

    private var discovery: JSONObject? = null
    private var jwks: JSONObject? = null

    /** Login em andamento: o que precisa voltar igual no retorno. */
    private class Pending(val state: String, val nonce: String, val verifier: String)
    private var pending: Pending? = null

    init {
        runCatching { store.read() }.getOrNull()?.let { text ->
            runCatching {
                val json = JSONObject(text)
                refreshToken = json.optString("refresh_token").ifEmpty { null }
                idToken = json.optString("id_token").ifEmpty { null }
                profile = profileFrom(json.getJSONObject("profile"))
            }
        }
    }

    fun isRedirect(uri: String): Boolean = uri.startsWith(REDIRECT_URI) || uri.startsWith(LOGOUT_REDIRECT_URI)

    fun isLogoutRedirect(uri: String): Boolean = uri.startsWith(LOGOUT_REDIRECT_URI)

    /** Endereço de "Gerenciar minha conta". */
    val accountUrl: String get() = "$issuer/"

    /** Monta o endereço de login. A aba do Gara abre esse endereço. */
    suspend fun beginLogin(): String = withContext(Dispatchers.IO) {
        val config = discovery()
        val login = Pending(
            state = Oidc.randomToken(),
            nonce = Oidc.randomToken(),
            verifier = Oidc.randomToken(48),
        )
        pending = login
        Uri.parse(config.getString("authorization_endpoint")).buildUpon()
            .appendQueryParameter("response_type", "code")
            .appendQueryParameter("client_id", clientId)
            .appendQueryParameter("redirect_uri", REDIRECT_URI)
            .appendQueryParameter("scope", "openid profile email offline_access")
            .appendQueryParameter("state", login.state)
            .appendQueryParameter("nonce", login.nonce)
            .appendQueryParameter("code_challenge", Oidc.codeChallenge(login.verifier))
            .appendQueryParameter("code_challenge_method", "S256")
            .build()
            .toString()
    }

    /** Recebe o endereço de retorno, troca o código pelos tokens e confere o ID token. */
    suspend fun completeLogin(redirect: String): Result<AccountProfile> = withContext(Dispatchers.IO) {
        runCatching {
            val uri = Uri.parse(redirect)
            val login = pending ?: error("Nenhum login em andamento. Tente entrar de novo.")
            uri.getQueryParameter("error")?.let { code ->
                pending = null
                error(if (code == "access_denied") "Entrada cancelada." else "A Conta Kobbo recusou a entrada ($code).")
            }
            if (uri.getQueryParameter("state") != login.state) error("Resposta de login inesperada. Tente de novo.")
            uri.getQueryParameter("iss")?.let { if (it != issuer) error("Resposta de outro servidor.") }
            val code = uri.getQueryParameter("code") ?: error("A resposta veio sem código.")
            pending = null

            val (status, tokens) = postForm(
                discovery().getString("token_endpoint"),
                mapOf(
                    "grant_type" to "authorization_code",
                    "code" to code,
                    "redirect_uri" to REDIRECT_URI,
                    "client_id" to clientId,
                    "code_verifier" to login.verifier,
                ),
            )
            if (status != 200 || tokens == null) error("Não foi possível concluir a entrada (${tokens?.optString("error") ?: status}).")

            val newIdToken = tokens.getString("id_token")
            val claims = verifyIdToken(newIdToken, login.nonce)
            val newProfile = profileFrom(claims)
            mutex.withLock {
                idToken = newIdToken
                refreshToken = tokens.optString("refresh_token").ifEmpty { null }
                accessToken = tokens.optString("access_token").ifEmpty { null }
                accessExpiresAt = System.currentTimeMillis() + tokens.optLong("expires_in", 600) * 1000
                save(newProfile)
            }
            withContext(Dispatchers.Main) { profile = newProfile }
            newProfile
        }
    }

    /**
     * Access token válido para chamar APIs da Kobbo, renovando com o refresh token quando
     * vence. Null se a pessoa não estiver conectada ou a conta tiver sido desconectada.
     */
    suspend fun accessToken(): String? = withContext(Dispatchers.IO) {
        mutex.withLock {
            val current = accessToken
            if (current != null && System.currentTimeMillis() < accessExpiresAt - 30_000) return@withLock current
            val refresh = refreshToken ?: return@withLock null
            val (status, tokens) = runCatching {
                postForm(
                    discovery().getString("token_endpoint"),
                    mapOf("grant_type" to "refresh_token", "refresh_token" to refresh, "client_id" to clientId),
                )
            }.getOrElse { return@withLock null } // Sem rede: tenta de novo depois.
            if (status == 400 && tokens?.optString("error") == "invalid_grant") {
                // Sessão encerrada no Accounts (saiu, trocou a senha, removeu o app).
                clearLocked()
                withContext(Dispatchers.Main) { profile = null }
                return@withLock null
            }
            if (status != 200 || tokens == null) return@withLock null
            accessToken = tokens.optString("access_token").ifEmpty { null }
            accessExpiresAt = System.currentTimeMillis() + tokens.optLong("expires_in", 600) * 1000
            tokens.optString("refresh_token").ifEmpty { null }?.let { refreshToken = it } // Rotação.
            tokens.optString("id_token").ifEmpty { null }?.let { idToken = it }
            profile?.let { save(it) }
            accessToken
        }
    }

    /**
     * Desconecta o Gara: revoga o refresh token e apaga os dados guardados. Devolve o endereço
     * que encerra também a sessão da Conta Kobbo no navegador (para abrir numa aba).
     */
    suspend fun signOut(): String? = withContext(Dispatchers.IO) {
        val (refresh, hint) = mutex.withLock {
            val pair = refreshToken to idToken
            clearLocked()
            pair
        }
        withContext(Dispatchers.Main) { profile = null }
        runCatching {
            val config = discovery()
            if (refresh != null) {
                postForm(
                    config.getString("revocation_endpoint"),
                    mapOf("token" to refresh, "token_type_hint" to "refresh_token", "client_id" to clientId),
                )
            }
            Uri.parse(config.getString("end_session_endpoint")).buildUpon()
                .apply { if (hint != null) appendQueryParameter("id_token_hint", hint) }
                .appendQueryParameter("client_id", clientId)
                .appendQueryParameter("post_logout_redirect_uri", LOGOUT_REDIRECT_URI)
                .appendQueryParameter("state", Oidc.randomToken(16))
                .build()
                .toString()
        }.onFailure { Log.w("Gara", "Saída da Conta Kobbo incompleta", it) }.getOrNull()
    }

    // ---- Internos ----

    private fun verifyIdToken(token: String, nonce: String?): JSONObject {
        val claims = try {
            Oidc.verifySignature(token, jwks())
        } catch (e: Oidc.InvalidToken) {
            // A chave pode ter sido trocada (rotação): busca o JWKS de novo uma vez.
            jwks = null
            Oidc.verifySignature(token, jwks())
        }
        Oidc.checkIdTokenClaims(claims, issuer, clientId, nonce, System.currentTimeMillis() / 1000)
        return claims
    }

    private fun discovery(): JSONObject =
        discovery ?: getJson("$issuer/.well-known/openid-configuration").also { config ->
            if (config.optString("issuer") != issuer) error("Discovery de outro emissor")
            discovery = config
        }

    private fun jwks(): JSONObject = jwks ?: getJson(discovery().getString("jwks_uri")).also { jwks = it }

    private fun profileFrom(json: JSONObject) = AccountProfile(
        sub = json.getString("sub"),
        name = json.optString("name").ifEmpty { null },
        email = json.optString("email").ifEmpty { null },
        emailVerified = json.optBoolean("email_verified"),
    )

    private fun save(profile: AccountProfile) {
        val json = JSONObject()
            .put("refresh_token", refreshToken ?: "")
            .put("id_token", idToken ?: "")
            .put(
                "profile",
                JSONObject()
                    .put("sub", profile.sub)
                    .put("name", profile.name ?: "")
                    .put("email", profile.email ?: "")
                    .put("email_verified", profile.emailVerified),
            )
        store.write(json.toString())
    }

    private fun clearLocked() {
        refreshToken = null
        idToken = null
        accessToken = null
        accessExpiresAt = 0
        store.clear()
    }

    private fun getJson(url: String): JSONObject {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Accept", "application/json")
        try {
            if (connection.responseCode != 200) error("HTTP ${connection.responseCode} em $url")
            return JSONObject(connection.inputStream.bufferedReader().readText())
        } finally {
            connection.disconnect()
        }
    }

    private fun postForm(url: String, params: Map<String, String>): Pair<Int, JSONObject?> {
        val body = params.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.requestMethod = "POST"
        connection.doOutput = true
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
        connection.setRequestProperty("Accept", "application/json")
        try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            return status to text.takeIf { it.isNotBlank() }?.let { runCatching { JSONObject(it) }.getOrNull() }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val REDIRECT_URI = "br.com.kobbo.gara:/oauth2redirect"
        const val LOGOUT_REDIRECT_URI = "br.com.kobbo.gara:/logout"
    }
}

/** Arquivo do app criptografado com AES-GCM; a chave fica no Android Keystore. */
private class SecureFile(private val file: File, private val alias: String) {

    fun read(): String? {
        if (!file.exists()) return null
        val bytes = file.readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, 12))
        return String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
    }

    fun write(text: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val tmp = File(file.parentFile, "${file.name}.tmp")
        tmp.writeBytes(cipher.iv + cipher.doFinal(text.toByteArray(Charsets.UTF_8)))
        tmp.renameTo(file)
    }

    fun clear() {
        file.delete()
    }

    private fun key(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getEntry(alias, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }
}
