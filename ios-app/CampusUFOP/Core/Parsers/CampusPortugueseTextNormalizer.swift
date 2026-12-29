import Foundation

#if canImport(CampusCoreFFI)
import CampusCoreFFI
#endif

// MARK: - Normalizador PT-BR UFOP (Delegação UniFFI -> CampusCoreFFI)

public enum CampusPortugueseTextNormalizer {

    private static let extraPreservedAcronyms: Set<String> = [
        "AB", "CD", "EF", "QA", "BD", "UI", "UX", "ML", "DL",
        "CG", "RC", "RH", "CI",
        "TCC", "EAD", "POO", "PID", "CLP", "PLC", "CAD", "CAM", "CNC",
        "API", "SQL", "HTTP", "HTTPS", "JSON", "HTML", "CSS", "XML", "PDF", "JWT",
        "SSH", "TCP", "UDP", "DNS", "CLI", "SDK", "FFI", "JVM", "CPU", "GPU", "RAM", "ROM",
        "LED", "IOT", "NLP", "LLM", "RU", "ENEM", "SISU", "ABNT", "NBR", "ISO",
        "IEEE", "ACM", "DNA", "RNA", "ATP", "SUS", "OMS", "ONU", "OAB", "CREA",
        "BCC", "UFOP", "ICEB", "ICEA", "ICHS", "ICSA", "NTI", "CGTI",
        "PROGRAD", "PROPP", "PROEX", "PRACE",
        "DECOM", "DECAT", "DEFIS", "DEMAT", "DEQUI", "DEPRO", "DECIV", "DEMEC",
        "DEGEO", "DEMIN", "DEMET", "DEAMB", "DEELT", "DECEA", "DECSI", "DEENP"
    ]

    private static let ambiguousPreservedAcronyms: Set<String> = [
        "IA", "TI", "SI", "AI", "ES", "LP", "SD", "IC", "DOU", "SO", "SUB", "PET"
    ]

    private static let nonCourseCodePrefixes: Set<String> = [
        "CEP", "CPF", "CNPJ", "UFOP", "ICEB", "ICEA", "ICHS", "ICSA",
        "MEC", "SISU", "ENEM", "SALA", "BLOC", "BLOCO", "LAB"
    ]

    private static let portugueseLowercaseParticles: Set<String> = [
        "A", "O", "E", "AS", "OS", "AO", "AOS", "DE", "DA", "DO", "DAS", "DOS",
        "EM", "NA", "NO", "NAS", "NOS", "OU", "UM", "UMA", "SE", "COM", "POR",
        "PARA", "PELA", "PELO", "SOB", "SEM"
    ]

    private static let titleAbbreviationPrefixes: Set<String> = [
        "prof", "profa", "dr", "dra", "sr", "sra", "eng", "me", "msc", "phd"
    ]

    /// Normaliza textos acadêmicos da UFOP (nomes de disciplinas, cursos e departamentos)
    /// para PT-BR com acentuação restaurada, preservando siglas e algarismos romanos.
    public static func normalizeUfopPortugueseText(_ raw: String) -> String {
        guard !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return "" }
        #if canImport(CampusCoreFFI)
        let normalized = CampusCoreFFI.normalizeUfopPortugueseText(raw: raw)
        #else
        let normalized = fallbackNormalizeUfopPortugueseText(raw)
        #endif
        return restorePreservedAcronyms(raw: raw, normalized: normalized)
    }

    /// Remove acentos/diacríticos e converte para minúsculas de forma estável em PT-BR.
    public static func stripDiacriticsLower(_ value: String) -> String {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.stripDiacriticsLower(value: value)
        #else
        return value
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .folding(options: [.diacriticInsensitive, .caseInsensitive], locale: Locale(identifier: "pt_BR"))
            .lowercased()
        #endif
    }

    /// Formata títulos de avaliações importados em CAIXA ALTA para Title Case amigável em PT-BR,
    /// preservando siglas acadêmicas (EDO, P1, P2, TP1, TCC, códigos de disciplina) e romanos.
    public static func formatAcademicAssessmentTitle(_ raw: String) -> String {
        guard !raw.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty else { return "" }
        #if canImport(CampusCoreFFI)
        let formatted = CampusCoreFFI.formatAcademicAssessmentTitle(raw: raw)
        #else
        let formatted = fallbackNormalizeUfopPortugueseText(raw)
        #endif
        return restorePreservedAcronyms(raw: raw, normalized: formatted)
    }

    /// Extrai a sigla do departamento antes de separadores (`·`, `-`, `–`, `—` ou `/`).
    /// Exemplo: `"DECOM · Ciência da Computação"` -> `"DECOM"`.
    public static func extractDepartmentAcronym(_ raw: String) -> String {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.extractDepartmentAcronym(raw: raw)
        #else
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        let separators = CharacterSet(charactersIn: "·-–—/")
        for part in trimmed.components(separatedBy: separators) {
            let clean = part.trimmingCharacters(in: .whitespacesAndNewlines)
            if !clean.isEmpty {
                return clean
            }
        }
        return trimmed
        #endif
    }

    /// Deriva o código oficial de uma disciplina UFOP (ex.: `BCC201`, `MTM122`) a partir de
    /// código explícito, observações, identificador interno ou nome da disciplina.
    public static func deriveCourseCodeFallback(
        explicitCode: String? = nil,
        notes: String = "",
        courseId: String = "",
        courseName: String = ""
    ) -> String {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.deriveCourseCodeFallback(
            explicitCode: explicitCode,
            notes: notes,
            courseId: courseId,
            courseName: courseName
        )
        #else
        let cleanExplicit = explicitCode?.trimmingCharacters(in: .whitespacesAndNewlines).uppercased() ?? ""
        if !cleanExplicit.isEmpty {
            return cleanExplicit
        }
        for candidate in [notes, courseName, courseId] {
            if let range = candidate.range(of: #"[A-Za-z]{2,5}[0-9]{2,4}"#, options: .regularExpression) {
                return String(candidate[range]).uppercased()
            }
        }
        let cleaned = courseId.trimmingCharacters(in: .whitespacesAndNewlines).uppercased()
        return cleaned.isEmpty ? "UFOP" : String(cleaned.prefix(8))
        #endif
    }

    // MARK: - Preservação de Siglas (Paridade Android ↔ iOS)

    private static func extractAlnumCore(_ token: String) -> String? {
        guard let first = token.firstIndex(where: { $0.isLetter || $0.isNumber }),
              let last = token.lastIndex(where: { $0.isLetter || $0.isNumber }) else {
            return nil
        }
        return String(token[first...last])
    }

    private static func isAsciiUpperAcronymCore(_ core: String) -> Bool {
        guard (2...5).contains(core.count) else { return false }
        return core.unicodeScalars.allSatisfy { $0.value >= 65 && $0.value <= 90 }
    }

    private static func isAllCapsText(_ value: String) -> Bool {
        var hasLetter = false
        for ch in value where ch.isLetter {
            hasLetter = true
            if ch.isLowercase {
                return false
            }
        }
        return hasLetter
    }

    private static func isExcludedNonCourseCode(_ code: String) -> Bool {
        let prefix = String(code.trimmingCharacters(in: .whitespacesAndNewlines).uppercased().prefix { $0.isASCII && $0.isLetter })
        return nonCourseCodePrefixes.contains(prefix)
    }

    /// Remove prefixo redundante de código de disciplina do título (ex.: `"BCC704 - Algoritmos"` -> `"Algoritmos"`).
    public static func stripLeadingCourseCodePrefix(_ courseName: String, courseCode: String = "") -> String {
        let trimmed = courseName.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return trimmed }
        let cleanCode = courseCode.trimmingCharacters(in: .whitespacesAndNewlines)
        if !cleanCode.isEmpty && !isExcludedNonCourseCode(cleanCode) {
            let escaped = NSRegularExpression.escapedPattern(for: cleanCode)
            if let regex = try? NSRegularExpression(pattern: #"^\#(escaped)\s*[-–—·:|]\s*(.+)$"#, options: [.caseInsensitive]),
               let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
               match.numberOfRanges > 1,
               let restRange = Range(match.range(at: 1), in: trimmed) {
                let rest = String(trimmed[restRange]).trimmingCharacters(in: .whitespacesAndNewlines)
                if !rest.isEmpty { return rest }
            }
        }
        if let regex = try? NSRegularExpression(pattern: #"^([A-Z]{2,4}\d{3,4}[A-Z]?)\s*[-–—·:|]\s*(.+)$"#, options: [.caseInsensitive]),
           let match = regex.firstMatch(in: trimmed, range: NSRange(trimmed.startIndex..., in: trimmed)),
           match.numberOfRanges > 2,
           let codeRange = Range(match.range(at: 1), in: trimmed),
           let restRange = Range(match.range(at: 2), in: trimmed) {
            let detected = String(trimmed[codeRange]).trimmingCharacters(in: .whitespacesAndNewlines)
            let rest = String(trimmed[restRange]).trimmingCharacters(in: .whitespacesAndNewlines)
            if !isExcludedNonCourseCode(detected) && !rest.isEmpty &&
                (cleanCode.isEmpty || detected.caseInsensitiveCompare(cleanCode) == .orderedSame) {
                return rest
            }
        }
        return trimmed
    }

    private static func hasMixedCaseProseContext(_ rawTokens: [String]) -> Bool {
        rawTokens.contains { token in
            guard let core = extractAlnumCore(token) else { return false }
            guard core.contains(where: { $0.isLowercase }) else { return false }
            if core.contains(where: { $0.isNumber }) { return false }
            let asciiLower = stripDiacriticsLower(core)
            let isAbbrev = token.contains(".") && titleAbbreviationPrefixes.contains(asciiLower)
            return !isAbbrev && core.count >= 2
        }
    }

    private static func restoreSingleTokenAcronym(
        rawToken: String,
        normalizedToken: String,
        preserveUserShortUpper: Bool,
        rawIsAllCaps: Bool
    ) -> String {
        guard let first = normalizedToken.firstIndex(where: { $0.isLetter || $0.isNumber }),
              let last = normalizedToken.lastIndex(where: { $0.isLetter || $0.isNumber }) else {
            return normalizedToken
        }
        let normPrefix = String(normalizedToken[..<first])
        let normCore = String(normalizedToken[first...last])
        let normSuffix = String(normalizedToken[normalizedToken.index(after: last)...])

        let normCoreUpper = normCore.uppercased()
        if extraPreservedAcronyms.contains(normCoreUpper) && normCore != normCoreUpper {
            return "\(normPrefix)\(normCoreUpper)\(normSuffix)"
        }

        let rawCore = extractAlnumCore(rawToken)
        if ambiguousPreservedAcronyms.contains(normCoreUpper) &&
            (rawIsAllCaps || (rawCore.map(isAllCapsText) ?? false)) {
            if normCore != normCoreUpper {
                return "\(normPrefix)\(normCoreUpper)\(normSuffix)"
            }
            return normalizedToken
        }

        if preserveUserShortUpper,
           let rawCore,
           isAsciiUpperAcronymCore(rawCore),
           !portugueseLowercaseParticles.contains(rawCore),
           normCore.caseInsensitiveCompare(rawCore) == .orderedSame {
            return "\(normPrefix)\(rawCore)\(normSuffix)"
        }
        return normalizedToken
    }

    private static func splitWithDelimiters(_ value: String) -> (parts: [String], delimiters: [Character]) {
        var parts: [String] = []
        var delimiters: [Character] = []
        var current = ""
        for ch in value {
            if ch == "-" || ch == "/" {
                parts.append(current)
                delimiters.append(ch)
                current = ""
            } else {
                current.append(ch)
            }
        }
        parts.append(current)
        return (parts, delimiters)
    }

    private static func restoreAcronymsInSubTokens(
        rawToken: String,
        normalizedToken: String,
        preserveUserShortUpper: Bool,
        rawIsAllCaps: Bool
    ) -> String {
        if rawToken == normalizedToken { return normalizedToken }
        let rawSplit = splitWithDelimiters(rawToken)
        let normSplit = splitWithDelimiters(normalizedToken)
        guard rawSplit.parts.count == normSplit.parts.count, normSplit.parts.count > 1 else {
            return restoreSingleTokenAcronym(
                rawToken: rawToken,
                normalizedToken: normalizedToken,
                preserveUserShortUpper: preserveUserShortUpper,
                rawIsAllCaps: rawIsAllCaps
            )
        }
        var rebuilt = ""
        for idx in normSplit.parts.indices {
            if idx > 0 {
                rebuilt.append(normSplit.delimiters[idx - 1])
            }
            rebuilt.append(
                restoreSingleTokenAcronym(
                    rawToken: rawSplit.parts[idx],
                    normalizedToken: normSplit.parts[idx],
                    preserveUserShortUpper: preserveUserShortUpper,
                    rawIsAllCaps: rawIsAllCaps
                )
            )
        }
        return rebuilt
    }

    private static func restorePreservedAcronyms(raw: String, normalized: String) -> String {
        let rawTokens = raw.components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }
        let normTokens = normalized.components(separatedBy: .whitespacesAndNewlines).filter { !$0.isEmpty }
        guard rawTokens.count == normTokens.count, !normTokens.isEmpty else {
            return normalized
        }
        let preserveUserShortUpper = hasMixedCaseProseContext(rawTokens)
        let rawIsAllCaps = isAllCapsText(raw)
        var changed = false
        var result: [String] = []
        result.reserveCapacity(normTokens.count)
        for idx in normTokens.indices {
            let updated = restoreAcronymsInSubTokens(
                rawToken: rawTokens[idx],
                normalizedToken: normTokens[idx],
                preserveUserShortUpper: preserveUserShortUpper,
                rawIsAllCaps: rawIsAllCaps
            )
            if updated != normTokens[idx] { changed = true }
            result.append(updated)
        }
        return changed ? result.joined(separator: " ") : normalized
    }

    // MARK: - Fallback puro Swift (usado apenas quando CampusCoreFFI não está linkado)

    private static func fallbackNormalizeUfopPortugueseText(_ raw: String) -> String {
        let collapsed = raw
            .components(separatedBy: .whitespacesAndNewlines)
            .filter { !$0.isEmpty }
            .joined(separator: " ")
        guard !collapsed.isEmpty else { return "" }

        let romans: Set<String> = ["I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII"]
        let particles: Set<String> = [
            "de", "da", "do", "das", "dos", "e", "em", "na", "no", "nas", "nos",
            "para", "por", "com", "sem", "sob", "a", "o", "as", "os", "ao", "aos", "ou"
        ]
        let accents: [String: String] = [
            "ciencia": "ciência", "computacao": "computação", "programacao": "programação",
            "introducao": "introdução", "calculo": "cálculo", "algebra": "álgebra",
            "fisica": "física", "quimica": "química", "mecanica": "mecânica",
            "estatistica": "estatística", "analise": "análise", "logica": "lógica",
            "organizacao": "organização", "engenharia": "engenharia", "informacao": "informação",
            "sistemas": "sistemas", "eletrica": "elétrica", "eletronica": "eletrônica",
            "automacao": "automação", "producao": "produção", "otimizacao": "otimização",
            "educacao": "educação", "historia": "história", "filosofia": "filosofia",
            "sociologia": "sociologia", "geologia": "geologia", "mineracao": "mineração",
            "metalurgica": "metalúrgica", "numerico": "numérico", "numericos": "numéricos",
            "equacoes": "equações", "diferenciais": "diferenciais", "ordinarias": "ordinárias",
            "basico": "básico", "basica": "básica", "pratica": "prática", "teorica": "teórica"
        ]

        return collapsed.split(separator: " ").enumerated().map { idx, sub in
            let token = String(sub)
            let upper = token.uppercased()
            if romans.contains(upper) || upper == "UFOP" || upper == "EAD" || upper == "TCC" {
                return upper
            }
            let folded = stripDiacriticsLower(token)
            if idx > 0 && particles.contains(folded) {
                return folded
            }
            let base = accents[folded] ?? token.lowercased()
            return base.prefix(1).uppercased() + base.dropFirst()
        }.joined(separator: " ")
    }
}
