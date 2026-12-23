package com.example.agriculture_management.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FieldTerrainGeometryTest {
    @Test
    fun zoneSelectionFollowsOrbitAndZoom() {
        val viewport = IntSize(1080, 660)
        val views = listOf(
            TerrainGeometry(viewport, -.38f, .63f, 1f),
            TerrainGeometry(viewport, 1.77f, .87f, 1.45f),
            TerrainGeometry(viewport, 3.21f, .4f, .8f)
        )

        views.forEach { geometry ->
            val survey = geometry.survey
            assertEquals((0..8).toSet(), survey.zones.map { it.index }.toSet())
            survey.zones.forEach { zone ->
                assertEquals(zone.index, survey.hit(zone.anchor))
                zone.face.forEach { corner ->
                    val offCenter = zone.anchor + (corner - zone.anchor) * .12f
                    assertEquals(zone.index, survey.hit(offCenter))
                }
            }
            assertNull(survey.hit(Offset(-2000f, -2000f)))
        }
    }

    @Test
    fun selectionRespectsDividersAndClippedCornersInTheSurveyFootprint() {
        val bounds = SurveyBounds(.15f, .21f, .81f, .76f)
        val survey = SurveyLayout(bounds) { it }
        assertEquals(3, survey.hit(bounds.at(.32f, .48f)))
        assertEquals(4, survey.hit(bounds.at(.34f, .48f)))
        assertEquals(7, survey.hit(bounds.at(.34f, .78f)))
        assertNull(survey.hit(bounds.at(.99f, .01f)))
        assertNull(survey.hit(bounds.at(.01f, .99f)))
    }
}
