import Foundation

#if canImport(CampusCoreFFI)
import CampusCoreFFI
#endif

// MARK: - Normalizador PT-BR UFOP (Delegação UniFFI -> CampusCoreFFI)

public enum CampusPortugueseTextNormalizer {

    /// Normaliza textos acadêmicos da UFOP (nomes de disciplinas, cursos e departamentos)
    /// para PT-BR com acentuação restaurada, preservando siglas e algarismos romanos.
    public static func normalizeUfopPortugueseText(_ raw: String) -> String {
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.normalizeUfopPortugueseText(raw: raw)
        #else
        return fallbackNormalizeUfopPortugueseText(raw)
        #endif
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
        #if canImport(CampusCoreFFI)
        return CampusCoreFFI.formatAcademicAssessmentTitle(raw: raw)
        #else
        return CampusUFOPFallbackAssessmentFormatter.format(raw)
        #endif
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

private enum CampusUFOPFallbackAssessmentFormatter {
    static func format(_ raw: String) -> String {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty else { return "" }
        return formatAcademicAssessmentTitle(trimmed)
    }
}
