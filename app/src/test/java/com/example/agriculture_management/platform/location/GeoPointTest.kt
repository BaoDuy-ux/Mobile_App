package com.example.agriculture_management.platform.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeoPointTest {

    @Test
    fun isValid_checksPresenceFinitenessAndRange() {
        assertTrue(GeoPoint.isValid(11.9404, 108.4583))
        assertTrue(GeoPoint.isValid(-90.0, 180.0))
        assertTrue(GeoPoint.isValid(90.0, -180.0))
        assertFalse(GeoPoint.isValid(null, 108.4583))
        assertFalse(GeoPoint.isValid(11.9404, null))
        assertFalse(GeoPoint.isValid(90.0001, 0.0))
        assertFalse(GeoPoint.isValid(0.0, -180.0001))
        assertFalse(GeoPoint.isValid(Double.NaN, 0.0))
        assertFalse(GeoPoint.isValid(0.0, Double.POSITIVE_INFINITY))
    }

    @Test
    fun parse_returnsNullForInvalidCoordinates() {
        assertNull(GeoPoint.parse(null, null))
        assertNull(GeoPoint.parse(10.0, 200.0))
        assertNotNull(GeoPoint.parse(11.9404, 108.4583))
    }

    @Test
    fun formatsPointForDisplayGeoSchemeAndMapsUrl() {
        val point = GeoPoint(11.9404, 108.4583)
        assertEquals("11.94040, 108.45830", point.format())
        assertEquals("geo:11.940400,108.458300?q=11.940400,108.458300", point.geoUri())
        assertEquals(
            "https://www.google.com/maps/search/?api=1&query=11.940400,108.458300",
            point.mapsUrl()
        )
    }
}
