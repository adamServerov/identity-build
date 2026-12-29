package app.sobran.data

import android.util.Base64
import app.sobran.BuildConfig
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.X509EncodedKeySpec
import java.time.LocalDate

/**
 * Sobran Pro licence keys: "SOBRAN-<payload>.<signature>", signed with the seller's private key
 * (tools/license/make-key.js) and checked here offline with the matching public key. No server, no account:
 * the same key restores Pro on any phone.
 */
object License {
    private const val PUBLIC_KEY = "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEiosy0q8aSmsOp5Ih5epobtF1qNjoH7cQZAp1dlK0gr+djmja2NxLs5iYcmwvDKGB/PjoQCxScRk9ssCBJofwlg=="

    data class Info(val email: String, val until: String?)

    private var lastKey: String? = null
    private var lastInfo: Info? = null
    private var lastDay: LocalDate? = null

    private fun b64(s: String): ByteArray = Base64.decode(s, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    /** The licence's owner and end date, or null when the key is missing, wrong or expired. */
    @Synchronized
    fun check(raw: String): Info? {
        val key = raw.filterNot { it.isWhitespace() }
        if (key.isBlank()) return null
        val today = LocalDate.now()
        if (key == lastKey && today == lastDay) return lastInfo
        val info = runCatching {
            val body = key.removePrefix("SOBRAN-PRO-").removePrefix("SOBRAN-")
            val dot = body.lastIndexOf('.')
            val payload = b64(body.substring(0, dot))
            val sig = b64(body.substring(dot + 1))
            val pub = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(PUBLIC_KEY, Base64.DEFAULT)))
            val ok = Signature.getInstance("SHA256withECDSA").run { initVerify(pub); update(payload); verify(sig) }
            if (!ok) return@runCatching null
            val o = Json.parseToJsonElement(String(payload, Charsets.UTF_8)).jsonObject
            if (o["p"]?.jsonPrimitive?.content != "pro") return@runCatching null
            val until = o["x"]?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
            if (until != null && LocalDate.parse(until).isBefore(today)) return@runCatching null
            val email = o["e"]?.jsonPrimitive?.content ?: ""
            // the key used by the automatic tests is public, so released apps must not accept it
            if (!BuildConfig.DEBUG && email.endsWith("@sobran.local")) return@runCatching null
            Info(email, until)
        }.getOrNull()
        lastKey = key; lastInfo = info; lastDay = today
        return info
    }

    /** PC version and sync on? Your own builds: yes. The sale app: with a valid Ultra key. Google Play build: never. */
    fun full(s: Store): Boolean = !BuildConfig.PLAY && (!BuildConfig.REQUIRE_LICENSE || check(s.settings.license) != null)

    /** Pro features on? Sobran Ultra builds: always. The sale app: with a valid key. Standard Sobran: never. */
    fun pro(s: Store): Boolean = BuildConfig.ULTRA && (!BuildConfig.REQUIRE_LICENSE || check(s.settings.license) != null)
}
