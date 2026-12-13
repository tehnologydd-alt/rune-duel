package com.tehnologydd.runeduel

import org.junit.Assert.*
import org.junit.Test

class GuardianArtworkProjectionTest {
    @Test fun darkAndTransparentBordersAreRejected(){
        val p=GuardianArtworkProjection
        assertFalse(p.usablePixel(0x006a6862))
        assertFalse(p.usablePixel(0xff030303.toInt()))
        assertTrue(p.usablePixel(0xff68645b.toInt()))
    }
    @Test fun shadowRecoveryPreservesHighlightsAndRaisesDarkMidtones(){
        val p=GuardianArtworkProjection
        val dark=0xff303840.toInt()
        assertTrue(p.luminance(p.recoverColor(dark))>p.luminance(dark))
        assertEquals(0xffffffff.toInt(),p.recoverColor(0xffffffff.toInt()))
        val blue=p.recoverColor(0xff1550bb.toInt())
        assertTrue((blue and 255)>((blue ushr 8) and 255))
        assertEquals(255,blue ushr 24)
    }
    @Test fun frontFacesAreSelectedWithoutRearOrEdgeFaces(){
        val p=GuardianArtworkProjection
        assertTrue(p.frontTriangle(0f,0f,0f,1f,0f,0f,0f,1f,0f))
        assertFalse(p.frontTriangle(0f,0f,0f,0f,1f,0f,1f,0f,0f))
        assertFalse(p.frontTriangle(0f,0f,0f,0f,1f,0f,0f,0f,1f))
        assertFalse(p.frontTriangle(0f,0f,0f,0f,0f,0f,0f,0f,0f))
    }
}
