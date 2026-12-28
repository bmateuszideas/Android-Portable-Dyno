package com.roaddyno.app.dyno

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TyreGeometryTest {

    @Test
    fun parsesSidewallMarking() {
        val tyre = TyreGeometry.parse("225/45 R17")
        assertEquals(225, tyre.widthMm)
        assertEquals(45, tyre.aspectPercent)
        assertEquals(17.0, tyre.rimInches, 1e-9)
    }

    @Test
    fun computesRadiusFromMarking() {
        // diameter = 17*25.4 + 2*225*0.45 = 634.3 mm
        val tyre = TyreGeometry.parse("225/45 R17")
        assertEquals(0.6343, tyre.diameterM, 1e-9)
        assertEquals(0.31715, tyre.radiusM, 1e-9)
    }

    @Test
    fun rejectsMalformedMarking() {
        assertThrows { TyreGeometry.parse("225-45-17") }
        assertThrows { TyreGeometry.parse("abc") }
    }

    @Test
    fun wheelAngularVelocityIsSpeedOverRadius() {
        val tyre = TyreGeometry.parse("225/45 R17")
        assertEquals(10.0 / tyre.radiusM, tyre.wheelAngularVelocity(10.0), 1e-9)
        assertTrue(tyre.wheelAngularVelocity(10.0) > 0)
    }

    private inline fun assertThrows(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected IllegalArgumentException")
        } catch (expected: IllegalArgumentException) {
            // ok
        }
    }
}
