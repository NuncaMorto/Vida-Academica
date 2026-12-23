import CoreGraphics
import Foundation

// MARK: - Modelos Nativos do Mapa Offline 2D (Sem campo capacity)

public enum CampusMapLayer: Int, Sendable, Equatable, CaseIterable, Comparable {
    case campusGround = 0
    case campusZone = 1
    case greenArea = 2
    case parking = 3
    case sports = 4
    case walkway = 5
    case busRoute = 6
    case building = 7
    case room = 8
    case poi = 9

    public static func < (lhs: CampusMapLayer, rhs: CampusMapLayer) -> Bool {
        lhs.rawValue < rhs.rawValue
    }

    public var displayName: String {
        switch self {
        case .campusGround: return "Campus"
        case .campusZone: return "Setor do Campus"
        case .greenArea: return "Área Verde"
        case .parking: return "Estacionamento"
        case .sports: return "Esportes"
        case .walkway: return "Passarela / Via"
        case .busRoute: return "Trajeto de ônibus"
        case .building: return "Prédio"
        case .room: return "Sala"
        case .poi: return "Ponto de Interesse"
        }
    }
}

public enum CampusIndoorStatus: String, Sendable, Equatable {
    case floorplan
    case partialFloorplan
    case provisional
    case exteriorOnly
}

public enum CampusPoiType: String, Sendable, Equatable, CaseIterable, Identifiable {
    case toilet
    case facultyOffice
    case entrance
    case dining
    case library
    case parking
    case academic
    case busStop

    public var id: String { rawValue }

    public static let quickFilterCases: [CampusPoiType] = [
        .toilet,
        .dining,
        .busStop,
        .facultyOffice,
        .entrance,
        .library
    ]

    public var title: String {
        switch self {
        case .toilet: return "Banheiros"
        case .facultyOffice: return "Professores/Secretarias"
        case .entrance: return "Acessos"
        case .dining: return "Alimentação"
        case .library: return "Biblioteca"
        case .parking: return "Estacionamento"
        case .academic: return "Acadêmico"
        case .busStop: return "Pontos de ônibus"
        }
    }

    public var systemImage: String {
        switch self {
        case .toilet: return "toilet.fill"
        case .facultyOffice: return "person.text.rectangle.fill"
        case .entrance: return "door.left.hand.open"
        case .dining: return "fork.knife"
        case .library: return "books.vertical.fill"
        case .parking: return "parkingsign.circle.fill"
        case .academic: return "building.columns.fill"
        case .busStop: return "bus.fill"
        }
    }
}

public enum CampusRenderGeomKind: Sendable, Equatable {
    case polygon
    case polyline
    case point
}

public enum CampusRenderOccupancyKind: Sendable, Equatable {
    case none
    case occupied
    case noRegularClass
    case noData
    case outOfTerm
}

public struct CampusMapRect2D: Sendable, Equatable {
    public let minX: Float
    public let minY: Float
    public let maxX: Float
    public let maxY: Float

    public init(minX: Float, minY: Float, maxX: Float, maxY: Float) {
        self.minX = minX
        self.minY = minY
        self.maxX = maxX
        self.maxY = maxY
    }
}

public struct CampusFloorLabel: Sendable, Equatable, Identifiable {
    public let floor: Int32
    public let label: String
    public var id: Int32 { floor }

    public init(floor: Int32, label: String) {
        self.floor = floor
        self.label = label
    }
}

public struct CampusMapSummaryModel: Sendable, Equatable, Identifiable {
    public let campusId: String
    public let name: String
    public let city: String
    public let defaultFloor: Int32
    public let availableFloors: [Int32]
    public let floorLabels: [CampusFloorLabel]
    public let bounds: CampusMapRect2D
    public let attribution: String

    public var id: String { campusId }

    public var shortDisplayName: String {
        switch campusId {
        case "OP_MC": return "Morro do Cruzeiro"
        case "JM_ICEA": return "ICEA"
        case "MA_ICHS": return "ICHS"
        case "MA_ICSA": return "ICSA"
        default: return name
        }
    }

    public init(
        campusId: String,
        name: String,
        city: String,
        defaultFloor: Int32,
        availableFloors: [Int32],
        floorLabels: [CampusFloorLabel],
        bounds: CampusMapRect2D,
        attribution: String
    ) {
        self.campusId = campusId
        self.name = name
        self.city = city
        self.defaultFloor = defaultFloor
        self.availableFloors = availableFloors
        self.floorLabels = floorLabels
        self.bounds = bounds
        self.attribution = attribution
    }
}

public struct CampusCameraFocus: Sendable, Equatable {
    public let campusId: String
    public let featureId: String
    public let targetFloor: Int32
    public let bounds: CampusMapRect2D

    public init(campusId: String, featureId: String, targetFloor: Int32, bounds: CampusMapRect2D) {
        self.campusId = campusId
        self.featureId = featureId
        self.targetFloor = targetFloor
        self.bounds = bounds
    }
}

public struct CampusFeatureInfo: Sendable, Equatable, Identifiable {
    public let id: String
    public let campusId: String
    public let layer: CampusMapLayer
    public let code: String?
    public let name: String
    public let category: String?
    public let buildingId: String?
    public let parentId: String?
    public let floor: Int32?
    public let availableFloors: [Int32]
    public let floorLabels: [CampusFloorLabel]
    public let defaultFloor: Int32?
    public let poiType: CampusPoiType?
    public let indoorStatus: CampusIndoorStatus
    public let isMock: Bool
    public let aliases: [String]
    public let departments: [String]
    public let notes: String?
    public let minZoom: Float
    public let bounds: CampusMapRect2D
    public let labelX: Float
    public let labelY: Float
}

public struct CampusMapHit: Sendable, Equatable {
    public let feature: CampusFeatureInfo
    public let distanceMeters: Float
}

public struct CampusSlotInfo: Sendable, Equatable {
    public let campusId: String
    public let buildingId: String
    public let roomId: String
    public let roomCode: String
    public let weekday: UInt32
    public let startTime: String
    public let endTime: String
    public let kind: String
    public let label: String
    public let title: String?
    public let courseCodes: [String]
}

public enum CampusOccupancyStatus: Sendable, Equatable {
    case occupied(slot: CampusSlotInfo)
    case noRegularClass
    case noData
    case outOfTerm

    public var isOccupied: Bool {
        if case .occupied = self { return true }
        return false
    }

    public var isFree: Bool {
        self == .noRegularClass
    }

    public var displayTitle: String {
        switch self {
        case .occupied(let slot):
            return "\(slot.label) (\(slot.startTime)–\(slot.endTime))"
        case .noRegularClass:
            return "Sem aula regular agora"
        case .noData:
            return "Sem grade cadastrada para este dia/prédio"
        case .outOfTerm:
            return "Fora do período letivo / feriado"
        }
    }
}

public struct CampusSearchResult: Sendable, Equatable, Identifiable {
    public let feature: CampusFeatureInfo
    public let score: UInt32
    public let matchedField: String

    public var id: String { feature.id }

    public init(feature: CampusFeatureInfo, score: UInt32, matchedField: String) {
        self.feature = feature
        self.score = score
        self.matchedField = matchedField
    }
}

public struct CampusRoomOccupancyItem: Sendable, Equatable, Identifiable {
    public let roomId: String
    public let roomCode: String
    public let floor: Int32
    public let isMock: Bool
    public let status: CampusOccupancyStatus

    public var id: String { roomId }

    public init(
        roomId: String,
        roomCode: String,
        floor: Int32,
        isMock: Bool,
        status: CampusOccupancyStatus
    ) {
        self.roomId = roomId
        self.roomCode = roomCode
        self.floor = floor
        self.isMock = isMock
        self.status = status
    }
}

public struct CampusMapMeetingRequest: Sendable, Equatable {
    public let courseCode: String
    public let section: String
    public let weekday: UInt32
    public let startTime: String
    public let fallbackBuildingRaw: String

    public init(
        courseCode: String,
        section: String,
        weekday: UInt32,
        startTime: String,
        fallbackBuildingRaw: String
    ) {
        self.courseCode = courseCode
        self.section = section
        self.weekday = weekday
        self.startTime = startTime
        self.fallbackBuildingRaw = fallbackBuildingRaw
    }
}

public struct CampusFloorOccupancySummary: Sendable, Equatable {
    public let freeCount: Int
    public let occupiedCount: Int
    public let noDataCount: Int
    public let outOfTermCount: Int

    public var totalRooms: Int {
        freeCount + occupiedCount + noDataCount + outOfTermCount
    }

    public var hasAnyRooms: Bool {
        totalRooms > 0
    }

    public init(
        freeCount: Int = 0,
        occupiedCount: Int = 0,
        noDataCount: Int = 0,
        outOfTermCount: Int = 0
    ) {
        self.freeCount = freeCount
        self.occupiedCount = occupiedCount
        self.noDataCount = noDataCount
        self.outOfTermCount = outOfTermCount
    }
}

public enum CampusMeetingResolution: Sendable, Equatable {
    case exactRoom(campusId: String, buildingId: String, roomId: String, floor: Int32, cameraFocus: CampusCameraFocus)
    case buildingFallback(campusId: String, buildingId: String, cameraFocus: CampusCameraFocus)
    case unmapped
}

public struct CampusRenderFeature: Sendable, Equatable, Identifiable {
    public let id: String
    public let layer: CampusMapLayer
    public let geomKind: CampusRenderGeomKind
    public let ringStartIdx: UInt32
    public let ringCount: UInt32
    public let pointX: Float
    public let pointY: Float
    public let labelX: Float
    public let labelY: Float
    public let bboxMinX: Float
    public let bboxMinY: Float
    public let bboxMaxX: Float
    public let bboxMaxY: Float
    public let minZoom: Float
    public let primaryLabel: String
    public let secondaryLabel: String
    public let category: String
    public let poiType: CampusPoiType?
    public let indoorStatus: CampusIndoorStatus
    public let isMock: Bool
    public let occupancy: CampusRenderOccupancyKind
    public let occupancyLabel: String?
}

public struct CampusRenderBatch: Sendable, Equatable {
    public let campusId: String
    public let campusName: String
    public let activeFloor: Int32
    public let availableFloors: [Int32]
    public let floorLabels: [CampusFloorLabel]
    public let bounds: CampusMapRect2D
    public let attribution: String
    public let coords: [Float]
    public let ringStarts: [UInt32]
    public let ringCounts: [UInt32]
    public let items: [CampusRenderFeature]
}

// MARK: - Matemática de Transformação de Viewport

public struct CampusMapViewportTransform: Equatable, Sendable {
    public var offsetX: CGFloat
    public var offsetY: CGFloat
    public var zoomPtPerMeter: CGFloat

    public init(offsetX: CGFloat = 0, offsetY: CGFloat = 0, zoomPtPerMeter: CGFloat = 1.2) {
        self.offsetX = offsetX
        self.offsetY = offsetY
        self.zoomPtPerMeter = zoomPtPerMeter
    }
}

public enum CampusMapTransformMath {
    public static let minZoomPtPerMeter: CGFloat = 0.18
    public static let maxZoomPtPerMeter: CGFloat = 18.0
    private static let defaultZoomPtPerMeter: CGFloat = 1.2

    private static func sanitizeTransform(_ transform: CampusMapViewportTransform) -> CampusMapViewportTransform {
        let safeOffsetX = transform.offsetX.isFinite ? transform.offsetX : 0
        let safeOffsetY = transform.offsetY.isFinite ? transform.offsetY : 0
        let safeZoom = clampZoom(transform.zoomPtPerMeter)
        if safeOffsetX == transform.offsetX &&
            safeOffsetY == transform.offsetY &&
            safeZoom == transform.zoomPtPerMeter {
            return transform
        }
        return CampusMapViewportTransform(
            offsetX: safeOffsetX,
            offsetY: safeOffsetY,
            zoomPtPerMeter: safeZoom
        )
    }

    public static func clampZoom(_ zoom: CGFloat) -> CGFloat {
        guard zoom.isFinite else { return defaultZoomPtPerMeter }
        return min(max(zoom, minZoomPtPerMeter), maxZoomPtPerMeter)
    }

    public static func mapToScreen(
        mapX: CGFloat,
        mapY: CGFloat,
        transform: CampusMapViewportTransform
    ) -> CGPoint {
        let safeTransform = sanitizeTransform(transform)
        let safeX = mapX.isFinite ? mapX : 0
        let safeY = mapY.isFinite ? mapY : 0
        let scale = clampZoom(safeTransform.zoomPtPerMeter)
        return CGPoint(
            x: safeX * scale + safeTransform.offsetX,
            y: safeY * scale + safeTransform.offsetY
        )
    }

    public static func screenToMap(
        screenPoint: CGPoint,
        transform: CampusMapViewportTransform
    ) -> (x: Float, y: Float) {
        let safeTransform = sanitizeTransform(transform)
        let safeX = screenPoint.x.isFinite ? screenPoint.x : 0
        let safeY = screenPoint.y.isFinite ? screenPoint.y : 0
        let scale = clampZoom(safeTransform.zoomPtPerMeter)
        return (
            Float((safeX - safeTransform.offsetX) / scale),
            Float((safeY - safeTransform.offsetY) / scale)
        )
    }

    public static func applyPanAndZoom(
        current: CampusMapViewportTransform,
        panDelta: CGSize,
        zoomFactor: CGFloat,
        centroid: CGPoint
    ) -> CampusMapViewportTransform {
        let safeCurrent = sanitizeTransform(current)
        guard panDelta.width.isFinite,
              panDelta.height.isFinite,
              zoomFactor.isFinite,
              zoomFactor > 0,
              centroid.x.isFinite,
              centroid.y.isFinite else {
            return safeCurrent
        }
        let oldScale = clampZoom(safeCurrent.zoomPtPerMeter)
        let candidateZoom = safeCurrent.zoomPtPerMeter * zoomFactor
        guard candidateZoom.isFinite else { return safeCurrent }
        let newZoom = clampZoom(candidateZoom)
        let anchorMapX = (centroid.x - safeCurrent.offsetX) / oldScale
        let anchorMapY = (centroid.y - safeCurrent.offsetY) / oldScale
        let newOffsetX = centroid.x - anchorMapX * newZoom + panDelta.width
        let newOffsetY = centroid.y - anchorMapY * newZoom + panDelta.height
        guard newOffsetX.isFinite, newOffsetY.isFinite, newZoom.isFinite else {
            return safeCurrent
        }

        return CampusMapViewportTransform(
            offsetX: newOffsetX,
            offsetY: newOffsetY,
            zoomPtPerMeter: newZoom
        )
    }

    public static func computeCameraTarget(
        bounds: CampusMapRect2D,
        viewportSize: CGSize,
        paddingPt: CGFloat = 36,
        topInsetPt: CGFloat = 0,
        bottomInsetPt: CGFloat = 0,
        leadingInsetPt: CGFloat = 0,
        trailingInsetPt: CGFloat = 0
    ) -> CampusMapViewportTransform {
        let safeW = viewportSize.width.isFinite ? max(1, viewportSize.width) : 1
        let safeH = viewportSize.height.isFinite ? max(1, viewportSize.height) : 1
        let safePadding = paddingPt.isFinite ? max(0, paddingPt) : 36
        let safeTopInset = topInsetPt.isFinite ? max(0, topInsetPt) : 0
        let safeBottomInset = bottomInsetPt.isFinite ? max(0, bottomInsetPt) : 0
        let safeLeadingInset = leadingInsetPt.isFinite ? max(0, leadingInsetPt) : 0
        let safeTrailingInset = trailingInsetPt.isFinite ? max(0, trailingInsetPt) : 0

        let startPad = safeLeadingInset > 0 ? max(safePadding, safeLeadingInset + safePadding * 0.5) : safePadding
        let endPad = safeTrailingInset > 0 ? max(safePadding, safeTrailingInset + safePadding * 0.5) : safePadding
        let topPad = safeTopInset > 0 ? max(safePadding, safeTopInset + 12) : safePadding
        let bottomPad = safeBottomInset > 0 ? max(safePadding, safeBottomInset + 12) : safePadding

        let availW = max(24, safeW - startPad - endPad)
        let availH = max(24, safeH - topPad - bottomPad)
        let centerScreenX = startPad + availW * 0.5
        let centerScreenY = topPad + availH * 0.5

        guard bounds.minX.isFinite, bounds.minY.isFinite, bounds.maxX.isFinite, bounds.maxY.isFinite else {
            return CampusMapViewportTransform(
                offsetX: centerScreenX.isFinite ? centerScreenX : 0,
                offsetY: centerScreenY.isFinite ? centerScreenY : 0,
                zoomPtPerMeter: defaultZoomPtPerMeter
            )
        }

        let lowX = CGFloat(min(bounds.minX, bounds.maxX))
        let highX = CGFloat(max(bounds.minX, bounds.maxX))
        let lowY = CGFloat(min(bounds.minY, bounds.maxY))
        let highY = CGFloat(max(bounds.minY, bounds.maxY))
        let rawSpanX = highX - lowX
        let rawSpanY = highY - lowY
        let spanX = rawSpanX.isFinite ? max(8, rawSpanX) : 8
        let spanY = rawSpanY.isFinite ? max(8, rawSpanY) : 8
        let targetZoom = clampZoom(min(availW / spanX, availH / spanY))

        let centerMapX = lowX + (highX - lowX) * 0.5
        let centerMapY = lowY + (highY - lowY) * 0.5
        let offsetX = centerScreenX - centerMapX * targetZoom
        let offsetY = centerScreenY - centerMapY * targetZoom

        guard offsetX.isFinite, offsetY.isFinite, targetZoom.isFinite else {
            return CampusMapViewportTransform(
                offsetX: 0,
                offsetY: 0,
                zoomPtPerMeter: defaultZoomPtPerMeter
            )
        }

        return CampusMapViewportTransform(
            offsetX: offsetX,
            offsetY: offsetY,
            zoomPtPerMeter: targetZoom
        )
    }

    public static func shouldShowSecondaryLabel(
        bboxMinX: Float,
        bboxMaxX: Float,
        zoomPtPerMeter: CGFloat,
        textWidthPt: CGFloat,
        marginPt: CGFloat = 8
    ) -> Bool {
        guard bboxMinX.isFinite, bboxMaxX.isFinite, textWidthPt.isFinite, marginPt.isFinite, textWidthPt > 0 else {
            return false
        }
        let polyScreenWidth = CGFloat(bboxMaxX - bboxMinX) * clampZoom(zoomPtPerMeter)
        return polyScreenWidth >= (textWidthPt + marginPt)
    }

    public static func visibleMapRect(
        viewportSize: CGSize,
        transform: CampusMapViewportTransform,
        marginPt: CGFloat = 48
    ) -> CampusMapRect2D {
        let safeW = viewportSize.width.isFinite ? max(1, viewportSize.width) : 1
        let safeH = viewportSize.height.isFinite ? max(1, viewportSize.height) : 1
        let safeMargin = marginPt.isFinite ? max(0, marginPt) : 48
        let topLeft = screenToMap(
            screenPoint: CGPoint(x: -safeMargin, y: -safeMargin),
            transform: transform
        )
        let bottomRight = screenToMap(
            screenPoint: CGPoint(x: safeW + safeMargin, y: safeH + safeMargin),
            transform: transform
        )
        return CampusMapRect2D(
            minX: min(topLeft.x, bottomRight.x),
            minY: min(topLeft.y, bottomRight.y),
            maxX: max(topLeft.x, bottomRight.x),
            maxY: max(topLeft.y, bottomRight.y)
        )
    }

    public static func rectsIntersect(_ a: CampusMapRect2D, _ b: CampusMapRect2D) -> Bool {
        a.maxX >= b.minX && a.minX <= b.maxX && a.maxY >= b.minY && a.minY <= b.maxY
    }

    public static func bboxIntersects(
        minX: Float,
        minY: Float,
        maxX: Float,
        maxY: Float,
        viewport: CampusMapRect2D
    ) -> Bool {
        maxX >= viewport.minX && minX <= viewport.maxX && maxY >= viewport.minY && minY <= viewport.maxY
    }

    public static func pointInRect(
        x: Float,
        y: Float,
        rect: CampusMapRect2D,
        marginM: Float = 0
    ) -> Bool {
        x >= (rect.minX - marginM) &&
            x <= (rect.maxX + marginM) &&
            y >= (rect.minY - marginM) &&
            y <= (rect.maxY + marginM)
    }
}

public struct CampusLabelCollisionChecker {
    private var placedRects: [CGRect]

    public init(initialCapacity: Int = 64) {
        self.placedRects = []
        self.placedRects.reserveCapacity(max(8, initialCapacity))
    }

    public mutating func reset() {
        placedRects.removeAll(keepingCapacity: true)
    }

    public mutating func tryPlace(_ rect: CGRect, padding: CGFloat = 4, ignoreLastPlaced: Bool = false) -> Bool {
        guard rect.width > 0,
              rect.height > 0,
              rect.minX.isFinite,
              rect.minY.isFinite,
              rect.width.isFinite,
              rect.height.isFinite else {
            return false
        }
        let pad = max(0, padding)
        let padded = rect.insetBy(dx: -pad, dy: -pad)
        let existingSlice = ignoreLastPlaced && !placedRects.isEmpty
            ? placedRects.dropLast()
            : placedRects[...]
        for existing in existingSlice where padded.intersects(existing) {
            return false
        }
        placedRects.append(rect)
        return true
    }
}

public enum CampusMapPresentationHelpers {
    public static func localizeCategory(_ raw: String?) -> String? {
        guard let trimmed = raw?.trimmingCharacters(in: .whitespacesAndNewlines),
              !trimmed.isEmpty else {
            return nil
        }
        switch trimmed.lowercased() {
        case "classroom": return "Sala de aula"
        case "lab", "laboratory": return "Laboratório"
        case "library": return "Biblioteca"
        case "dining": return "Alimentação"
        case "toilet", "wc": return "Banheiro"
        case "faculty_office": return "Secretaria / Docentes"
        case "administrative": return "Administrativo"
        case "auditorium": return "Auditório"
        case "entrance": return "Acesso"
        case "bus_stop": return "Ponto de ônibus"
        case "bus_route": return "Trajeto de ônibus"
        case "parking", "parking_aisle": return "Estacionamento"
        case "academic": return "Bloco acadêmico"
        case "academic_zone": return "Setor acadêmico"
        case "campus": return "Campus"
        case "health": return "Saúde"
        case "housing": return "Moradia estudantil"
        case "sports": return "Esportes"
        case "sports_building": return "Ginásio / Esportes"
        case "soccer": return "Campo de futebol"
        case "beachvolleyball": return "Quadra de areia"
        case "park", "grass": return "Área verde / Praça"
        case "footpath": return "Passarela"
        case "steps": return "Escadaria"
        case "service_road": return "Via interna"
        case "support": return "Apoio / Serviços"
        default:
            return trimmed.replacingOccurrences(of: "_", with: " ").capitalized
        }
    }

    public static func sanitizeAttribution(_ raw: String?) -> String {
        let trimmed = raw?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        if trimmed.isEmpty {
            return "Dados cartográficos © colaboradores do OpenStreetMap (ODbL) e mapeamento acadêmico UFOP. Layouts internos de salas são representações esquemáticas para orientação estudantil."
        }
        let noParenMock = trimmed.replacingOccurrences(
            of: #"\s*\(\s*is_mock\s*=\s*true\s*\)"#,
            with: "",
            options: [.regularExpression, .caseInsensitive]
        )
        let noRawMock = noParenMock.replacingOccurrences(
            of: #"is_mock\s*=\s*true"#,
            with: "modo esquemático",
            options: [.regularExpression, .caseInsensitive]
        )
        let collapsed = noRawMock.replacingOccurrences(
            of: #"\s{2,}"#,
            with: " ",
            options: .regularExpression
        )
        return collapsed.trimmingCharacters(in: .whitespacesAndNewlines)
    }
}
