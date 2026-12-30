package app.rondo.drive

import okhttp3.Request
import org.json.JSONObject

/**
 * Zusatzinfos zu einem Ort von Google Places (read-only, eigener Schlüssel, mit Google-Hinweis):
 * Fotos, Bewertung, Rezensionen, Öffnungszeiten, Telefon, Website, Ausstattung.
 * Braucht die "Places API" im Google-Konto (zusätzlich zur Routes API). Ohne Schlüssel oder ohne
 * Treffer bleibt alles wie bisher aus OpenStreetMap. Google liefert KEINE beliebten Zeiten und keine
 * strukturierte Speisekarte über die API – nur in der Google-Maps-App; das wird hier nicht nachgebaut.
 */
object GPlace {
    private const val U = "https://maps.googleapis.com/maps/api/place"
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

    fun photoUrl(ref: String, w: Int = 800) = "$U/photo?maxwidth=$w&photo_reference=$ref&key=${Store.google}"
    fun priceText(p: Int) = if (p in 1..4) "€".repeat(p) else ""

    private fun key(p: Place) = "${p.name}|${"%.3f".format(java.util.Locale.US, p.at.lat)}|${"%.3f".format(java.util.Locale.US, p.at.lon)}"

    /** Nicht im Hauptthread aufrufen. Null = kein Schlüssel, kein Treffer oder nicht erreichbar. */
    fun load(p: Place): Info? {
        if (!on || p.name.isBlank() || p.name == "Punkt auf der Karte") return null
        val k = key(p); cache[k]?.let { return it }; if (k in miss) return null
        val id = findId(p); if (id == null) { miss += k; return null }
        val info = details(id); if (info == null) miss += k else cache[k] = info; return info
    }

    private fun findId(p: Place): String? {
        val q = java.net.URLEncoder.encode(listOf(p.name, p.sub).filter { it.isNotEmpty() }.joinToString(" "), "UTF-8")
        val u = "$U/findplacefromtext/json?input=$q&inputtype=textquery&fields=place_id&locationbias=point:${p.at.lat},${p.at.lon}&language=de&key=${Store.google}"
        val j = JSONObject(Net.text(Request.Builder().url(u).build()))
        if (j.optString("status") != "OK") return null
        return j.optJSONArray("candidates")?.optJSONObject(0)?.optString("place_id")?.ifBlank { null }
    }

    private const val FIELDS = "rating,user_ratings_total,price_level,editorial_summary,formatted_phone_number,website,url,opening_hours,reviews,photos,wheelchair_accessible_entrance,serves_vegetarian_food,outdoor_seating,dine_in,takeout,delivery,reservable"
    private fun details(id: String): Info? {
        val u = "$U/details/json?place_id=$id&language=de&fields=$FIELDS&key=${Store.google}"
        val j = JSONObject(Net.text(Request.Builder().url(u).build()))
        if (j.optString("status") != "OK") return null
        val r = j.optJSONObject("result") ?: return null
        val oh = r.optJSONObject("opening_hours")
        val hours = oh?.optJSONArray("weekday_text")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        val openNow = if (oh != null && oh.has("open_now")) oh.optBoolean("open_now") else null
        val reviews = r.optJSONArray("reviews")?.let { a -> (0 until minOf(5, a.length())).map { i -> val x = a.getJSONObject(i)
            Review(x.optString("author_name"), x.optInt("rating"), x.optString("text").trim(), x.optString("relative_time_description")) }.filter { it.text.isNotEmpty() } } ?: emptyList()
        val photos = r.optJSONArray("photos")?.let { a -> (0 until minOf(12, a.length())).mapNotNull { i -> a.getJSONObject(i).optString("photo_reference").ifBlank { null } } } ?: emptyList()
        val attrs = buildList {
            if (r.optBoolean("outdoor_seating")) add("Draußen sitzen")
            if (r.optBoolean("dine_in")) add("Vor Ort")
            if (r.optBoolean("takeout")) add("Mitnehmen")
            if (r.optBoolean("delivery")) add("Lieferung")
            if (r.optBoolean("reservable")) add("Reservierbar")
            if (r.optBoolean("serves_vegetarian_food")) add("Vegetarisch")
            if (r.optBoolean("wheelchair_accessible_entrance")) add("Barrierefrei")
        }
        return Info(r.optDouble("rating", 0.0), r.optInt("user_ratings_total"), r.optInt("price_level", -1),
            r.optJSONObject("editorial_summary")?.optString("overview") ?: "",
            r.optString("formatted_phone_number"), r.optString("website"), r.optString("url"),
            openNow, hours, reviews, photos, attrs)
    }
}
