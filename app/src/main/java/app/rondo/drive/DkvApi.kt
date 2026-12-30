package app.rondo.drive

import android.net.Uri
import android.util.Base64
import okhttp3.FormBody
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * DKV-Konto direkt in Rondo Drive: dieselbe Anmeldung (Keycloak mit PKCE) und dieselbe Tankstellensuche wie die DKV App 9.6.2.
 * Gelesen aus der App: Anmeldung über my.dkv-mobility.com/auth/realms/dkv, Client „dkv-app“, Rückleitung com.dkveuroservice.mobileappkit://oauth2redirect;
 * API unter my.dkv-mobility.com/apidnext/, Token im Kopf „AccessToken: Bearer …“, Suche next-gen-app-bff/pois/v3/{domain}/search/box/list.
 */
object DkvApi {
    private const val AUTH = "https://my.dkv-mobility.com/auth/realms/dkv/protocol/openid-connect"
    private const val API = "https://my.dkv-mobility.com/apidnext/"
    const val CLIENT = "dkv-app"
    const val BACK = "com.dkveuroservice.mobileappkit://oauth2redirect"
    val ready get() = Store.get("dkv.refresh").isNotEmpty()
    val user get() = Store.get("dkv.user")

    class Login(val url: String, val verifier: String, val state: String)
    fun login(): Login { val r = SecureRandom(); fun rnd(n: Int) = b64(ByteArray(n).also { r.nextBytes(it) })
        val v = rnd(48); val st = rnd(16); val ch = b64(MessageDigest.getInstance("SHA-256").digest(v.toByteArray(Charsets.US_ASCII)))
        val u = Uri.parse("$AUTH/auth").buildUpon().appendQueryParameter("client_id", CLIENT).appendQueryParameter("response_type", "code").appendQueryParameter("redirect_uri", BACK)
            .appendQueryParameter("scope", "openid email profile offline_access").appendQueryParameter("state", st).appendQueryParameter("code_challenge", ch).appendQueryParameter("code_challenge_method", "S256").build().toString()
        return Login(u, v, st) }
    private fun b64(b: ByteArray) = Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)

    /** Nach der Anmeldeseite: Code gegen Token tauschen, dann den Namen holen. */
    fun finish(code: String, verifier: String) { token(FormBody.Builder().add("grant_type", "authorization_code").add("code", code).add("redirect_uri", BACK).add("client_id", CLIENT).add("code_verifier", verifier).build())
        val me = try { JSONObject(Net.text(Request.Builder().url("$AUTH/userinfo").header("Authorization", "Bearer ${access()}").build())) } catch (_: Exception) { null }
        Store.set("dkv.user", me?.let { listOf(it.optString("name"), it.optString("email"), it.optString("preferred_username")).firstOrNull { s -> s.isNotBlank() } } ?: "DKV-Konto") }
    private fun token(b: FormBody) { val j = JSONObject(Net.text(Request.Builder().url("$AUTH/token").post(b).build()))
        Store.set("dkv.access", j.getString("access_token")); j.optString("refresh_token").takeIf { it.isNotEmpty() }?.let { Store.set("dkv.refresh", it) }
        Store.set("dkv.until", (System.currentTimeMillis() + j.optLong("expires_in", 300) * 1000 - 30000).toString()) }
    /** Gültiges Token; läuft es ab, wird es mit dem gespeicherten Refresh-Token erneuert. */
    @Synchronized fun access(): String { if ((Store.get("dkv.until").toLongOrNull() ?: 0L) > System.currentTimeMillis()) return Store.get("dkv.access")
        val r = Store.get("dkv.refresh"); if (r.isEmpty()) throw HttpFail(401, "Nicht bei DKV angemeldet")
        try { token(FormBody.Builder().add("grant_type", "refresh_token").add("refresh_token", r).add("client_id", CLIENT).build()) } catch (e: HttpFail) { if (e.code == 400 || e.code == 401) logout(); throw e }
        return Store.get("dkv.access") }
    fun logout() { for (k in listOf("dkv.access", "dkv.refresh", "dkv.until", "dkv.user")) Store.set(k, "") }

    private fun post(path: String, body: JSONObject): String = Net.text(Request.Builder().url(API + path).header("AccessToken", "Bearer ${access()}")
        .header("X-App-Platform", "android").header("X-App-Platform-Version", android.os.Build.VERSION.RELEASE ?: "").header("X-App-Version", "9.6.2").post(body.toString().toRequestBody(Net.JSON)).build())

    /** Kraftstoff für die Preise; die DKV App kennt für APP&GO nur PETROL95 und DIESEL. */
    fun material(fuel: String) = if (fuel == "octane_95" || fuel == "e10") "PETROL95" else "DIESEL"

    /** Tankstellen aus der DKV-Suche in einem Kasten um den Standort (Zoom 12, wie die App beim Kartenausschnitt). */
    fun fuel(at: P, km: Double = 8.0, material: String = "DIESEL"): List<Place> {
        val dLat = km / 111.0; val dLon = km / (111.0 * Math.cos(Math.toRadians(at.lat)))
        val b = JSONObject().put("westLongitude", at.lon - dLon).put("eastLongitude", at.lon + dLon).put("southLatitude", at.lat - dLat).put("northLatitude", at.lat + dLat).put("zoomLevel", 12)
            .put("originDto", JSONObject().put("latitude", at.lat).put("longitude", at.lon)).put("sortBy", "DISTANCE").put("currency", "EUR").put("priceQuotation", "GROSS").put("material", material).put("page", 0).put("size", 50)
        var bad: Exception? = null
        for (d in listOf("FUEL", "fuel")) try { return parse(post("next-gen-app-bff/pois/v3/$d/search/box/list", b)).sortedBy { Geo.dist(at, it.at) } } catch (e: HttpFail) { bad = e; if (e.code == 401 || e.code == 403) break }
        throw bad!! }

    /** Antwort lesen, ohne sich auf die Hülle festzulegen: jedes Objekt mit Lage und Name oder Kennung ist eine Tankstelle. */
    fun parse(t: String): List<Place> { val out = ArrayList<Place>()
        fun walk(o: Any?) { when (o) { is JSONArray -> for (i in 0 until o.length()) walk(o.opt(i)); is JSONObject -> { val p = place(o); if (p != null) out += p else for (k in o.keys()) walk(o.opt(k)) } } }
        walk(JSONTokener(t).nextValue()); return out.distinctBy { it.more["dkvId"] ?: "${it.name}/${it.at.lat}/${it.at.lon}" } }
    private fun place(o: JSONObject): Place? {
        val props = listOfNotNull(o, o.optJSONObject("properties"), o.optJSONObject("properties")?.optJSONObject("properties"))
        fun str(k: String) = props.firstNotNullOfOrNull { (it.opt(k) as? String)?.takeIf { s -> s.isNotBlank() } }
        val loc = props.firstNotNullOfOrNull { it.optJSONObject("location") ?: it.optJSONObject("locationDto") }
        val g = o.optJSONObject("geometry")?.optJSONArray("coordinates")
        val at = when { loc != null && loc.has("latitude") && loc.has("longitude") -> P(loc.getDouble("longitude"), loc.getDouble("latitude")); g != null && g.length() >= 2 && g.opt(0) is Number -> P(g.getDouble(0), g.getDouble(1)); else -> return null }
        val id = str("id") ?: props.firstNotNullOfOrNull { it.opt("id")?.takeIf { x -> x is Number }?.toString() }; val brand = str("brand") ?: props.firstNotNullOfOrNull { it.optJSONObject("brand")?.optString("name")?.takeIf { s -> s.isNotBlank() } }
        val name = str("name") ?: brand; if (id == null && name == null) return null
        val go = props.any { it.optBoolean("appAndGoCapable", false) || it.optJSONObject("appAndGo") != null }
        val price = props.firstNotNullOfOrNull { p -> listOf(p.optJSONObject("stationPrice")?.opt("latestPriceGross"), p.optJSONObject("stationPrice")?.opt("latestPrice"), p.opt("latestPrice")).firstOrNull { it is Number } as Number? }
        val more = LinkedHashMap<String, String>(); more["src"] = "dkv"; more["dkv"] = if (go) "app" else "card"; id?.let { more["dkvId"] = it }
        more["info"] = listOfNotNull(Dkv.say(more["dkv"]), price?.let { "%.3f €".format(java.util.Locale.GERMANY, it.toDouble()) }).joinToString(", ")
        val sub = listOfNotNull(str("street"), listOfNotNull(str("zipCode"), str("city")).joinToString(" ").takeIf { it.isNotBlank() }).joinToString(", ")
        return Place(name ?: "Tankstelle", sub, at, str("country") ?: "", more) }
}
