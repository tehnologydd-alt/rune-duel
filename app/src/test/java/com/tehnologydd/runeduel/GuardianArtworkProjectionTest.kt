package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class GuardianArtworkProjectionTest {
    @Test fun frontFacesAreSelectedWithoutRearOrEdgeFaces(){
        val p=GuardianArtworkProjection
        assertTrue(p.frontTriangle(0f,0f,0f,1f,0f,0f,0f,1f,0f))
        assertFalse(p.frontTriangle(0f,0f,0f,0f,1f,0f,1f,0f,0f))
        assertFalse(p.frontTriangle(0f,0f,0f,0f,1f,0f,0f,0f,1f))
        assertFalse(p.frontTriangle(0f,0f,0f,0f,0f,0f,0f,0f,0f))
    }
}
