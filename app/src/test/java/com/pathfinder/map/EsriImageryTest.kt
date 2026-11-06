package com.pathfinder.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EsriImageryTest {
    @Test
    fun urlNaOrdemNivelLinhaColuna() {
        assertEquals(
            "https://ibasemaps-api.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/16/36044/23914?token=K",
            EsriImagery.tileUrl(zoom = 16, x = 23914, y = 36044, key = "K"),
        )
    }

    @Test
    fun validadeVemDoCabecalho() {
        // O serviço responde hoje com max-age=86400: 24 h.
        assertEquals(1_000L + 86_400_000L, EsriImagery.expiresAt("max-age=86400", now = 1_000L))
        assertEquals(1_000L + 60_000L, EsriImagery.expiresAt("public, max-age=60", now = 1_000L))
    }

    @Test
    fun semCabecalhoGuardaPoucoTempo() {
        assertEquals(5L + EsriImagery.FALLBACK_MAX_AGE_MS, EsriImagery.expiresAt(null, now = 5L))
        assertEquals(5L + EsriImagery.FALLBACK_MAX_AGE_MS, EsriImagery.expiresAt("public", now = 5L))
    }

    @Test
    fun noStoreNaoGuarda() {
        assertEquals(7L, EsriImagery.expiresAt("no-store", now = 7L))
        assertEquals(7L, EsriImagery.expiresAt("max-age=600, no-cache", now = 7L))
    }

    @Test
    fun leituraDoCacheControl() {
        assertEquals(86_400L, CacheHeaders.maxAgeSeconds("Max-Age=86400"))
        assertEquals(30L, CacheHeaders.maxAgeSeconds("private, max-age=\"30\""))
        assertEquals(0L, CacheHeaders.maxAgeSeconds("max-age=-5"))
        assertNull(CacheHeaders.maxAgeSeconds("max-age=abc"))
        assertNull(CacheHeaders.maxAgeSeconds(""))
        assertTrue(CacheHeaders.forbidsStoring("NO-STORE"))
        assertFalse(CacheHeaders.forbidsStoring("max-age=86400"))
    }
}
