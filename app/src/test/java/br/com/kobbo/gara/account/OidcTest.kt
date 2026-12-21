package br.com.kobbo.gara.account

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey

class OidcTest {

    @Test
    fun `desafio PKCE igual ao exemplo da RFC 7636`() {
        assertEquals(
            "E9Melhoa2OwvFrEMTJguCHaoeK1t8URWbuGJSstw-cM",
            Oidc.codeChallenge("dBjftJeZ4CVP-mB92K27uhbUJU1p1r_wW1gFWFOEjXk"),
        )
    }

    private val keys = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()

    private fun unsigned(n: BigInteger) = Oidc.base64Url(n.toByteArray().dropWhile { it == 0.toByte() }.toByteArray())

    private fun jwks(kid: String = "k1"): JSONObject {
        val pub = keys.public as RSAPublicKey
        return JSONObject().put(
            "keys",
            JSONArray().put(
                JSONObject().put("kty", "RSA").put("kid", kid).put("n", unsigned(pub.modulus)).put("e", unsigned(pub.publicExponent))
            ),
        )
    }

    private fun sign(claims: JSONObject, kid: String = "k1"): String {
        val header = Oidc.base64Url(JSONObject().put("alg", "RS256").put("kid", kid).toString().toByteArray())
        val payload = Oidc.base64Url(claims.toString().toByteArray())
        val signer = Signature.getInstance("SHA256withRSA").apply {
            initSign(keys.private)
            update("$header.$payload".toByteArray())
        }
        return "$header.$payload.${Oidc.base64Url(signer.sign())}"
    }

    private val now = 1_800_000_000L
    private fun claims() = JSONObject()
        .put("iss", "https://accounts.kobbo.com.br")
        .put("aud", "kobbo-gara")
        .put("sub", "u1")
        .put("exp", now + 3600)
        .put("nonce", "n1")

    @Test
    fun `token assinado com a chave do JWKS passa`() {
        val parsed = Oidc.verifySignature(sign(claims()), jwks())
        Oidc.checkIdTokenClaims(parsed, "https://accounts.kobbo.com.br", "kobbo-gara", "n1", now)
        assertEquals("u1", parsed.getString("sub"))
    }

    @Test
    fun `token alterado nao passa`() {
        val token = sign(claims())
        val parts = token.split('.')
        val forged = Oidc.base64Url(claims().put("sub", "outra").toString().toByteArray())
        assertThrows(Oidc.InvalidToken::class.java) {
            Oidc.verifySignature("${parts[0]}.$forged.${parts[2]}", jwks())
        }
    }

    @Test
    fun `chave desconhecida nao passa`() {
        assertThrows(Oidc.InvalidToken::class.java) { Oidc.verifySignature(sign(claims(), kid = "k2"), jwks()) }
    }

    @Test
    fun `nonce, publico e validade sao conferidos`() {
        val issuer = "https://accounts.kobbo.com.br"
        assertThrows(Oidc.InvalidToken::class.java) { Oidc.checkIdTokenClaims(claims(), issuer, "kobbo-gara", "outro", now) }
        assertThrows(Oidc.InvalidToken::class.java) { Oidc.checkIdTokenClaims(claims(), issuer, "kobbo-search", "n1", now) }
        assertThrows(Oidc.InvalidToken::class.java) { Oidc.checkIdTokenClaims(claims(), issuer, "kobbo-gara", "n1", now + 7200) }
        assertThrows(Oidc.InvalidToken::class.java) { Oidc.checkIdTokenClaims(claims(), "https://outro", "kobbo-gara", "n1", now) }
    }
}
