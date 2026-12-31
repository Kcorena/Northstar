package com.kcorena.gpsjoystick.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CoordinateParserTest {
    @Test
    fun parsesCommaWhitespaceAndChineseComma() {
        val expected = GeoPoint(-36.8485, 174.7633)
        assertEquals(expected, CoordinateParser.parse("-36.8485, 174.7633"))
        assertEquals(expected, CoordinateParser.parse("-36.8485 174.7633"))
        assertEquals(expected, CoordinateParser.parse("-36.8485，174.7633"))
        assertEquals(expected, CoordinateParser.parse("－３６．８４８５，１７４．７６３３"))
    }

    @Test
    fun rejectsMalformedAndOutOfRangeCoordinates() {
        assertNull(CoordinateParser.parse("not a coordinate"))
        assertNull(CoordinateParser.parse("91, 0"))
        assertNull(CoordinateParser.parse("0, 181"))
    }
}
