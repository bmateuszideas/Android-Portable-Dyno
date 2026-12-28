package com.roaddyno.app.chart

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChartGeometryTest {

    @Test
    fun niceCeilingRoundsUpToNiceSteps() {
        assertEquals(1.0, ChartGeometry.niceCeiling(0.0), 1e-12)
        assertEquals(1.0, ChartGeometry.niceCeiling(0.8), 1e-12)
        assertEquals(2.0, ChartGeometry.niceCeiling(1.3), 1e-12)
        assertEquals(2.5, ChartGeometry.niceCeiling(2.1), 1e-12)
        assertEquals(5.0, ChartGeometry.niceCeiling(3.0), 1e-12)
        assertEquals(1000.0, ChartGeometry.niceCeiling(732.0), 1e-9)
        assertEquals(500.0, ChartGeometry.niceCeiling(420.0), 1e-9)
    }

    @Test
    fun xAxisProjectsLinearly() {
        val axis = ChartGeometry.xAxis(7000.0, offsetPx = 100f, sizePx = 900f)
        assertEquals(0.0, axis.min, 1e-12)
        assertEquals(10000.0, axis.max, 1e-9) // niceCeiling(7000) = 10000
        assertEquals(100.0, axis.project(0.0).toDouble(), 1e-4)
        assertEquals(1000.0, axis.project(10000.0).toDouble(), 1e-4)
        assertEquals(550.0, axis.project(5000.0).toDouble(), 1e-4)
    }

    @Test
    fun yAxisIsInvertedForScreenCoordinates() {
        val axis = ChartGeometry.yAxis(400.0, offsetPx = 50f, sizePx = 500f)
        assertEquals(500.0, axis.max, 1e-9)
        assertEquals(550.0, axis.projectY(0.0).toDouble(), 1e-4)   // bottom
        assertEquals(50.0, axis.projectY(500.0).toDouble(), 1e-4)   // top
        assertTrue(axis.projectY(250.0) < axis.projectY(100.0)) // higher value -> higher on screen
    }
}
