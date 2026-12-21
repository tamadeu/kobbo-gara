package br.com.kobbo.gara.account

import org.json.JSONObject
import java.math.BigInteger
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

/** Peças do OpenID Connect sem dependência do Android, para poder testar no JVM. */
object Oidc {

    private val random = SecureRandom()

    fun base64Url(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    fun decodeBase64Url(text: String): ByteArray = Base64.getUrlDecoder().decode(text)

    /** Texto aleatório seguro para state, nonce e code_verifier. */
    fun randomToken(bytes: Int = 32): String = base64Url(ByteArray(bytes).also(random::nextBytes))

    /** PKCE S256 (RFC 7636): o desafio é o SHA-256 do verificador, em base64url. */
    fun codeChallenge(verifier: String): String =
        base64Url(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))

    class InvalidToken(message: String) : Exception(message)

    /**
     * Confere a assinatura RS256 de um JWT com as chaves do JWKS e devolve as claims.
     * Lança [InvalidToken] se a chave não existir ou a assinatura não bater.
     */
    fun verifySignature(jwt: String, jwks: JSONObject): JSONObject {
        val parts = jwt.split('.')
        if (parts.size != 3) throw InvalidToken("formato inválido")
        val header = JSONObject(String(decodeBase64Url(parts[0]), Charsets.UTF_8))
        if (header.optString("alg") != "RS256") throw InvalidToken("algoritmo ${header.optString("alg")} não aceito")
        val kid = header.optString("kid")

        val keys = jwks.optJSONArray("keys") ?: throw InvalidToken("JWKS sem chaves")
        val jwk = (0 until keys.length()).map { keys.getJSONObject(it) }
            .firstOrNull { it.optString("kid") == kid && it.optString("kty") == "RSA" }
            ?: throw InvalidToken("chave $kid não encontrada")

        val publicKey = KeyFactory.getInstance("RSA").generatePublic(
            RSAPublicKeySpec(
                BigInteger(1, decodeBase64Url(jwk.getString("n"))),
                BigInteger(1, decodeBase64Url(jwk.getString("e"))),
            )
        )
        val verifier = Signature.getInstance("SHA256withRSA")
        verifier.initVerify(publicKey)
        verifier.update("${parts[0]}.${parts[1]}".toByteArray(Charsets.US_ASCII))
        if (!verifier.verify(decodeBase64Url(parts[2]))) throw InvalidToken("assinatura inválida")

        return JSONObject(String(decodeBase64Url(parts[1]), Charsets.UTF_8))
    }

    /** Regras do ID token (OIDC Core 3.1.3.7): emissor, público, validade e nonce. */
    fun checkIdTokenClaims(claims: JSONObject, issuer: String, clientId: String, nonce: String?, nowSeconds: Long) {
        if (claims.optString("iss") != issuer) throw InvalidToken("emissor errado")
        val aud = claims.opt("aud")
        val audiences = when (aud) {
            is String -> listOf(aud)
            is org.json.JSONArray -> (0 until aud.length()).map { aud.optString(it) }
            else -> emptyList()
        }
        if (clientId !in audiences) throw InvalidToken("token de outro app")
        if (claims.optLong("exp") + 60 < nowSeconds) throw InvalidToken("token expirado")
        if (nonce != null && claims.optString("nonce") != nonce) throw InvalidToken("nonce não confere")
        if (claims.optString("sub").isBlank()) throw InvalidToken("token sem sub")
    }
}
