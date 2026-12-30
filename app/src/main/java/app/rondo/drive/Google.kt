package app.rondo.drive

import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Google-Routen mit Verkehr. Übernommen werden Verlauf, Fahrzeit und Entfernung; Googles Wegbeschreibung darf im EWR nicht
 * zusammen mit einer Karte gezeigt werden. Abbiegehinweise und Spuren entstehen deshalb aus OpenStreetMap entlang derselben Strecke.
 */
object Google {
    const val FREE = 4800    // knapp unter dem monatlichen Freikontingent
    private val month get() = java.time.YearMonth.now().toString()
    val used: Int get() = Store.get("google.n").split("/").let { if (it[0] == month) it.getOrNull(1)?.toIntOrNull() ?: 0 else 0 }
    val on get() = Store.google.isNotBlank() && used < FREE

    fun body(a: P, b: P, heading: Int?, more: Boolean, stops: List<P>, avoid: Set<String>): JSONObject {
        fun pt(p: P, h: Int? = null) = JSONObject().put("location", JSONObject().put("latLng", JSONObject().put("latitude", p.lat).put("longitude", p.lon)).apply { if (h != null) put("heading", h) })
        return JSONObject().put("origin", pt(a, heading)).put("destination", pt(b)).put("travelMode", "DRIVE").put("routingPreference", "TRAFFIC_AWARE").put("polylineQuality", "HIGH_QUALITY").put("polylineEncoding", "GEO_JSON_LINESTRING").put("computeAlternativeRoutes", more && stops.isEmpty())
            .apply { if (stops.isNotEmpty()) put("intermediates", JSONArray(stops.map { pt(it) })); if (avoid.isNotEmpty()) put("routeModifiers", JSONObject().put("avoidTolls", "tollRoads" in avoid).put("avoidHighways", "motorways" in avoid).put("avoidFerries", "ferries" in avoid)) }
    }
    fun raw(a: P, b: P, heading: Int?, more: Boolean, stops: List<P>, avoid: Set<String>, key: String = Store.google): List<Route> {
        synchronized(this) { Store.set("google.n", "$month/${used + 1}") }
        return parse(Net.text(Request.Builder().url("https://routes.googleapis.com/directions/v2:computeRoutes").header("X-Goog-Api-Key", key).header("X-Goog-FieldMask", "routes.duration,routes.staticDuration,routes.distanceMeters,routes.polyline")
            .post(body(a, b, heading, more, stops, avoid).toString().toRequestBody(Net.JSON)).build()))
    }
    fun parse(t: String): List<Route> = JSONObject(t).optJSONArray("routes").objs().mapNotNull { r ->
        fun sec(k: String) = r.optString(k).removeSuffix("s").toDoubleOrNull() ?: 0.0
        val c = r.optJSONObject("polyline")?.optJSONObject("geoJsonLinestring")?.optJSONArray("coordinates") ?: return@mapNotNull null
        val pts = (0 until c.length()).map { val q = c.getJSONArray(it); P(q.getDouble(0), q.getDouble(1)) }; if (pts.size < 2) return@mapNotNull null
        Route(pts, sec("duration"), (sec("duration") - sec("staticDuration")).toInt().coerceAtLeast(0), emptyList(), source = "Google")
    }
    /** Abbiegehinweise und Spuren einer frei berechneten Route [o] auf die Google-Strecke [g] übertragen; null, wenn beide nicht dieselbe Straße nehmen. */
    fun guide(g: Route, o: Route, stops: List<P> = emptyList()): Route? {
        val n = 80; val hit = (0..n).count { o.near(g.at(g.length * it / n)).second < 40 }; if (hit < n * .97) return null
        val k = if (o.seconds > 0) g.seconds / o.seconds else 1.0; var last = 0.0; val moves = ArrayList<Maneuver>()
        for (x in o.moves) { val end = x.kind in Routing.ARR; val (m, d) = if (end) g.length to 0.0 else g.near(o.at(x.at), last, g.length); if (d > 40) continue; moves += x.copy(at = m, time = if (end) g.seconds else x.time * k); last = m }
        for (s in stops) { val m = g.near(s).first; moves += Maneuver(m, g.seconds * m / g.length, Kind.STOP) }
        return Route(g.pts, g.seconds, g.delay, moves.sortedBy { it.at }, Routing.take(g, o), source = "Google")
    }
    fun find(a: P, b: P, heading: Int?, more: Boolean, stops: List<P>, avoid: Set<String>) = raw(a, b, heading, more, stops, avoid).take(if (more) 3 else 1).mapNotNull { g ->
        listOf(3500, 1200).firstNotNullOfOrNull { step -> val n = (g.length / step).toInt().coerceIn(2, 90); try { guide(g, Routing.along((0..n).map { g.at(g.length * it / n) }), stops) } catch (_: Exception) { null } } }

    /** ÖPNV-Verbindungen (Bus, Bahn, Tram) mit Abfahrtszeiten über die Google Routes API. Braucht den Google-Schlüssel mit aktiver Routes API. */
    fun transit(a: P, b: P, key: String = Store.google): List<Transit> {
        fun pt(p: P) = JSONObject().put("location", JSONObject().put("latLng", JSONObject().put("latitude", p.lat).put("longitude", p.lon)))
        val body = JSONObject().put("origin", pt(a)).put("destination", pt(b)).put("travelMode", "TRANSIT").put("computeAlternativeRoutes", true)
            .put("polylineEncoding", "GEO_JSON_LINESTRING").put("languageCode", "de-DE")
        synchronized(this) { Store.set("google.n", "$month/${used + 1}") }
        val fm = "routes.duration,routes.polyline,routes.legs.steps.travelMode,routes.legs.steps.distanceMeters,routes.legs.steps.staticDuration,routes.legs.steps.transitDetails"
        return parseTransit(Net.text(Request.Builder().url("https://routes.googleapis.com/directions/v2:computeRoutes").header("X-Goog-Api-Key", key).header("X-Goog-FieldMask", fm)
            .post(body.toString().toRequestBody(Net.JSON)).build()))
    }
    fun parseTransit(t: String): List<Transit> = JSONObject(t).optJSONArray("routes").objs().mapNotNull { r ->
        fun sec(o: JSONObject?, k: String) = o?.optString(k)?.removeSuffix("s")?.toDoubleOrNull() ?: 0.0
        val c = r.optJSONObject("polyline")?.optJSONObject("geoJsonLinestring")?.optJSONArray("coordinates")
        val pts = if (c == null) emptyList() else (0 until c.length()).map { val q = c.getJSONArray(it); P(q.getDouble(0), q.getDouble(1)) }
        val legs = ArrayList<TLeg>(); var firstDep: String? = null
        for (leg in r.optJSONArray("legs").objs()) for (s in leg.optJSONArray("steps").objs()) {
            val td = s.optJSONObject("transitDetails")
            if (td == null) { val m = s.optDouble("distanceMeters", 0.0); if (m < 5) continue
                legs += TLeg(false, "", "walk", 0, "", "", "", "", "", 0, m, sec(s, "staticDuration")) }
            else { val lv = td.optJSONObject("localizedValues"); val line = td.optJSONObject("transitLine"); val veh = line?.optJSONObject("vehicle")
                fun clock(k: String) = lv?.optJSONObject(k)?.optJSONObject("time")?.optString("text").orEmpty()
                val dep = clock("departureTime"); val arr = clock("arrivalTime"); if (firstDep == null) firstDep = td.optJSONObject("stopDetails")?.optString("departureTime")
                val col = line?.optString("color")?.takeIf { it.startsWith("#") }?.let { try { android.graphics.Color.parseColor(it) } catch (_: Exception) { 0 } } ?: 0
                legs += TLeg(true, (line?.optString("nameShort")?.ifBlank { line.optString("name") }).orEmpty(), veh?.optString("type").orEmpty(),
                    col, td.optJSONObject("stopDetails")?.optJSONObject("departureStop")?.optString("name").orEmpty(), td.optJSONObject("stopDetails")?.optJSONObject("arrivalStop")?.optString("name").orEmpty(),
                    dep, arr, td.optString("headsign"), td.optInt("stopCount"), 0.0, sec(s, "staticDuration")) }
        }
        if (legs.none { it.transit }) return@mapNotNull null
        val starts = firstDep?.let { try { (java.time.Instant.parse(it).toEpochMilli() - System.currentTimeMillis()) / 60000 } catch (_: Exception) { -1L } } ?: -1L
        Transit(legs.firstOrNull { it.transit }?.dep.orEmpty(), legs.lastOrNull { it.transit }?.arr.orEmpty(), sec(r, "duration"), starts, legs, pts)
    }.sortedBy { it.seconds }.take(5)
}

/** Google und TomTom nebeneinander: gleiche Strecke wird zu einem Vorschlag mit beiden Fahrzeiten. */
object Best {
    private val pool = Executors.newCachedThreadPool()
    fun find(a: P, b: P, heading: Int?, more: Int, stops: List<P> = emptyList()): List<Route> {
        val by = Store.get("route.by", "beide"); val no = Store.avoid; val google = Google.on && by != "tomtom"
        val g = if (google) pool.submit(Callable { Google.find(a, b, heading, more > 0, stops, no) }) else null
        val needed = !google || Store.tomtom.isNotBlank()
        val t = if (needed) try { Routing.find(a, b, heading, Store.tomtom, more, stops, no) } catch (e: Exception) { if (g == null) throw e else emptyList() } else emptyList()
        val gl = try { g?.get(25, java.util.concurrent.TimeUnit.SECONDS) ?: emptyList() } catch (_: Exception) { emptyList() }
        if (gl.isEmpty()) return t.ifEmpty { Routing.find(a, b, heading, "", more, stops, no) }
        return merge(gl, t.filter { it.source == "TomTom" }, by == "beide")
    }
    fun same(x: Route, y: Route) = abs(x.length - y.length) < x.length * .04 && listOf(.1, .25, .4, .5, .6, .75, .9).all { x.near(y.at(y.length * it)).second < 60 }
    /** Google steht vorn; TomTom steuert Staus, Tempolimits und eigene Strecken bei. */
    fun merge(gl: List<Route>, tl: List<Route>, both: Boolean): List<Route> {
        val left = tl.toMutableList()
        for (g in gl) { borrow(g, tl); val t = left.firstOrNull { same(g, it) } ?: continue; g.rival = "TomTom" to t.seconds; left -= t }
        return if (!both) gl else (listOf(gl.first()) + left.take(1) + (gl.drop(1) + left.drop(1)).sortedBy { it.seconds }).take(3)
    }
    fun borrow(g: Route, tl: List<Route>) { fun part(t: Route, a: Double, b: Double): Pair<Double, Double>? { val (x, d) = g.near(t.at(a)); val (y, e) = g.near(t.at(b)); return if (d < 30 && e < 30 && y > x && abs((y - x) - (b - a)) < 60 + (b - a) * .15) x to y else null }
        val jams = ArrayList<Jam>(); val lim = ArrayList<Limit>(); val land = ArrayList<Stretch>()
        for (t in tl) { t.jams.forEach { j -> part(t, j.from, j.to)?.let { (x, y) -> if (jams.none { it.from < y && it.to > x }) jams += j.copy(from = x, to = y) } }; t.limits.forEach { j -> part(t, j.from, j.to)?.let { (x, y) -> if (lim.none { it.from < y - 1 && it.to > x + 1 }) lim += j.copy(from = x, to = y) } }; t.countries.forEach { j -> part(t, j.from, j.to)?.let { (x, y) -> if (land.none { it.from < y - 1 && it.to > x + 1 }) land += j.copy(from = x, to = y) } } }
        g.jams = jams.sortedBy { it.from }; g.limits = lim.sortedBy { it.from }; g.countries = land.sortedBy { it.from }; g.mapped = tl.any { same(g, it) } }
}

/** Tankstellen für DKV-Kunden. Eine offene Liste gibt es nicht: Grundlage sind OpenStreetMap und die von DKV genannten Marken in Deutschland. */
object Dkv {
    const val APP = "com.dkveuroservice.mobileappkit"
    private val GO = Regex("^(jet|hem|q ?1|team|sprint|go|hoyer|bay ?wa|tankpool ?24)\\b", RegexOption.IGNORE_CASE)
    private val CARD = Regex("^(aral|bp|shell|esso|total|star|orlen|avia|eni|agip|omv|tamoil|raiffeisen|westfalen|bft|classic|oil!?)\\b", RegexOption.IGNORE_CASE)
    /** „app“ = auch mit dem Handy, „card“ = Karte, „maybe“ = nach Marke wahrscheinlich, null = unbekannt oder nein. */
    fun of(g: JSONObject, land: String = Drive.land): String? { val pay = g.optString("payment:dkv"); if (pay == "no") return null; val names = listOf("brand", "operator", "name").map { g.optString(it).trim() }.filter { it.isNotEmpty() }
        return when { land in setOf("", "DE") && names.any { GO.containsMatchIn(it) } -> "app"; pay == "yes" -> "card"; names.any { CARD.containsMatchIn(it) } -> "maybe"; else -> null } }
    fun say(s: String?) = when (s) { "app" -> "DKV, auch mit Handy"; "card" -> "DKV"; "maybe" -> "DKV wahrscheinlich"; else -> "" }
    fun ok(p: Place, mode: Int) = when (mode) { 1 -> p.more["dkv"] != null; 2 -> p.more["dkv"] == "app"; else -> true }
    fun open(c: android.content.Context) = c.packageManager.getLaunchIntentForPackage(APP)?.let { c.startActivity(it); true } ?: false
    fun installed(c: android.content.Context) = c.packageManager.getLaunchIntentForPackage(APP) != null
    /** Kundenportal; dieselbe Adresse nimmt auch die DKV App als Link an. Anmeldung und Rechnungen laufen dort. */
    const val WEB = "https://my.dkv-mobility.com"

    /** Kraftstoffe nach OpenStreetMap (fuel:…=yes). „" heißt alle. */
    val FUELS = linkedMapOf("" to "Alle", "diesel" to "Diesel", "octane_95" to "Super", "e10" to "E10", "adblue" to "AdBlue", "lpg" to "LPG")
    fun fuels(g: JSONObject) = FUELS.keys.filter { it.isNotEmpty() && (g.optString("fuel:$it") == "yes" || (it == "diesel" && g.optString("fuel:HGV_diesel") == "yes")) }
    /** Ohne eingetragene Sorten bleiben Diesel und Super sichtbar, das gibt es fast überall; AdBlue, E10 und LPG nur, wenn eingetragen. */
    fun has(p: Place, f: String) = f.isEmpty() || p.more["src"] == "dkv" || p.more["fuels"]?.split(",")?.contains(f) ?: (f == "diesel" || f == "octane_95")

    /** Bezahlen starten: Die DKV App öffnet sich an dieser Tankstelle, dort Säule wählen und freigeben. Der Vorgang wird gemerkt, damit Rondo Drive danach nachfragt. */
    fun pay(c: android.content.Context, p: Place): Boolean {
        val u = android.net.Uri.parse("geo:${p.at.lat},${p.at.lon}?q=${p.at.lat},${p.at.lon}(${android.net.Uri.encode(p.name)})")
        val ok = try { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, u).setPackage(APP)); true } catch (_: Exception) { open(c) }
        if (ok) { val e = JSONObject().put("t", System.currentTimeMillis()).put("name", p.name).put("state", "offen"); Store.set("dkv.open", e.toString()); keep(e) }
        return ok }
    /** Letzte Bezahlvorgänge, neueste zuerst. */
    fun log(): List<JSONObject> = try { JSONArray(Store.get("dkv.log", "[]")).objs() } catch (_: Exception) { emptyList() }
    private fun keep(e: JSONObject) = Store.set("dkv.log", JSONArray((listOf(e) + log().filter { it.optLong("t") != e.optLong("t") }).take(20)).toString())
    /** Offener Vorgang, nach dem gefragt wird: frühestens 20 s nach dem Start, höchstens 3 Stunden lang. */
    fun pending(now: Long = System.currentTimeMillis()): JSONObject? = try { JSONObject(Store.get("dkv.open")).takeIf { now - it.optLong("t") in 20_000L..10_800_000L } } catch (_: Exception) { null }
    fun mark(e: JSONObject, s: String) { Store.set("dkv.open", ""); keep(e.put("state", s)) }
}
