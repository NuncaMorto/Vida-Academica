package br.ufop.campus.core.map

import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.round

/**
 * Transformações matemáticas puras entre coordenadas métricas do mapa (metros relativos
 * à origem local, eixo Y crescente para o Sul) e coordenadas de tela (px).
 */
data class MapViewportTransform(
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val zoomDpPerMeter: Float = 1.2f
)

data class MapPoint2D(
    val x: Float,
    val y: Float
)

data class MapRect2D(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float
)

object CampusMapMath {
    const val MIN_ZOOM_DP_PER_METER = 0.18f
    const val MAX_ZOOM_DP_PER_METER = 18.0f
    private const val DEFAULT_ZOOM_DP_PER_METER = 1.2f

    private fun safeDensityOrDefault(density: Float): Float =
        if (density.isFinite()) density.coerceAtLeast(0.5f) else 1.0f

    private fun sanitizeTransform(transform: MapViewportTransform): MapViewportTransform {
        val safeOffsetX = if (transform.offsetX.isFinite()) transform.offsetX else 0f
        val safeOffsetY = if (transform.offsetY.isFinite()) transform.offsetY else 0f
        val safeZoom = clampZoom(transform.zoomDpPerMeter)
        return if (
            safeOffsetX == transform.offsetX &&
            safeOffsetY == transform.offsetY &&
            safeZoom == transform.zoomDpPerMeter
        ) {
            transform
        } else {
            MapViewportTransform(
                offsetX = safeOffsetX,
                offsetY = safeOffsetY,
                zoomDpPerMeter = safeZoom
            )
        }
    }

    fun clampZoom(zoomDpPerMeter: Float): Float {
        if (!zoomDpPerMeter.isFinite()) return DEFAULT_ZOOM_DP_PER_METER
        return zoomDpPerMeter.coerceIn(MIN_ZOOM_DP_PER_METER, MAX_ZOOM_DP_PER_METER)
    }

    /** Converte um ponto métrico `(mapX, mapY)` para pixels na tela dado o transformador atual. */
    fun mapToScreen(
        mapX: Float,
        mapY: Float,
        transform: MapViewportTransform,
        density: Float
    ): MapPoint2D {
        val safeTransform = sanitizeTransform(transform)
        val safeX = if (mapX.isFinite()) mapX else 0f
        val safeY = if (mapY.isFinite()) mapY else 0f
        val scale = clampZoom(safeTransform.zoomDpPerMeter) * safeDensityOrDefault(density)
        return MapPoint2D(
            x = safeX * scale + safeTransform.offsetX,
            y = safeY * scale + safeTransform.offsetY
        )
    }

    /** Transformada inversa no toque: converte pixels `(screenX, screenY)` em metros `(mapX, mapY)`. */
    fun screenToMap(
        screenX: Float,
        screenY: Float,
        transform: MapViewportTransform,
        density: Float
    ): MapPoint2D {
        val safeTransform = sanitizeTransform(transform)
        val safeX = if (screenX.isFinite()) screenX else 0f
        val safeY = if (screenY.isFinite()) screenY else 0f
        val scale = clampZoom(safeTransform.zoomDpPerMeter) * safeDensityOrDefault(density)
        return MapPoint2D(
            x = (safeX - safeTransform.offsetX) / scale,
            y = (safeY - safeTransform.offsetY) / scale
        )
    }

    /** Atualiza `(offsetX, offsetY, zoom)` mantendo o ponto focal do gesto fixo sob os dedos. */
    fun applyPanAndZoom(
        current: MapViewportTransform,
        panDeltaX: Float,
        panDeltaY: Float,
        zoomFactor: Float,
        centroidX: Float,
        centroidY: Float,
        density: Float
    ): MapViewportTransform {
        val safeCurrent = sanitizeTransform(current)
        if (!panDeltaX.isFinite() ||
            !panDeltaY.isFinite() ||
            !zoomFactor.isFinite() ||
            zoomFactor <= 0f ||
            !centroidX.isFinite() ||
            !centroidY.isFinite() ||
            !density.isFinite()
        ) {
            return safeCurrent
        }
        val safeDensity = density.coerceAtLeast(0.5f)
        val oldScale = clampZoom(safeCurrent.zoomDpPerMeter) * safeDensity
        val candidateZoom = safeCurrent.zoomDpPerMeter * zoomFactor
        if (!candidateZoom.isFinite()) return safeCurrent
        val newZoom = clampZoom(candidateZoom)
        val newScale = newZoom * safeDensity

        val anchorMapX = (centroidX - safeCurrent.offsetX) / oldScale
        val anchorMapY = (centroidY - safeCurrent.offsetY) / oldScale
        val newOffsetX = centroidX - anchorMapX * newScale + panDeltaX
        val newOffsetY = centroidY - anchorMapY * newScale + panDeltaY

        if (!newOffsetX.isFinite() || !newOffsetY.isFinite() || !newZoom.isFinite()) {
            return safeCurrent
        }

        return MapViewportTransform(
            offsetX = newOffsetX,
            offsetY = newOffsetY,
            zoomDpPerMeter = newZoom
        )
    }

    /** Calcula o alvo de câmera que centraliza e enquadra `bounds` no viewport considerando margens do HUD. */
    fun computeCameraTarget(
        bounds: MapRect2D,
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        density: Float,
        paddingDp: Float = 36f,
        topInsetDp: Float = 0f,
        bottomInsetDp: Float = 0f,
        startInsetDp: Float = 0f,
        endInsetDp: Float = 0f
    ): MapViewportTransform {
        val safeDensity = safeDensityOrDefault(density)
        val safeW = if (viewportWidthPx.isFinite()) max(1f, viewportWidthPx) else 1f
        val safeH = if (viewportHeightPx.isFinite()) max(1f, viewportHeightPx) else 1f
        val safePaddingDp = if (paddingDp.isFinite()) max(0f, paddingDp) else 36f
        val safeTopInset = if (topInsetDp.isFinite()) max(0f, topInsetDp) else 0f
        val safeBottomInset = if (bottomInsetDp.isFinite()) max(0f, bottomInsetDp) else 0f
        val safeStartInset = if (startInsetDp.isFinite()) max(0f, startInsetDp) else 0f
        val safeEndInset = if (endInsetDp.isFinite()) max(0f, endInsetDp) else 0f

        val padPx = safePaddingDp * safeDensity
        val startPadPx = if (safeStartInset > 0f) max(padPx, safeStartInset * safeDensity + padPx * 0.5f) else padPx
        val endPadPx = if (safeEndInset > 0f) max(padPx, safeEndInset * safeDensity + padPx * 0.5f) else padPx
        val topPadPx = if (safeTopInset > 0f) max(padPx, safeTopInset * safeDensity + 12f * safeDensity) else padPx
        val bottomPadPx = if (safeBottomInset > 0f) max(padPx, safeBottomInset * safeDensity + 12f * safeDensity) else padPx

        val availW = max(24f, safeW - startPadPx - endPadPx)
        val availH = max(24f, safeH - topPadPx - bottomPadPx)
        val centerScreenX = startPadPx + availW * 0.5f
        val centerScreenY = topPadPx + availH * 0.5f

        if (!bounds.minX.isFinite() ||
            !bounds.minY.isFinite() ||
            !bounds.maxX.isFinite() ||
            !bounds.maxY.isFinite()
        ) {
            val safeCenterX = if (centerScreenX.isFinite()) centerScreenX else 0f
            val safeCenterY = if (centerScreenY.isFinite()) centerScreenY else 0f
            return MapViewportTransform(
                offsetX = safeCenterX,
                offsetY = safeCenterY,
                zoomDpPerMeter = DEFAULT_ZOOM_DP_PER_METER
            )
        }

        val lowX = min(bounds.minX, bounds.maxX)
        val highX = max(bounds.minX, bounds.maxX)
        val lowY = min(bounds.minY, bounds.maxY)
        val highY = max(bounds.minY, bounds.maxY)

        val rawSpanX = highX - lowX
        val rawSpanY = highY - lowY
        val spanX = if (rawSpanX.isFinite()) max(8f, rawSpanX) else 8f
        val spanY = if (rawSpanY.isFinite()) max(8f, rawSpanY) else 8f
        val targetScalePxPerMeter = min(availW / spanX, availH / spanY)
        val targetZoom = clampZoom(targetScalePxPerMeter / safeDensity)
        val finalScale = targetZoom * safeDensity

        val centerMapX = lowX + (highX - lowX) * 0.5f
        val centerMapY = lowY + (highY - lowY) * 0.5f
        val offsetX = centerScreenX - centerMapX * finalScale
        val offsetY = centerScreenY - centerMapY * finalScale

        if (!offsetX.isFinite() || !offsetY.isFinite() || !targetZoom.isFinite()) {
            return MapViewportTransform(
                offsetX = 0f,
                offsetY = 0f,
                zoomDpPerMeter = DEFAULT_ZOOM_DP_PER_METER
            )
        }

        return MapViewportTransform(
            offsetX = offsetX,
            offsetY = offsetY,
            zoomDpPerMeter = targetZoom
        )
    }

    /** Oculta rótulos secundários quando a largura do polígono em tela for menor que o texto. */
    fun shouldShowSecondaryLabel(
        bboxMinX: Float,
        bboxMaxX: Float,
        zoomDpPerMeter: Float,
        density: Float,
        textWidthPx: Float,
        marginPx: Float = 8f
    ): Boolean {
        if (!bboxMinX.isFinite() || !bboxMaxX.isFinite() || !textWidthPx.isFinite() || !marginPx.isFinite()) {
            return false
        }
        if (textWidthPx <= 0f) return false
        val scale = clampZoom(zoomDpPerMeter) * safeDensityOrDefault(density)
        val polyScreenWidthPx = (bboxMaxX - bboxMinX) * scale
        return polyScreenWidthPx >= (textWidthPx + marginPx)
    }

    /** Calcula o retângulo visível do mapa em metros com margem de folga em pixels. */
    fun visibleMapRect(
        viewportWidthPx: Float,
        viewportHeightPx: Float,
        transform: MapViewportTransform,
        density: Float,
        marginPx: Float = 48f
    ): MapRect2D {
        val safeW = if (viewportWidthPx.isFinite()) max(1f, viewportWidthPx) else 1f
        val safeH = if (viewportHeightPx.isFinite()) max(1f, viewportHeightPx) else 1f
        val safeMargin = if (marginPx.isFinite()) max(0f, marginPx) else 48f
        val topLeft = screenToMap(-safeMargin, -safeMargin, transform, density)
        val bottomRight = screenToMap(safeW + safeMargin, safeH + safeMargin, transform, density)
        return MapRect2D(
            minX = min(topLeft.x, bottomRight.x),
            minY = min(topLeft.y, bottomRight.y),
            maxX = max(topLeft.x, bottomRight.x),
            maxY = max(topLeft.y, bottomRight.y)
        )
    }

    fun rectsIntersect(a: MapRect2D, b: MapRect2D): Boolean =
        a.maxX >= b.minX && a.minX <= b.maxX && a.maxY >= b.minY && a.minY <= b.maxY

    fun bboxIntersects(
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        viewport: MapRect2D
    ): Boolean =
        maxX >= viewport.minX && minX <= viewport.maxX && maxY >= viewport.minY && minY <= viewport.maxY

    fun pointInRect(
        x: Float,
        y: Float,
        rect: MapRect2D,
        marginM: Float = 0f
    ): Boolean =
        x >= (rect.minX - marginM) &&
            x <= (rect.maxX + marginM) &&
            y >= (rect.minY - marginM) &&
            y <= (rect.maxY + marginM)

    /** Quantiza o fator de escala em buckets discretos para reutilizar `PathEffect` durante pan/zoom. */
    fun zoomDashBucket(pxPerMeter: Float): Int {
        val safeScale = if (pxPerMeter.isFinite()) max(0.1f, pxPerMeter) else 1.0f
        return round(ln(safeScale.toDouble()) * 8.0).toInt()
    }
}

/**
 * Buffer reutilizável (zero alocações por frame) para evitar sobreposição de rótulos no Canvas.
 */
class LabelCollisionBuffer(initialCapacity: Int = 64) {
    private var bounds = FloatArray(initialCapacity.coerceAtLeast(8) * 4)

    var placedCount: Int = 0
        private set

    fun reset() {
        placedCount = 0
    }

    fun tryPlace(
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        paddingPx: Float = 4f,
        ignoreLastPlaced: Boolean = false
    ): Boolean {
        if (!left.isFinite() || !top.isFinite() || !right.isFinite() || !bottom.isFinite()) {
            return false
        }
        if (right <= left || bottom <= top) {
            return false
        }
        val pad = max(0f, paddingPx)
        val pLeft = left - pad
        val pTop = top - pad
        val pRight = right + pad
        val pBottom = bottom + pad

        val checkCount = if (ignoreLastPlaced && placedCount > 0) placedCount - 1 else placedCount
        for (i in 0 until checkCount) {
            val base = i * 4
            if (pRight > bounds[base] &&
                pLeft < bounds[base + 2] &&
                pBottom > bounds[base + 1] &&
                pTop < bounds[base + 3]
            ) {
                return false
            }
        }

        val needed = (placedCount + 1) * 4
        if (needed > bounds.size) {
            bounds = bounds.copyOf(bounds.size * 2)
        }
        val base = placedCount * 4
        bounds[base] = left
        bounds[base + 1] = top
        bounds[base + 2] = right
        bounds[base + 3] = bottom
        placedCount += 1
        return true
    }
}
