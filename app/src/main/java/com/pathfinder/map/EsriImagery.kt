package com.pathfinder.map

import com.pathfinder.BuildConfig
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.tileprovider.tilesource.TileSourcePolicy
import org.osmdroid.util.MapTileIndex

/**
 * Imagem de satélite nítida da Esri (World Imagery, ~0,5 m em muitas regiões), pelo ArcGIS
 * Location Platform com a chave do `local.properties` (`ARCGIS_API_KEY`).
 *
 * Termos (Location Platform Agreement E204, nov/2025, conferidos em nov/2026):
 * - uso em app próprio, grátis ou pago, com autenticação (3.1 c.1; E300 nota 89);
 * - guardar no aparelho, inclusive pré-baixar, **só pelo tempo dos cabeçalhos de cache** do
 *   serviço (3.1 d.6.A): hoje `Cache-Control: max-age=86400`, 24 h. Por isso estes tiles não
 *   usam o "1 ano" do resto do cache (ver [EsriTileProvider]);
 * - cada pedido serve um usuário só (3.1 d.2): tiles não são repassados entre celulares;
 * - atribuição obrigatória (3.1 d.4): [ATTRIBUTION];
 * - antes de publicar, o app precisa de termos de uso que obriguem os usuários a seguir essas
 *   regras (3.1 c.5).
 */
object EsriImagery {
    const val NAME = "Esri-World-Imagery"
    const val BASE_URL = "https://ibasemaps-api.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/"

    /** O serviço vai até o nível 23, mas o mapa do app vai até o 19. */
    const val MAX_ZOOM = 19

    /** Texto de atribuição que o serviço devolve (copyrightText). */
    const val ATTRIBUTION =
        "Powered by Esri · Source: Esri, Vantor, GeoEye, Earthstar Geographics, CNES/Airbus DS, USDA, " +
            "USGS, AeroGRID, IGN, and the GIS User Community"

    /** Versão curta, escrita sobre o mapa (a completa fica no seletor de camadas). */
    const val SHORT_ATTRIBUTION = "Powered by Esri · Esri, Vantor, Earthstar e outros"

    /** Sem cabeçalho de cache, guarda por pouco tempo (o contrato só permite o que o cabeçalho diz). */
    const val FALLBACK_MAX_AGE_MS = 60 * 60 * 1000L

    /** Validade de um pré-download, como o serviço informa hoje (24 h). */
    const val PREFETCH_VALIDITY_MS = 24 * 60 * 60 * 1000L

    /** Há chave configurada? Sem ela, a camada de satélite usa só a imagem da EOX. */
    val available: Boolean get() = BuildConfig.ARCGIS_API_KEY.isNotBlank()

    /** Endereço de um tile: a ordem do ArcGIS é nível/linha/coluna (z/y/x). */
    fun tileUrl(zoom: Int, x: Int, y: Int, key: String): String = "$BASE_URL$zoom/$y/$x?token=$key"

    /** Até quando um tile recebido agora pode ficar no aparelho. */
    fun expiresAt(cacheControl: String?, now: Long): Long {
        if (CacheHeaders.forbidsStoring(cacheControl)) return now
        val maxAge = CacheHeaders.maxAgeSeconds(cacheControl)
        return now + (maxAge?.times(1000) ?: FALLBACK_MAX_AGE_MS)
    }

    /** Criado sob demanda para que as contas acima sejam testáveis sem Android. */
    val TILE_SOURCE: OnlineTileSourceBase by lazy { source() }

    private fun source(): OnlineTileSourceBase = object : OnlineTileSourceBase(
        NAME,
        TopoMap.MIN_ZOOM,
        MAX_ZOOM,
        256,
        ".jpg",
        arrayOf(BASE_URL),
        SHORT_ATTRIBUTION,
        HeaderExpirationPolicy(),
    ) {
        override fun getTileURLString(index: Long): String =
            tileUrl(MapTileIndex.getZoom(index), MapTileIndex.getX(index), MapTileIndex.getY(index), BuildConfig.ARCGIS_API_KEY)
    }

    /**
     * Validade pelo cabeçalho do serviço, ignorando o "1 ano" que o app configura no osmdroid
     * para as curvas de nível.
     */
    private class HeaderExpirationPolicy : TileSourcePolicy(
        4,
        TileSourcePolicy.FLAG_USER_AGENT_MEANINGFUL or TileSourcePolicy.FLAG_USER_AGENT_NORMALIZED,
    ) {
        override fun computeExpirationTime(pHttpExpiresHeader: String?, pHttpCacheControlHeader: String?, pNow: Long): Long =
            expiresAt(pHttpCacheControlHeader, pNow)
    }
}

/** Leitura do cabeçalho HTTP `Cache-Control` (só o que importa para guardar tiles). */
object CacheHeaders {
    /** `max-age` em segundos, ou null se não houver. */
    fun maxAgeSeconds(cacheControl: String?): Long? =
        directives(cacheControl)
            .firstOrNull { it.startsWith("max-age=") }
            ?.substringAfter('=')
            ?.trim('"')
            ?.toLongOrNull()
            ?.coerceAtLeast(0)

    /** `no-store` ou `no-cache`: não pode ficar guardado para uso depois. */
    fun forbidsStoring(cacheControl: String?): Boolean =
        directives(cacheControl).any { it == "no-store" || it == "no-cache" }

    private fun directives(cacheControl: String?): List<String> =
        cacheControl.orEmpty().split(',').map { it.trim().lowercase() }.filter { it.isNotEmpty() }
}
