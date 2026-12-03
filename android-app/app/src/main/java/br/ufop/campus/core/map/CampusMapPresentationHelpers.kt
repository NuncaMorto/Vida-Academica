package br.ufop.campus.core.map

import br.ufop.campus.core.uniffi.FeatureInfo
import br.ufop.campus.core.uniffi.MapLayer
import br.ufop.campus.core.uniffi.PoiType
import java.util.Locale

/**
 * Traduz categorias técnicas de feições GeoJSON do Mapa 2D para rótulos limpos em Português (PT-BR).
 */
fun localizeCampusMapCategory(raw: String?): String? {
    val key = raw?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
    return when (key) {
        "classroom" -> "Sala de aula"
        "lab", "laboratory" -> "Laboratório"
        "library" -> "Biblioteca"
        "dining" -> "Alimentação"
        "toilet", "wc" -> "Banheiro"
        "faculty_office" -> "Secretaria / Docentes"
        "administrative" -> "Administrativo"
        "auditorium" -> "Auditório"
        "entrance" -> "Acesso"
        "bus_stop" -> "Ponto de ônibus"
        "bus_route" -> "Trajeto de ônibus"
        "parking", "parking_aisle" -> "Estacionamento"
        "academic" -> "Bloco acadêmico"
        "academic_zone" -> "Setor acadêmico"
        "campus" -> "Campus"
        "health" -> "Saúde"
        "housing" -> "Moradia estudantil"
        "sports" -> "Esportes"
        "sports_building" -> "Ginásio / Esportes"
        "soccer" -> "Campo de futebol"
        "beachvolleyball" -> "Quadra de areia"
        "park", "grass" -> "Área verde / Praça"
        "footpath" -> "Passarela"
        "steps" -> "Escadaria"
        "service_road" -> "Via interna"
        "support" -> "Apoio / Serviços"
        else -> key.replace('_', ' ').replaceFirstChar { ch ->
            if (ch.isLowerCase()) ch.titlecase(Locale.forLanguageTag("pt-BR")) else ch.toString()
        }
    }
}

/**
 * Traduz a camada geométrica [MapLayer] para um rótulo descritivo em PT-BR.
 */
fun localizeMapLayer(layer: MapLayer): String = when (layer) {
    MapLayer.CAMPUS_GROUND -> "Campus"
    MapLayer.CAMPUS_ZONE -> "Setor do campus"
    MapLayer.GREEN_AREA -> "Área verde"
    MapLayer.PARKING -> "Estacionamento"
    MapLayer.SPORTS -> "Esportes"
    MapLayer.WALKWAY -> "Via interna"
    MapLayer.BUS_ROUTE -> "Trajeto de ônibus"
    MapLayer.BUILDING -> "Prédio"
    MapLayer.ROOM -> "Sala"
    MapLayer.POI -> "Ponto de interesse"
}

/**
 * Resolve o rótulo de categoria exibido no detalhe de uma feição, com fallback para camada/tipo de transporte.
 */
fun resolveCampusFeatureCategoryLabel(feature: FeatureInfo): String? =
    localizeCampusMapCategory(feature.category) ?: when {
        feature.layer == MapLayer.BUS_ROUTE -> localizeMapLayer(MapLayer.BUS_ROUTE)
        feature.poiType == PoiType.BUS_STOP -> "Ponto de ônibus"
        else -> null
    }

/**
 * Indica se a feição selecionada representa um ponto de ônibus ou trajeto de linha de ônibus.
 */
fun isCampusTransitFeature(feature: FeatureInfo): Boolean =
    feature.layer == MapLayer.BUS_ROUTE ||
        feature.poiType == PoiType.BUS_STOP ||
        feature.category.equals("bus_stop", ignoreCase = true) ||
        feature.category.equals("bus_route", ignoreCase = true)

/**
 * Remove metadados técnicos internos (como `is_mock=true`) do texto exibido nos créditos do mapa.
 */
fun sanitizeMapAttributionText(raw: String?): String {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) {
        return "Dados cartográficos © colaboradores do OpenStreetMap (ODbL) e mapeamento acadêmico UFOP. Layouts internos de salas são representações esquemáticas para orientação estudantil."
    }
    return trimmed
        .replace(Regex("""\s*\(\s*is_mock\s*=\s*true\s*\)""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""is_mock\s*=\s*true""", RegexOption.IGNORE_CASE), "modo esquemático")
        .replace(Regex("""\s{2,}"""), " ")
        .trim()
}
