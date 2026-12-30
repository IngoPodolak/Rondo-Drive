package app.rondo.drive

import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject

/**
 * Zusatzinfos zu einem Ort von Google Places (New) – read-only, eigener Schlüssel, mit Google-Hinweis:
 * Fotos, Bewertung, Rezensionen, Öffnungszeiten, Telefon, Website, Ausstattung.
 * Braucht die "Places API (New)" im Google-Konto (zusätzlich zur Routes API) und ein Zahlungskonto.
 * Ohne Schlüssel oder ohne Treffer bleibt alles wie bisher aus OpenStreetMap. Beliebte Zeiten und eine
 * strukturierte Speisekarte liefert die API nicht; das wird nicht nachgebaut.
 */
object GPlace {
    private const val U = "https://places.googleapis.com/v1"
    const val CREDIT = "Fotos, Infos und Bewertungen: Google"
    val on get() = Store.google.isNotBlank()

    private val cache = java.util.concurrent.ConcurrentHashMap<String, Info>()
    private val miss = java.util.Collections.synchronizedSet(HashSet<String>())

    class Review(val author: String, val stars: Int, val text: String, val ago: String)
    class Info(
        val rating: Double, val count: Int, val price: Int, val summary: String,
        val phone: String, val website: String, val maps: String,
        val openNow: Boolean?, val hours: List<String>,
        val reviews: List<Review>, val photos: List<String>, val attrs: List<String>
    )

    /** Foto-URL der neuen Places API; name ist die Foto-Ressource "places/XXX/photos/YYY". */
    fun photoUrl(name: String, w: Int = 800) = "$U/$name/media?maxWidthPx=$w&key=${Store.google}"
    fun priceText(p: Int) = if (p in 1..4) "€".repeat(p) else ""

    private fun key(p: Place) = "${p.name}|${"%.3f".format(java.util.Locale.US, p.at.lat)}|${"%.3f".format(java.util.Locale.US, p.at.lon)}"

    private const val FIELDS = "places.rating,places.userRatingCount,places.priceLevel,places.editorialSummary,places.internationalPhoneNumber,places.nationalPhoneNumber,places.websiteUri,places.googleMapsUri,places.currentOpeningHours,places.regularOpeningHours,places.reviews,places.photos,places.outdoorSeating,places.dineIn,places.takeout,places.delivery,places.reservable,places.servesVegetarianFood,places.accessibilityOptions"

    /** Testet den Schlüssel gegen die Places API (New). "" = ok, sonst ein verständlicher Grund. Nicht im Hauptthread. */
    fun test(apiKey: String): String = try {
        val body = JSONObject().put("textQuery", "Café").put("maxResultCount", 1).put("languageCode", "de")
        val req = Request.Builder().url("$U/places:searchText").addHeader("X-Goog-Api-Key", apiKey).addHeader("X-Goog-FieldMask", "places.id")
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        Net.http.newCall(req).execute().use { r ->
            val t = r.body?.string() ?: ""
            if (r.isSuccessful) "" else {
                val m = try { JSONObject(t).optJSONObject("error")?.optString("message") ?: "" } catch (_: Exception) { "" }
                when {
                    m.contains("not enabled", true) || m.contains("disabled", true) || m.contains("SERVICE_DISABLED", true) -> "Places API (New) ist nicht aktiviert"
                    m.contains("billing", true) -> "Für das Google-Projekt fehlt ein Zahlungskonto"
                    m.contains("API key not valid", true) || m.contains("API_KEY_INVALID", true) -> "Der Schlüssel ist ungültig"
                    m.contains("referer", true) || m.contains("restrictions", true) -> "Der Schlüssel ist eingeschränkt (Anwendungs-/API-Beschränkung prüfen)"
                    m.isNotEmpty() -> "Google: ${m.take(120)}"
                    else -> "Places-Fehler ${r.code}"
                }
            }
        }
    } catch (_: Exception) { "Places API gerade nicht erreichbar" }

    /** Nicht im Hauptthread aufrufen. Null = kein Schlüssel, kein Treffer oder nicht erreichbar. */
    fun load(p: Place): Info? {
        if (!on || p.name.isBlank() || p.name == "Punkt auf der Karte") return null
        val k = key(p); cache[k]?.let { return it }; if (k in miss) return null
        val info = fetch(p); if (info == null) miss += k else cache[k] = info; return info
    }

    private fun fetch(p: Place): Info? {
        val body = JSONObject()
            .put("textQuery", listOf(p.name, p.sub).filter { it.isNotEmpty() }.joinToString(" "))
            .put("maxResultCount", 1).put("languageCode", "de")
            .put("locationBias", JSONObject().put("circle", JSONObject()
                .put("center", JSONObject().put("latitude", p.at.lat).put("longitude", p.at.lon))
                .put("radius", 400.0)))
        val req = Request.Builder().url("$U/places:searchText")
            .addHeader("X-Goog-Api-Key", Store.google).addHeader("X-Goog-FieldMask", FIELDS)
            .post(body.toString().toRequestBody("application/json".toMediaType())).build()
        val r = JSONObject(Net.text(req)).optJSONArray("places")?.optJSONObject(0) ?: return null
        val cur = r.optJSONObject("currentOpeningHours")
        val oh = cur ?: r.optJSONObject("regularOpeningHours")
        val hours = oh?.optJSONArray("weekdayDescriptions")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        val openNow = cur?.let { if (it.has("openNow")) it.optBoolean("openNow") else null }
        val reviews = r.optJSONArray("reviews")?.let { a -> (0 until minOf(5, a.length())).mapNotNull { i -> val x = a.getJSONObject(i)
            val t = (x.optJSONObject("text")?.optString("text") ?: x.optJSONObject("originalText")?.optString("text") ?: "").trim()
            if (t.isEmpty()) null else Review(x.optJSONObject("authorAttribution")?.optString("displayName") ?: "", x.optInt("rating"), t, x.optString("relativePublishTimeDescription")) } } ?: emptyList()
        val photos = r.optJSONArray("photos")?.let { a -> (0 until minOf(12, a.length())).mapNotNull { i -> a.getJSONObject(i).optString("name").ifBlank { null } } } ?: emptyList()
        val acc = r.optJSONObject("accessibilityOptions")
        val attrs = buildList {
            if (r.optBoolean("outdoorSeating")) add("Draußen sitzen")
            if (r.optBoolean("dineIn")) add("Vor Ort")
            if (r.optBoolean("takeout")) add("Mitnehmen")
            if (r.optBoolean("delivery")) add("Lieferung")
            if (r.optBoolean("reservable")) add("Reservierbar")
            if (r.optBoolean("servesVegetarianFood")) add("Vegetarisch")
            if (acc?.optBoolean("wheelchairAccessibleEntrance") == true) add("Barrierefrei")
        }
        val price = when (r.optString("priceLevel")) {
            "PRICE_LEVEL_INEXPENSIVE" -> 1; "PRICE_LEVEL_MODERATE" -> 2
            "PRICE_LEVEL_EXPENSIVE" -> 3; "PRICE_LEVEL_VERY_EXPENSIVE" -> 4; else -> -1
        }
        return Info(r.optDouble("rating", 0.0), r.optInt("userRatingCount"), price,
            r.optJSONObject("editorialSummary")?.optString("text") ?: "",
            r.optString("internationalPhoneNumber").ifBlank { r.optString("nationalPhoneNumber") },
            r.optString("websiteUri"), r.optString("googleMapsUri"), openNow, hours, reviews, photos, attrs)
    }
}
