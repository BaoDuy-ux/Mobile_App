package com.example.agriculture_management.platform.location

import java.util.Locale

data class GeoPoint(val latitude: Double, val longitude: Double) {
    fun format(): String = String.format(Locale.US, "%.5f, %.5f", latitude, longitude)

    fun geoUri(): String = String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f", latitude, longitude, latitude, longitude)

    fun mapsUrl(): String =
        String.format(Locale.US, "https://www.google.com/maps/search/?api=1&query=%.6f,%.6f", latitude, longitude)

    companion object {
        fun isValid(latitude: Double?, longitude: Double?): Boolean =
            latitude != null && longitude != null &&
                latitude.isFinite() && longitude.isFinite() &&
                latitude in -90.0..90.0 && longitude in -180.0..180.0

        fun parse(latitude: Double?, longitude: Double?): GeoPoint? =
            if (isValid(latitude, longitude)) GeoPoint(latitude!!, longitude!!) else null
    }
}
