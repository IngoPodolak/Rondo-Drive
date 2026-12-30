package app.rondo.drive

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NearTest {
    @Test fun oeffnungszeiten() {
        val mi = LocalDateTime.of(2026, 12, 30, 12, 0)   // Mittwoch
        assertEquals(true to "Offen bis 18:00", Near.hours("Mo-Fr 08:00-18:00; Sa 09:00-14:00", mi)); assertEquals(true to "Immer offen", Near.hours("24/7", mi))
        assertEquals(false to "Öffnet um 17:00", Near.hours("Mo-Su 11:00-11:30,17:00-22:00", mi)); assertEquals(false to "Geschlossen", Near.hours("Mo-Su 10:00-22:00; We off", mi))
        assertEquals(true to "Offen bis 02:00", Near.hours("Tu 18:00-02:00", LocalDateTime.of(2026, 12, 30, 1, 0))); assertEquals(true to "Offen bis 20:00", Near.hours("Mo-Sa 07:00-20:00; PH off", mi)); assertNull(Near.hours("sunrise-sunset", mi))
    }
    @Test fun ladesaeule() { val p = Near.parse("""{"elements":[{"type":"way","center":{"lat":50.1,"lon":8.5},"tags":{"amenity":"charging_station","operator":"Stadtwerk","socket:type2_combo:output":"150 kW","socket:type2:output":"22 kW","capacity":"4"}}]}""", Near.ALL[0]).single(); assertEquals("Stadtwerk", p.name); assertEquals("150 kW, 4 Plätze", p.more["info"]) }
    @Test fun rastplaetze() {
        fun e(lat: Double, tags: String) = """{"type":"node","lat":$lat,"lon":9.5,"tags":{$tags}}"""
        val t = """{"elements":[${e(50.0, "\"highway\":\"rest_area\",\"name\":\"Birkenhain\",\"toilets\":\"yes\"")},${e(50.1, "\"highway\":\"rest_area\",\"name\":\"Ohne\"")},${e(50.2, "\"highway\":\"rest_area\"")},${e(50.201, "\"amenity\":\"toilets\"")},${e(50.3, "\"highway\":\"services\",\"name\":\"Musterwald\"")},${e(50.4, "\"highway\":\"services\",\"name\":\"Autohof Nord\"")}]}"""
        assertEquals(listOf("Rastplatz Birkenhain", "Rastplatz", "Autohof Nord"), Stops.parse(t, Stops.WC[0]).map { it.name }); assertEquals(listOf("Rasthof Musterwald"), Stops.parse(t, Stops.WC[1]).map { it.name })
    }
    @Test fun dkv() { fun d(s: String, l: String = "DE") = Dkv.of(JSONObject(s), l)
        assertEquals("app", d("""{"brand":"JET"}""")); assertEquals("app", d("""{"name":"team tankstelle"}""")); assertEquals("card", d("""{"brand":"Frei","payment:dkv":"yes"}""")); assertEquals("maybe", d("""{"brand":"Aral"}""")); assertNull(d("""{"brand":"JET","payment:dkv":"no"}""")); assertNull(d("""{"brand":"JET"}""", "AT")); assertNull(d("""{"name":"Goldbach"}""")) }
    @Test fun kraftstoffe() { val p = Near.parse("""{"elements":[{"type":"node","lat":50.1,"lon":8.5,"tags":{"amenity":"fuel","brand":"Frei","fuel:diesel":"yes","fuel:adblue":"yes","fuel:e10":"no"}}]}""", Near.ALL[4]).single()
        assertEquals("diesel,adblue", p.more["fuels"]); assertEquals("Diesel, AdBlue", p.more["info"]); assertTrue(Dkv.has(p, "adblue")); assertFalse(Dkv.has(p, "e10")); assertFalse(Dkv.has(p, "octane_95"))
        val q = p.copy(more = emptyMap()); assertTrue(Dkv.has(q, "diesel")); assertTrue(Dkv.has(q, "")); assertFalse(Dkv.has(q, "lpg"))
        val j = Near.parse("""{"elements":[{"type":"node","lat":50.1,"lon":8.5,"tags":{"amenity":"fuel","brand":"JET","fuel:HGV_diesel":"yes"}}]}""", Near.ALL[4]).single(); assertEquals("DKV, auch mit Handy, Diesel", j.more["info"]); assertTrue(Dkv.ok(j, 2)) }
    @Test fun dkvSuche() {
        val list = DkvApi.parse("""{"results":[{"id":"st-1","name":"Tankhof Nord","street":"Ringstr. 4","zipCode":"12345","city":"Musterstadt","country":"DE","brand":"Frei","location":{"latitude":50.1,"longitude":8.5},"properties":{"appAndGoCapable":true,"latestPrice":1.799}},{"id":"st-2","name":"Autohof","location":{"latitude":50.2,"longitude":8.6},"properties":{"appAndGoCapable":false}}],"originDto":{"latitude":50.0,"longitude":8.0}}""")
        assertEquals(listOf("Tankhof Nord", "Autohof"), list.map { it.name }); assertEquals("app", list[0].more["dkv"]); assertEquals("card", list[1].more["dkv"]); assertEquals("Ringstr. 4, 12345 Musterstadt", list[0].sub); assertEquals("DKV, auch mit Handy, 1,799 €", list[0].more["info"]); assertTrue(Dkv.has(list[0], "adblue"))
        val geo = DkvApi.parse("""{"poiPayload":{"type":"FeatureCollection","features":[{"type":"Feature","properties":{"id":"f-9","appAndGoCapable":true},"geometry":{"type":"Point","coordinates":[8.7,50.3]}}]}}""").single(); assertEquals(8.7, geo.at.lon, 1e-9); assertEquals("app", geo.more["dkv"]) }
    @Test fun googleRoute() {
        val line = (0..60).map { P(10.0 + it * .002, 50.0) }; val js = line.joinToString(",") { "[${it.lon},${it.lat}]" }
        val g = Google.parse("""{"routes":[{"duration":"900s","staticDuration":"600s","distanceMeters":8580,"polyline":{"geoJsonLinestring":{"type":"LineString","coordinates":[$js]}}}]}""").single(); assertEquals(900.0, g.seconds, .1); assertEquals(300, g.delay)
        val half = Route(line, 600.0, 0, emptyList()).length / 2; val o = Route(line, 450.0, 0, listOf(Maneuver(0.0, 0.0, Kind.DEPART), Maneuver(half, 225.0, Kind.EXIT_R, "Ringweg"), Maneuver(half * 2, 450.0, Kind.ARRIVE)), source = "OpenStreetMap")
        val r = Google.guide(g, o, listOf(line[15]))!!; assertEquals(listOf(Kind.DEPART, Kind.STOP, Kind.EXIT_R, Kind.ARRIVE), r.moves.map { it.kind }); assertEquals(450.0, r.moves[2].time, 1.0); assertEquals(half, r.moves[2].at, 5.0)
        assertNull(Google.guide(g, Route(line.map { P(it.lon, it.lat + .002) }, 450.0, 0, emptyList())))
        val t = Route(line, 960.0, 200, o.moves, jams = listOf(Jam(2000.0, 3000.0, 200, 3, "JAM")), limits = listOf(Limit(0.0, 4000.0, 100)), source = "TomTom"); val far = Route(line.map { P(it.lon, it.lat + .02) }, 990.0, 0, o.moves, source = "TomTom")
        val m = Best.merge(listOf(r), listOf(t, far), true); assertEquals(listOf("Google", "TomTom"), m.map { it.source }); assertEquals("TomTom" to 960.0, m[0].rival); assertEquals(2000.0, m[0].jams.single().from, 5.0); assertEquals(100, m[0].limits.single().kmh)
        val b = Google.body(line[0], line[60], 90, true, listOf(line[5]), setOf("tollRoads")); assertFalse(b.getBoolean("computeAlternativeRoutes")); assertTrue(b.getJSONObject("routeModifiers").getBoolean("avoidTolls"))
    }
}
