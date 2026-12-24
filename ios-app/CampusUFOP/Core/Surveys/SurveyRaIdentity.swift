import CryptoKit
import Foundation

/// Normalização e derivação anônima do RA UFOP para Pesquisas da Comunidade.
///
/// O RA original (ex.: `"26.1.4018"`) nunca sai do aparelho: apenas o digest SHA-256
/// com prefixo de domínio (`"vida-academica:ra:v1:"`) é enviado ao Worker, que aplica
/// uma segunda camada HMAC-SHA256 por pesquisa com chave secreta no servidor.
public enum SurveyRaIdentity {
    private static let hashPrefix = "vida-academica:ra:v1:"

    /// Valida e normaliza a matrícula UFOP no formato estrito `^\d{2}\.[12]\.\d{4}$`.
    public static func normalizeRa(_ raw: String) -> String? {
        let trimmed = raw.trimmingCharacters(in: .whitespacesAndNewlines)
        let bytes = Array(trimmed.utf8)
        guard bytes.count == 9 else { return nil }

        let isAsciiDigit: (UInt8) -> Bool = { $0 >= 48 && $0 <= 57 }
        let dot: UInt8 = 46
        let one: UInt8 = 49
        let two: UInt8 = 50

        guard isAsciiDigit(bytes[0]),
              isAsciiDigit(bytes[1]),
              bytes[2] == dot,
              (bytes[3] == one || bytes[3] == two),
              bytes[4] == dot,
              isAsciiDigit(bytes[5]),
              isAsciiDigit(bytes[6]),
              isAsciiDigit(bytes[7]),
              isAsciiDigit(bytes[8]) else {
            return nil
        }

        return trimmed
    }

    public static func isValidRa(_ raw: String) -> Bool {
        normalizeRa(raw) != nil
    }

    /// Calcula `SHA-256("vida-academica:ra:v1:" + normalizedRa)` em hexadecimal minúsculo (64 chars).
    /// Vetor compartilhado Android/iOS/Worker: `"26.1.4018"` ->
    /// `"d65f907b7160f52261c681add74c0457bd3bffae96fc5c7bfe42027105d0e396"`.
    public static func computeClientRaHash(_ rawRa: String) -> String? {
        guard let normalized = normalizeRa(rawRa) else { return nil }
        let payload = Data((hashPrefix + normalized).utf8)
        let digest = SHA256.hash(data: payload)
        return digest.map { String(format: "%02x", $0) }.joined()
    }
}
