import Foundation

/// Metadados de uma versão publicada em `NuncaMorto/Vida-Academica` (GitHub Releases) para iOS.
public struct AppUpdateReleaseInfo: Identifiable, Equatable, Codable, Sendable {
    public var id: String { tagName }
    public let tagName: String
    public let versionName: String
    public let versionCode: Int?
    public let title: String
    public let releaseNotes: String
    public let isPrerelease: Bool
    public let publishedAt: String
    public let htmlUrl: String
    public let ipaName: String?
    public let ipaDownloadUrl: String?
    public let ipaSizeBytes: Int64

    public var primaryOpenUrlString: String {
        ipaDownloadUrl ?? htmlUrl
    }

    public init(
        tagName: String,
        versionName: String,
        versionCode: Int?,
        title: String,
        releaseNotes: String,
        isPrerelease: Bool,
        publishedAt: String,
        htmlUrl: String,
        ipaName: String? = nil,
        ipaDownloadUrl: String? = nil,
        ipaSizeBytes: Int64 = 0
    ) {
        self.tagName = tagName
        self.versionName = versionName
        self.versionCode = versionCode
        self.title = title
        self.releaseNotes = releaseNotes
        self.isPrerelease = isPrerelease
        self.publishedAt = publishedAt
        self.htmlUrl = htmlUrl
        self.ipaName = ipaName
        self.ipaDownloadUrl = ipaDownloadUrl
        self.ipaSizeBytes = ipaSizeBytes
    }
}

/// Parser de GitHub Releases com paridade com Android `GitHubReleaseParser.kt`.
public enum GitHubReleaseParser {
    public static let repoOwner = "NuncaMorto"
    public static let repoName = "Vida-Academica"
    public static let releasesApiUrl =
        "https://api.github.com/repos/\(repoOwner)/\(repoName)/releases?per_page=10"
    public static let downloadPageUrl =
        "https://nuncamorto.github.io/Vida-Academica/"

    public static func parseLatestApplicableRelease(
        releasesJson: String,
        currentVersionName: String,
        currentVersionCode: Int,
        includePrereleases: Bool = true
    ) -> AppUpdateReleaseInfo? {
        let trimmed = releasesJson.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !trimmed.isEmpty,
              let data = trimmed.data(using: .utf8),
              let array = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else {
            return nil
        }

        var bestCandidate: AppUpdateReleaseInfo? = nil
        for releaseObj in array {
            guard let parsed = parseSingleRelease(releaseObj) else { continue }
            if !includePrereleases && parsed.isPrerelease { continue }

            let newer = isNewerRelease(
                candidateVersionName: parsed.versionName,
                candidateVersionCode: parsed.versionCode,
                currentVersionName: currentVersionName,
                currentVersionCode: currentVersionCode
            )
            if !newer { continue }

            if let currentBest = bestCandidate {
                if isCandidateHigherThan(parsed, currentBest) {
                    bestCandidate = parsed
                }
            } else {
                bestCandidate = parsed
            }
        }

        return bestCandidate
    }

    public static func parseSingleRelease(_ releaseObj: [String: Any]) -> AppUpdateReleaseInfo? {
        if let isDraft = releaseObj["draft"] as? Bool, isDraft {
            return nil
        }
        guard let rawTag = releaseObj["tag_name"] as? String else { return nil }
        let tagName = rawTag.trimmingCharacters(in: .whitespacesAndNewlines)
        if tagName.isEmpty { return nil }

        let rawHtmlUrl = (releaseObj["html_url"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let safeHtmlUrl = isTrustedGitHubUrl(rawHtmlUrl)
            ? rawHtmlUrl
            : "https://github.com/\(repoOwner)/\(repoName)/releases/tag/\(tagName)"

        var ipaName: String? = nil
        var ipaDownloadUrl: String? = nil
        var ipaSizeBytes: Int64 = 0

        if let assets = releaseObj["assets"] as? [[String: Any]] {
            for asset in assets {
                guard let name = (asset["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                      name.lowercased().hasSuffix(".ipa"),
                      let url = (asset["browser_download_url"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines),
                      isTrustedGitHubUrl(url) else {
                    continue
                }
                ipaName = name
                ipaDownloadUrl = url
                if let sizeNum = asset["size"] as? NSNumber {
                    ipaSizeBytes = max(0, sizeNum.int64Value)
                }
                break
            }
        }

        let rawBody = (releaseObj["body"] as? String) ?? ""
        let parsedVersionCode = extractVersionCode(rawBody)
        let cleanNotes = stripHtmlComments(rawBody)
        let rawTitle = (releaseObj["name"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let isPrereleaseFlag = (releaseObj["prerelease"] as? Bool) ?? false

        return AppUpdateReleaseInfo(
            tagName: tagName,
            versionName: normalizeVersionName(tagName),
            versionCode: parsedVersionCode,
            title: rawTitle.isEmpty ? "Vida Acadêmica \(tagName)" : rawTitle,
            releaseNotes: cleanNotes,
            isPrerelease: isPrereleaseFlag || tagName.contains("-"),
            publishedAt: (releaseObj["published_at"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines) ?? "",
            htmlUrl: safeHtmlUrl,
            ipaName: ipaName,
            ipaDownloadUrl: ipaDownloadUrl,
            ipaSizeBytes: ipaSizeBytes
        )
    }

    public static func extractVersionCode(_ releaseBody: String) -> Int? {
        let patterns = [
            #"<!--\s*versionCode\s*:\s*(\d+)\s*-->"#,
            #"\bversionCode\s*[:=]\s*(\d+)\b"#
        ]
        for pattern in patterns {
            guard let regex = try? NSRegularExpression(pattern: pattern, options: [.caseInsensitive]) else {
                continue
            }
            let nsRange = NSRange(releaseBody.startIndex..<releaseBody.endIndex, in: releaseBody)
            if let match = regex.firstMatch(in: releaseBody, options: [], range: nsRange),
               match.numberOfRanges > 1,
               let range = Range(match.range(at: 1), in: releaseBody),
               let value = Int(releaseBody[range]) {
                return value
            }
        }
        return nil
    }

    public static func stripHtmlComments(_ markdown: String) -> String {
        guard let regex = try? NSRegularExpression(pattern: #"<!--[\s\S]*?-->"#, options: []) else {
            return markdown.trimmingCharacters(in: .whitespacesAndNewlines)
        }
        let nsRange = NSRange(markdown.startIndex..<markdown.endIndex, in: markdown)
        let stripped = regex.stringByReplacingMatches(in: markdown, options: [], range: nsRange, withTemplate: "")
        return stripped.trimmingCharacters(in: .whitespacesAndNewlines)
    }

    public static func normalizeVersionName(_ tagOrVersion: String) -> String {
        let trimmed = tagOrVersion.trimmingCharacters(in: .whitespacesAndNewlines)
        if trimmed.hasPrefix("v") || trimmed.hasPrefix("V") {
            return String(trimmed.dropFirst())
        }
        return trimmed
    }

    public static func isNewerRelease(
        candidateVersionName: String,
        candidateVersionCode: Int?,
        currentVersionName: String,
        currentVersionCode: Int
    ) -> Bool {
        if let candidateVersionCode {
            return candidateVersionCode > currentVersionCode
        }
        return compareSemver(candidateVersionName, currentVersionName) > 0
    }

    private static func isCandidateHigherThan(
        _ candidate: AppUpdateReleaseInfo,
        _ currentBest: AppUpdateReleaseInfo
    ) -> Bool {
        if let cCode = candidate.versionCode, let bCode = currentBest.versionCode, cCode != bCode {
            return cCode > bCode
        }
        if candidate.versionCode != nil && currentBest.versionCode == nil { return true }
        if candidate.versionCode == nil && currentBest.versionCode != nil { return false }
        return compareSemver(candidate.versionName, currentBest.versionName) > 0
    }

    public static func compareSemver(_ leftRaw: String, _ rightRaw: String) -> Int {
        let left = splitSemver(leftRaw)
        let right = splitSemver(rightRaw)
        let maxLen = max(left.core.count, right.core.count)
        for idx in 0..<maxLen {
            let l = idx < left.core.count ? left.core[idx] : 0
            let r = idx < right.core.count ? right.core[idx] : 0
            if l != r {
                return l < r ? -1 : 1
            }
        }
        switch (left.prerelease, right.prerelease) {
        case (nil, .some):
            return 1
        case (.some, nil):
            return -1
        case (nil, nil):
            return 0
        case (.some(let lPre), .some(let rPre)):
            if lPre == rPre { return 0 }
            return lPre < rPre ? -1 : 1
        }
    }

    private static func splitSemver(_ raw: String) -> (core: [Int], prerelease: String?) {
        let normalized = normalizeVersionName(raw)
        let parts = normalized.split(separator: "-", maxSplits: 1, omittingEmptySubsequences: false)
        let coreStr = String(parts[0])
        let numbers = coreStr.split(separator: ".").map { token -> Int in
            let digits = token.prefix { $0.isNumber }
            return Int(digits) ?? 0
        }
        let pre: String? = parts.count > 1
            ? {
                let s = String(parts[1]).trimmingCharacters(in: .whitespacesAndNewlines)
                return s.isEmpty ? nil : s
            }()
            : nil
        return (numbers, pre)
    }

    public static func isTrustedGitHubUrl(_ rawUrl: String) -> Bool {
        let clean = rawUrl.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty,
              let url = URL(string: clean),
              let scheme = url.scheme?.lowercased(),
              scheme == "https",
              let host = url.host?.lowercased() else {
            return false
        }
        return host == "github.com" ||
            host == "api.github.com" ||
            host.hasSuffix(".github.com") ||
            host == "githubusercontent.com" ||
            host.hasSuffix(".githubusercontent.com")
    }
}
