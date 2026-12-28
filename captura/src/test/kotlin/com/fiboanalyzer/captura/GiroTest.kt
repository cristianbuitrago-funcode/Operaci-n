package com.fiboanalyzer.captura

import org.junit.Assert.assertEquals
import org.junit.Test

class GiroTest {
    @Test fun `la captura cambia de forma solo al pasar de vertical a horizontal`() {
        assertEquals(2392 to 1080, trasGiro(1080, 2392, 0, 1)); assertEquals(1080 to 2392, trasGiro(2392, 1080, 3, 0))
        assertEquals("de un lado al otro", 2392 to 1080, trasGiro(2392, 1080, 1, 3)); assertEquals(1080 to 2392, trasGiro(1080, 2392, 0, 2))
    }
}
