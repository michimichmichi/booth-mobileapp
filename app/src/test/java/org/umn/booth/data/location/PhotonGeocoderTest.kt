package org.umn.booth.data.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotonGeocoderTest {
    @Test
    fun parsesIndonesianFeaturesAndSkipsOtherCountries() {
        val json = """
            {"features":[
              {"properties":{"countrycode":"SG","name":"Elsewhere"},
               "geometry":{"type":"Point","coordinates":[103.8,1.35]}},
              {"properties":{"countrycode":"ID","name":"Kopi Nako","street":"Jl. Gading Serpong",
               "housenumber":"1","district":"Gading Serpong","city":"Tangerang","state":"Banten"},
               "geometry":{"type":"Point","coordinates":[106.6275,-6.2415]}}
            ]}
        """.trimIndent()

        val places = parsePhotonPlaces(json)

        assertEquals(1, places.size)
        val place = places.single()
        assertEquals("Kopi Nako", place.label)
        assertEquals(-6.2415, place.latitude, 0.00001)
        assertEquals(106.6275, place.longitude, 0.00001)
        assertTrue(place.address.contains("Gading Serpong"))
        assertTrue(place.address.contains("Tangerang"))
    }

    @Test
    fun ignoresMalformedJsonAndRespectsLimit() {
        assertEquals(0, parsePhotonPlaces("not json").size)
        val features = (1..3).joinToString(",") { index ->
            """{"properties":{"countrycode":"ID","name":"Place $index"},
                "geometry":{"type":"Point","coordinates":[106.6,-6.2]}}"""
        }
        val places = parsePhotonPlaces("""{"features":[$features]}""", limit = 2)
        assertEquals(2, places.size)
    }

    @Test
    fun buildsSimplerQueryVariantsForBlockAndUnitAddresses() {
        val variants = queryVariants("Ruko Illago Grande, Blk. F No.30")
        assertTrue("Ruko Illago Grande" in variants)
        assertEquals("Ruko Illago Grande, Blk. F No.30", variants.first())

        val noComma = queryVariants("Ruko Illago Grande Blk F No 30")
        assertTrue(noComma.any { it.equals("Ruko Illago Grande", ignoreCase = true) })
    }

    @Test
    fun parsesNominatimFallbackResults() {
        val json = """
            [
              {"lat":"-6.2575","lon":"106.6183","name":"Universitas Multimedia Nusantara",
               "display_name":"Universitas Multimedia Nusantara, Gading Serpong, Tangerang, Banten, Indonesia"},
              {"lat":"-6.2","lon":"106.6","display_name":"Jalan Gading Serpong, Tangerang, Banten, Indonesia"}
            ]
        """.trimIndent()

        val places = parseNominatimPlaces(json)

        assertEquals(2, places.size)
        assertEquals("Universitas Multimedia Nusantara", places[0].label)
        assertEquals(-6.2575, places[0].latitude, 0.00001)
        assertEquals(106.6183, places[0].longitude, 0.00001)
        assertEquals("Jalan Gading Serpong", places[1].label)
    }
}
