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

    @Test
    fun supportsFinerAndRectangularGrids() {
        val viewport = IntSize(1080, 660)
        listOf(4 to 4, 5 to 5, 3 to 5, 6 to 6).forEach { (rows, cols) ->
            val geometry = TerrainGeometry(viewport, -.27f, .91f, 1f, gridRows = rows, gridCols = cols)
            val survey = geometry.survey
            val expectedCount = rows * cols
            assertEquals(expectedCount, survey.zones.size)
            assertEquals((0 until expectedCount).toSet(), survey.zones.map { it.index }.toSet())
            assertEquals((rows - 1) + (cols - 1), survey.dividers.size)
            survey.zones.forEach { zone ->
                assertEquals(zone.index, survey.hit(zone.anchor))
            }
            assertEquals("A1", terrainZoneName(0, cols))
            assertEquals("${'A' + rows - 1}$cols", terrainZoneName(expectedCount - 1, cols))
        }
    }

    @Test
    fun surveyBoundsResizeMoveAndCornerDragStayClamped() {
        val initial = SurveyBounds(.2f, .2f, .6f, .6f)
        val wider = initial.resized(.8f, .5f)
        assertEquals(.8f, wider.width, 0.001f)
        assertEquals(.5f, wider.height, 0.001f)
        assertEquals(true, wider.isValid)

        val tiny = initial.resized(0.01f, 0.01f)
        assertEquals(SurveyBounds.MIN_SPAN, tiny.width, 0.001f)
        assertEquals(SurveyBounds.MIN_SPAN, tiny.height, 0.001f)

        val moved = initial.moved(0.9f, -0.9f)
        assertEquals(1f, moved.right, 0.001f)
        assertEquals(0f, moved.top, 0.001f)
        assertEquals(initial.width, moved.width, 0.001f)

        val draggedTL = initial.dragCorner(0, Offset(.1f, .15f))
        assertEquals(.1f, draggedTL.left, 0.001f)
        assertEquals(.15f, draggedTL.top, 0.001f)
        assertEquals(.6f, draggedTL.right, 0.001f)

        val draggedPastMin = initial.dragCorner(2, Offset(.1f, .1f))
        assertEquals(SurveyBounds.MIN_SPAN, draggedPastMin.width, 0.001f)
        assertEquals(SurveyBounds.MIN_SPAN, draggedPastMin.height, 0.001f)
    }
}
