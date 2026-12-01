#!/usr/bin/env python3
"""Fast static shift-left validator for iOS Swift sources (Xcode 26 / Swift 5.9+).

Pure Python 3 stdlib, target runtime <1s on Windows and Ubuntu CI.
Exit code 0 if clean, 1 if any violation is detected.

Rules implemented:
  1. KOTLIN-NAMED-ARG: Detects Kotlin-style named arguments (`ident = value`) inside Swift calls/inits.
  2. ANY-OPTIONAL-NONE: Forbids `[!=]= .none` on `userInfo[...]` / `Any?` expressions.
  3. SWIFT-SYMBOL: Indexes project Swift symbols (`CampusTheme`, `CampusAccentColor`,
     `extension View` modifiers, `CampusStore`, and struct/class `init(...)`) and validates
     existence, unlabeled `_` params, valid labels, and exact argument order at call-sites.
  4. OPTIONAL-CHAINING: Detects missing optional chaining (`.prop.method(` without `?`)
     on unambiguously optional (`T?`) indexed properties.
  5. IOS-PROJECT-RESOURCES-WIDGET: Validates `ios-app/project.yml` <-> disk sources/resources,
     `UIAppFonts` in `Info.plist` <-> `Resources/Fonts/`, `Assets.xcassets/**/Contents.json`
     image files, and `VidaAcademicaWidgetExtension` target isolation (forbids `UIApplication.shared`
     and references to main-app-only types).
  6. DUPLICATE-INIT / FFI-PARITY: Detects duplicate `init` in `extension` of structs that
     already have an equivalent synthesized memberwise `init`, and validates symbol/case/field
     parity between `CampusMapFfiMappers.swift` and `CoreFFI/Generated/CampusCoreFFI.swift`.
"""

from __future__ import annotations

import argparse
import bisect
import fnmatch
import json
import plistlib
import re
import sys
import time
from dataclasses import dataclass, field
from pathlib import Path
from typing import Dict, List, Optional, Sequence, Set, Tuple


# ---------------------------------------------------------------------------
# Data models
# ---------------------------------------------------------------------------

@dataclass
class Violation:
    rel_path: str
    line: int
    rule: str
    message: str

    def format(self) -> str:
        if self.line > 0:
            return f"{self.rel_path}:{self.line}: [{self.rule}] {self.message}"
        return f"{self.rel_path}: [{self.rule}] {self.message}"


@dataclass
class SanitizedFile:
    path: Path
    rel_path: str
    raw: str
    code: str
    line_starts: List[int]

    def line_of(self, offset: int) -> int:
        return bisect.bisect_right(self.line_starts, offset)


@dataclass
class ParamSpec:
    label: Optional[str]  # None means unlabeled `_`
    internal_name: str
    type_str: str
    norm_type: str
    has_default: bool = False
    is_variadic: bool = False
    is_closure: bool = False


@dataclass
class FuncSig:
    name: str
    params: List[ParamSpec]
    is_static: bool = False
    file_rel: str = ""
    line: int = 0
    is_synthesized: bool = False
    in_extension: bool = False


@dataclass
class PropDecl:
    name: str
    type_str: str
    norm_type: str
    is_let: bool
    is_static: bool
    has_default: bool
    is_optional: bool
    wrappers: Tuple[str, ...]
    line: int
    file_rel: str


@dataclass
class TypeDecl:
    kind: str  # struct, class, enum, protocol, actor, extension
    name: str
    file_rel: str
    line: int
    body_start: int
    body_end: int
    is_extension: bool = False
    parent: Optional[str] = None
    has_explicit_init_in_primary: bool = False
    stored_props: List[PropDecl] = field(default_factory=list)


# ---------------------------------------------------------------------------
# Fast Swift lexical sanitizer (regex-accelerated, preserves exact offsets & lines)
# ---------------------------------------------------------------------------

_LEX_TOKEN_RE = re.compile(r'//[^\n]*|/\*|#+"""|#+"|"""|"')
_LEX_PAREN_TOKEN_RE = re.compile(r'//[^\n]*|/\*|#+"""|#+"|"""|"|\(|\)')


def _blank_preserving_newlines(chunk: str) -> str:
    if '\n' not in chunk:
        return ' ' * len(chunk)
    return '\n'.join(' ' * len(part) for part in chunk.split('\n'))


def _skip_string_literal(
    src: str,
    start: int,
    is_triple: bool,
    hashes: int,
    out: List[str],
) -> int:
    n = len(src)
    i = start
    quote_part = '"""' if is_triple else '"'
    hash_part = '#' * hashes
    close_delim = quote_part + hash_part
    close_len = len(close_delim)
    interp_prefix = '\\' + hash_part + '('
    interp_len = len(interp_prefix)

    # Fast path regex for string interior: stops at `\`, close_delim, or `\n` (for single-line)
    if hashes == 0 and not is_triple:
        stop_re = _STR_STOP_SIMPLE
    elif hashes == 0 and is_triple:
        stop_re = _STR_STOP_TRIPLE
    else:
        stop_re = re.compile(r'\\|' + re.escape(close_delim) + ('' if is_triple else r'|\n'))

    while i < n:
        m = stop_re.search(src, i)
        if not m:
            out.append(_blank_preserving_newlines(src[i:]))
            return n

        if m.start() > i:
            out.append(_blank_preserving_newlines(src[i:m.start()]))
        i = m.start()
        tok = m.group(0)

        if tok == '\n':
            out.append('\n')
            return i + 1

        if tok == close_delim:
            out.append(quote_part)
            if hashes:
                out.append(' ' * hashes)
            return i + close_len

        # Backslash: interpolation or escape
        if i + interp_len <= n and src[i:i + interp_len] == interp_prefix:
            out.append(' ' * (interp_len - 1))
            out.append('(')
            i = _strip_segment(src, i + interp_len, True, out)
            continue

        if hashes == 0:
            if i + 1 < n:
                nxt = src[i + 1]
                out.append(' \n' if nxt == '\n' else '  ')
                i += 2
            else:
                out.append(' ')
                i += 1
        else:
            if i + 1 + hashes <= n and src[i + 1:i + 1 + hashes] == hash_part:
                after = i + 1 + hashes
                out.append(' ' * (1 + hashes))
                if after < n:
                    out.append('\n' if src[after] == '\n' else ' ')
                    i = after + 1
                else:
                    i = after
            else:
                out.append(' ')
                i += 1

    return i


_STR_STOP_SIMPLE = re.compile(r'[\\"\n]')
_STR_STOP_TRIPLE = re.compile(r'\\|"""')
_BLOCK_COMMENT_RE = re.compile(r'/\*|\*/')


def _strip_segment(src: str, start: int, stop_at_close_paren: bool, out: List[str]) -> int:
    n = len(src)
    pos = start
    paren_depth = 0
    scanner = _LEX_PAREN_TOKEN_RE if stop_at_close_paren else _LEX_TOKEN_RE

    while pos < n:
        m = scanner.search(src, pos)
        if not m:
            out.append(src[pos:])
            return n

        if m.start() > pos:
            out.append(src[pos:m.start()])

        tok = m.group(0)
        tok_start = m.start()
        tok_end = m.end()

        if tok == '(':
            paren_depth += 1
            out.append('(')
            pos = tok_end
            continue

        if tok == ')':
            if paren_depth == 0:
                out.append(')')
                return tok_end
            paren_depth -= 1
            out.append(')')
            pos = tok_end
            continue

        if tok.startswith('//'):
            out.append(' ' * (tok_end - tok_start))
            pos = tok_end
            continue

        if tok == '/*':
            depth = 1
            cur = tok_end
            while cur < n and depth > 0:
                bm = _BLOCK_COMMENT_RE.search(src, cur)
                if not bm:
                    cur = n
                    break
                if bm.group(0) == '/*':
                    depth += 1
                else:
                    depth -= 1
                cur = bm.end()
            out.append(_blank_preserving_newlines(src[tok_start:cur]))
            pos = cur
            continue

        # String literal (`"`, `"""`, `#"`, `#"""`)
        hashes = 0
        while hashes < len(tok) and tok[hashes] == '#':
            hashes += 1
        quote_part = tok[hashes:]
        is_triple = (len(quote_part) == 3)
        if hashes:
            out.append(' ' * hashes)
        out.append(quote_part)
        pos = _skip_string_literal(src, tok_end, is_triple, hashes, out)

    return pos


def sanitize_swift(path: Path, rel_path: str) -> SanitizedFile:
    raw = path.read_text(encoding='utf-8', errors='replace')
    norm = raw.replace('\r\n', '\n').replace('\r', '\n')
    out: List[str] = []
    _strip_segment(norm, 0, False, out)
    code = ''.join(out)
    line_starts = [0]
    idx = norm.find('\n')
    while idx != -1:
        line_starts.append(idx + 1)
        idx = norm.find('\n', idx + 1)
    return SanitizedFile(path=path, rel_path=rel_path, raw=norm, code=code, line_starts=line_starts)


# ---------------------------------------------------------------------------
# Delimiter / splitting helpers
# ---------------------------------------------------------------------------

_DELIM_RE = {
    '(': re.compile(r'[()]'),
    '{': re.compile(r'[{}]'),
    '[': re.compile(r'[\[\]]'),
    '<': re.compile(r'[<>]'),
}


def find_matching_delim(code: str, open_idx: int, open_ch: str, close_ch: str) -> int:
    rx = _DELIM_RE.get(open_ch)
    if rx is not None:
        depth = 0
        for m in rx.finditer(code, open_idx):
            ch = m.group(0)
            if ch == open_ch:
                depth += 1
            else:
                depth -= 1
                if depth == 0:
                    return m.start()
        return -1
    depth = 0
    n = len(code)
    i = open_idx
    while i < n:
        ch = code[i]
        if ch == open_ch:
            depth += 1
        elif ch == close_ch:
            depth -= 1
            if depth == 0:
                return i
        i += 1
    return -1


def split_top_level(text: str, sep: str = ',', respect_angles: bool = False) -> List[Tuple[int, str]]:
    """Splits text by sep at delimiter depth 0, returning [(start_offset, slice), ...]."""
    parts: List[Tuple[int, str]] = []
    p_depth = b_depth = c_depth = a_depth = 0
    start = 0
    for i, ch in enumerate(text):
        if ch == '(':
            p_depth += 1
        elif ch == ')':
            if p_depth > 0:
                p_depth -= 1
        elif ch == '[':
            b_depth += 1
        elif ch == ']':
            if b_depth > 0:
                b_depth -= 1
        elif ch == '{':
            c_depth += 1
        elif ch == '}':
            if c_depth > 0:
                c_depth -= 1
        elif respect_angles and ch == '<':
            a_depth += 1
        elif respect_angles and ch == '>':
            if i > 0 and text[i - 1] == '-':
                pass
            elif a_depth > 0:
                a_depth -= 1
        elif ch == sep and p_depth == 0 and b_depth == 0 and c_depth == 0 and a_depth == 0:
            parts.append((start, text[start:i]))
            start = i + 1
    parts.append((start, text[start:]))
    return parts


def find_top_level_char(text: str, target: str, respect_angles: bool = False) -> int:
    p_depth = b_depth = c_depth = a_depth = 0
    for i, ch in enumerate(text):
        if ch == '(':
            p_depth += 1
        elif ch == ')':
            if p_depth > 0:
                p_depth -= 1
        elif ch == '[':
            b_depth += 1
        elif ch == ']':
            if b_depth > 0:
                b_depth -= 1
        elif ch == '{':
            c_depth += 1
        elif ch == '}':
            if c_depth > 0:
                c_depth -= 1
        elif respect_angles and ch == '<':
            a_depth += 1
        elif respect_angles and ch == '>':
            if i > 0 and text[i - 1] == '-':
                pass
            elif a_depth > 0:
                a_depth -= 1
        elif ch == target and p_depth == 0 and b_depth == 0 and c_depth == 0 and a_depth == 0:
            return i
    return -1


_NORM_ATTR_RE = re.compile(r'@(?:escaping|Sendable|MainActor|autoclosure|ViewBuilder|unchecked)\b')
_NORM_KW_RE = re.compile(r'\b(?:inout|borrowing|consuming|some|any)\b')
_WS_RE = re.compile(r'\s+')
_CLOSURE_ATTR_RE = re.compile(r'@(?:ViewBuilder|escaping|autoclosure)\b')
_PARAM_ATTR_RE = re.compile(r'@[A-Za-z_][A-Za-z0-9_]*(?:\([^)]*\))?[ \t]*')


def normalize_type(type_str: str) -> str:
    s = _NORM_ATTR_RE.sub('', type_str)
    s = _NORM_KW_RE.sub('', s)
    return _WS_RE.sub('', s)


def is_optional_type(type_str: str) -> bool:
    s = type_str.strip()
    if not s:
        return False
    if s.startswith('Optional<') and s.endswith('>'):
        return True
    if not s.endswith('?'):
        return False
    p_depth = b_depth = 0
    for i, ch in enumerate(s):
        if ch == '(':
            p_depth += 1
        elif ch == ')':
            if p_depth > 0:
                p_depth -= 1
        elif ch == '[':
            b_depth += 1
        elif ch == ']':
            if b_depth > 0:
                b_depth -= 1
        elif ch == '-' and i + 1 < len(s) and s[i + 1] == '>' and p_depth == 0 and b_depth == 0:
            return False
    return True


def is_closure_type(raw_param_segment: str, type_str: str) -> bool:
    return bool(_CLOSURE_ATTR_RE.search(raw_param_segment)) or ('->' in type_str)


def parse_param_list(param_text: str) -> List[ParamSpec]:
    if not param_text.strip():
        return []
    specs: List[ParamSpec] = []
    for _, raw_part in split_top_level(param_text, ',', respect_angles=True):
        seg = raw_part.strip()
        if not seg:
            continue
        colon_idx = find_top_level_char(seg, ':', respect_angles=False)
        if colon_idx == -1:
            continue
        lhs = seg[:colon_idx].strip()
        rhs = seg[colon_idx + 1:].strip()

        lhs_clean = _PARAM_ATTR_RE.sub('', lhs).strip()
        lhs_tokens = lhs_clean.split()
        if not lhs_tokens:
            continue
        if len(lhs_tokens) == 1:
            ext_label: Optional[str] = None if lhs_tokens[0] == '_' else lhs_tokens[0]
            internal_name = lhs_tokens[0]
        else:
            ext_label = None if lhs_tokens[0] == '_' else lhs_tokens[0]
            internal_name = lhs_tokens[1]

        eq_idx = find_top_level_char(rhs, '=', respect_angles=True)
        has_default = eq_idx != -1
        type_part = rhs[:eq_idx].strip() if has_default else rhs.strip()
        is_variadic = type_part.endswith('...')
        if is_variadic:
            type_part = type_part[:-3].strip()

        specs.append(ParamSpec(
            label=ext_label,
            internal_name=internal_name,
            type_str=type_part,
            norm_type=normalize_type(type_part),
            has_default=has_default,
            is_variadic=is_variadic,
            is_closure=is_closure_type(seg, type_part),
        ))
    return specs


# ---------------------------------------------------------------------------
# Swift declaration & symbol indexer (line-anchored, zero catastrophic backtracking)
# ---------------------------------------------------------------------------

TYPE_DECL_RE = re.compile(
    r'(?m)^[ \t]*(?=[@a-z])'
    r'(?:@[A-Za-z_][A-Za-z0-9_]*(?:\([^)]*\))?[ \t]+)*'
    r'(?:(?:public|internal|private|fileprivate|open|final|indirect|nonisolated|actor)[ \t]+)*'
    r'(struct|class|enum|protocol|actor|extension)[ \t]+'
    r'([A-Za-z_][A-Za-z0-9_.]*)'
)

FUNC_DECL_RE = re.compile(
    r'(?m)^[ \t]*(?=[@a-z])'
    r'(?:@[A-Za-z_][A-Za-z0-9_]*(?:\([^)]*\))?[ \t]+)*'
    r'((?:(?:public|internal|private|fileprivate|open|final|override|mutating|nonmutating|static|class|nonisolated|convenience|required|async|discardableResult)[ \t]+)*)'
    r'(func[ \t]+([A-Za-z_][A-Za-z0-9_]*)|init\??!?)[ \t]*'
)

PROP_DECL_RE = re.compile(
    r'(?m)^[ \t]*(?=[@a-z])'
    r'((?:@[A-Za-z_][A-Za-z0-9_]*(?:\([^)]*\))?[ \t]+)*)'
    r'((?:(?:public|internal|private|fileprivate|open|final|override|static|class|weak|unowned|lazy|nonisolated|(?:private|fileprivate|internal|public)\(set\))[ \t]+)*)'
    r'(let|var)[ \t]+([A-Za-z_][A-Za-z0-9_]*)\b'
)

ENUM_CASE_RE = re.compile(r'(?m)^[ \t]*(?:indirect[ \t]+)?case[ \t]+([^\n;{}]+)')
STATIC_MOD_RE = re.compile(r'\b(?:static|class)\b')
WRAPPER_NAME_RE = re.compile(r'@([A-Za-z_][A-Za-z0-9_]*)')
OBSERVER_RE = re.compile(r'^(?:willSet|didSet)\b')

SWIFTUI_EXCLUDED_INIT_WRAPPERS = {
    'Environment',
    'EnvironmentObject',
    'FocusState',
    'Namespace',
    'GestureState',
    'AppStorage',
    'SceneStorage',
    'AccessibilityFocusState',
    'ScaledMetric',
}

SWIFTUI_DEFAULTED_INIT_WRAPPERS = {
    'State',
    'StateObject',
    'ObservedObject',
    'Published',
}

STDLIB_AND_SDK_TYPES = {
    'String', 'Int', 'Int8', 'Int16', 'Int32', 'Int64', 'UInt', 'UInt8', 'UInt16', 'UInt32', 'UInt64',
    'Double', 'Float', 'CGFloat', 'Bool', 'Character', 'Data', 'Date', 'URL', 'UUID', 'Locale', 'Calendar',
    'TimeZone', 'Decimal', 'Scanner', 'NumberFormatter', 'DateFormatter', 'ISO8601DateFormatter',
    'JSONEncoder', 'JSONDecoder', 'PropertyListDecoder', 'FileManager', 'UserDefaults', 'Bundle',
    'Notification', 'NotificationCenter', 'DispatchQueue', 'Task', 'Timer', 'NSLock', 'URLComponents',
    'URLQueryItem', 'URLRequest', 'URLSession', 'Error', 'NSError', 'Result', 'Optional', 'Array', 'Set',
    'Dictionary', 'Range', 'ClosedRange', 'AnyHashable', 'Any', 'AnyObject', 'Void', 'Never', 'Self',
    'Color', 'Font', 'Image', 'Text', 'Button', 'Label', 'Toggle', 'Picker', 'Slider', 'Stepper',
    'TextField', 'SecureField', 'TextEditor', 'ScrollView', 'List', 'Form', 'Section', 'Group',
    'VStack', 'HStack', 'ZStack', 'LazyVStack', 'LazyHStack', 'LazyVGrid', 'LazyHGrid', 'Grid', 'GridRow',
    'Spacer', 'Divider', 'NavigationStack', 'NavigationView', 'NavigationLink', 'TabView', 'Sheet',
    'Menu', 'Link', 'ShareLink', 'ProgressView', 'GeometryReader', 'Canvas', 'Path', 'Shape',
    'Circle', 'Capsule', 'Rectangle', 'RoundedRectangle', 'Ellipse', 'LinearGradient', 'RadialGradient',
    'AngularGradient', 'AnyView', 'AnyShape', 'EmptyView', 'TupleView', 'Binding',
    'State', 'Environment', 'FocusedValue', 'GeometryProxy', 'CGPoint', 'CGSize', 'CGRect', 'CGAffineTransform',
    'CGColor', 'CGImage', 'CIImage', 'CIContext', 'CIFilter', 'UIColor', 'UIImage', 'UIFont', 'UIView',
    'UIApplication', 'UIScreen', 'UIDevice', 'UIPasteboard', 'UIImpactFeedbackGenerator', 'UINotificationFeedbackGenerator',
    'UISelectionFeedbackGenerator', 'UIGraphicsImageRenderer', 'UIActivityViewController', 'UIHostingController',
    'Timeline', 'TimelineEntry', 'TimelineProvider', 'StaticConfiguration', 'Activity', 'ActivityConfiguration',
    'DynamicIsland', 'DynamicIslandExpandedRegion', 'Widget', 'WidgetBundle', 'WidgetCenter',
    'UNMutableNotificationContent', 'UNNotificationRequest', 'UNCalendarNotificationTrigger',
    'UNTimeIntervalNotificationTrigger', 'UNUserNotificationCenter', 'LAContext', 'PDFDocument', 'PDFPage',
    'AVCaptureSession', 'AVCaptureDevice', 'AVCaptureMetadataOutput', 'AVCaptureVideoPreviewLayer',
    'MCSession', 'MCPeerID', 'MCNearbyServiceAdvertiser', 'MCNearbyServiceBrowser', 'Glass',
    'GlassEffectContainer', 'Alignment', 'EdgeInsets', 'GridItem', 'StrokeStyle', 'GraphicsContext',
    'Animation', 'Transaction', 'ContentTransition', 'AnyTransition', 'SymbolEffect', 'LocalizedStringKey',
    'AttributedString', 'Regex', 'NSRegularExpression', 'NSRange', 'CharacterSet', 'IndexSet', 'IndexPath',
}

OPTIONAL_STDLIB_MEMBERS = {
    'map', 'flatMap', 'unsafelyUnwrapped', 'none', 'some',
    'debugDescription', 'description', 'hash', 'hashValue', 'self',
}


def find_header_open_brace(code: str, start_idx: int) -> int:
    n = len(code)
    i = start_idx
    p_depth = b_depth = a_depth = 0
    while i < n:
        ch = code[i]
        if ch == '(':
            p_depth += 1
        elif ch == ')':
            if p_depth > 0:
                p_depth -= 1
        elif ch == '[':
            b_depth += 1
        elif ch == ']':
            if b_depth > 0:
                b_depth -= 1
        elif ch == '<':
            a_depth += 1
        elif ch == '>':
            if i > 0 and code[i - 1] == '-':
                pass
            elif a_depth > 0:
                a_depth -= 1
        elif ch == '{' and p_depth == 0 and b_depth == 0 and a_depth == 0:
            return i
        elif ch in (';', '}') and p_depth == 0 and b_depth == 0 and a_depth == 0:
            return -1
        i += 1
    return -1


def parse_type_blocks_in_range(
    sf: SanitizedFile,
    start: int,
    end: int,
    parent: Optional[str],
    out: List[TypeDecl],
) -> None:
    code = sf.code
    pos = start
    while pos < end:
        m = TYPE_DECL_RE.search(code, pos, end)
        if not m:
            break
        kind = m.group(1)
        name = m.group(2)
        decl_pos = m.start(1)
        brace_open = find_header_open_brace(code, m.end())
        if brace_open == -1 or brace_open >= end:
            pos = m.end()
            continue
        brace_close = find_matching_delim(code, brace_open, '{', '}')
        if brace_close == -1 or brace_close > end:
            pos = m.end()
            continue

        td = TypeDecl(
            kind=kind,
            name=name,
            file_rel=sf.rel_path,
            line=sf.line_of(decl_pos),
            body_start=brace_open + 1,
            body_end=brace_close,
            is_extension=(kind == 'extension'),
            parent=parent,
        )
        out.append(td)
        parse_type_blocks_in_range(sf, brace_open + 1, brace_close, name, out)
        pos = brace_close + 1


_BRACE_RE = re.compile(r'[{}]')


def mask_nested_braces_in_body(code: str, body_start: int, body_end: int) -> str:
    """Replaces interior of `{ ... }` blocks at depth >= 1 with spaces (preserving newlines and offsets)."""
    body = code[body_start:body_end]
    if '{' not in body:
        return body
    out: List[str] = []
    pos = 0
    depth = 0
    block_start = -1
    for m in _BRACE_RE.finditer(body):
        ch = m.group(0)
        idx = m.start()
        if ch == '{':
            if depth == 0:
                out.append(body[pos:idx + 1])
                block_start = idx + 1
            depth += 1
        else:
            if depth > 0:
                depth -= 1
                if depth == 0:
                    out.append(_blank_preserving_newlines(body[block_start:idx]))
                    out.append('}')
                    pos = idx + 1
    if depth == 0 and pos < len(body):
        out.append(body[pos:])
    elif depth > 0 and block_start >= 0:
        out.append(_blank_preserving_newlines(body[block_start:]))
    return ''.join(out)


def _preceding_line_wrappers(text: str, pos: int) -> List[str]:
    """Checks up to 2 immediately preceding lines for standalone `@Wrapper` attributes."""
    wrappers: List[str] = []
    cur = text.rfind('\n', 0, pos)
    checked = 0
    while cur > 0 and checked < 2:
        prev_nl = text.rfind('\n', 0, cur)
        line = text[prev_nl + 1:cur].strip()
        if not line:
            break
        if line.startswith('@'):
            wrappers.extend(WRAPPER_NAME_RE.findall(line))
            cur = prev_nl
            checked += 1
        else:
            break
    return wrappers


def extract_members_of_type(
    sf: SanitizedFile,
    td: TypeDecl,
) -> Tuple[List[FuncSig], List[FuncSig], List[PropDecl], Set[str]]:
    masked = mask_nested_braces_in_body(sf.code, td.body_start, td.body_end)
    funcs: List[FuncSig] = []
    inits: List[FuncSig] = []
    props: List[PropDecl] = []
    enum_cases: Set[str] = set()

    # 1. Functions and inits
    for m in FUNC_DECL_RE.finditer(masked):
        modifiers = m.group(1) or ''
        head = m.group(2)
        func_name = m.group(3)
        is_init = head.startswith('init')
        is_static = bool(STATIC_MOD_RE.search(modifiers))

        cur = m.end()
        mlen = len(masked)
        while cur < mlen and masked[cur].isspace():
            cur += 1
        if cur < mlen and masked[cur] == '<':
            gt = find_matching_delim(masked, cur, '<', '>')
            if gt != -1:
                cur = gt + 1
                while cur < mlen and masked[cur].isspace():
                    cur += 1
        if cur >= mlen or masked[cur] != '(':
            continue
        close_p = find_matching_delim(masked, cur, '(', ')')
        if close_p == -1:
            continue

        params = parse_param_list(masked[cur + 1:close_p])
        sig = FuncSig(
            name='init' if is_init else func_name,
            params=params,
            is_static=is_static,
            file_rel=sf.rel_path,
            line=sf.line_of(td.body_start + m.start(2)),
            in_extension=td.is_extension,
        )
        if is_init:
            inits.append(sig)
        else:
            funcs.append(sig)

    # 2. Properties (let / var) with incremental O(N) delimiter tracking
    last_pos = 0
    p_bal = b_bal = c_bal = 0
    for m in PROP_DECL_RE.finditer(masked):
        match_start = m.start(3)
        seg = masked[last_pos:match_start]
        p_bal += seg.count('(') - seg.count(')')
        b_bal += seg.count('[') - seg.count(']')
        c_bal += seg.count('{') - seg.count('}')
        last_pos = match_start
        if p_bal != 0 or b_bal != 0 or c_bal != 0:
            continue

        wrapper_block = m.group(1) or ''
        modifiers = m.group(2) or ''
        kw = m.group(3)
        prop_name = m.group(4)
        is_static = bool(STATIC_MOD_RE.search(modifiers))
        wrappers_list = WRAPPER_NAME_RE.findall(wrapper_block)
        wrappers_list.extend(_preceding_line_wrappers(masked, m.start()))
        wrappers = tuple(wrappers_list)

        rest_start = m.end()
        # Scan forward on masked from rest_start to end of property declaration
        p_d = b_d = a_d = 0
        brace_at = -1
        end_idx = len(masked)
        k = rest_start
        mlen = len(masked)
        while k < mlen:
            ch = masked[k]
            if ch == '(':
                p_d += 1
            elif ch == ')':
                if p_d > 0:
                    p_d -= 1
            elif ch == '[':
                b_d += 1
            elif ch == ']':
                if b_d > 0:
                    b_d -= 1
            elif ch == '<':
                a_d += 1
            elif ch == '>':
                if k > rest_start and masked[k - 1] == '-':
                    pass
                elif a_d > 0:
                    a_d -= 1
            elif ch == '{' and p_d == 0 and b_d == 0 and a_d == 0:
                brace_at = k
                end_idx = k
                break
            elif ch in ('\n', ';') and p_d == 0 and b_d == 0 and a_d == 0:
                end_idx = k
                break
            k += 1

        decl_tail = masked[rest_start:end_idx].strip()

        is_computed = False
        if brace_at != -1:
            abs_brace = td.body_start + brace_at
            abs_close = find_matching_delim(sf.code, abs_brace, '{', '}')
            if abs_close != -1:
                inner_brace = sf.code[abs_brace + 1:abs_close].strip()
                if not OBSERVER_RE.match(inner_brace):
                    if find_top_level_char(decl_tail, '=', respect_angles=True) == -1:
                        is_computed = True

        type_str = ''
        has_default = False
        if decl_tail.startswith(':'):
            after_colon = decl_tail[1:].strip()
            eq_idx = find_top_level_char(after_colon, '=', respect_angles=True)
            if eq_idx != -1:
                type_str = after_colon[:eq_idx].strip()
                has_default = True
            else:
                type_str = after_colon.strip()
        elif decl_tail.startswith('='):
            has_default = True

        prop = PropDecl(
            name=prop_name,
            type_str=type_str,
            norm_type=normalize_type(type_str),
            is_let=(kw == 'let'),
            is_static=is_static,
            has_default=has_default,
            is_optional=is_optional_type(type_str),
            wrappers=wrappers,
            line=sf.line_of(td.body_start + match_start),
            file_rel=sf.rel_path,
        )
        if not is_computed:
            td.stored_props.append(prop)
        props.append(prop)

    # 3. Enum cases
    if td.kind == 'enum':
        for m in ENUM_CASE_RE.finditer(masked):
            for _, item in split_top_level(m.group(1), ',', respect_angles=False):
                cm = re.match(r'\s*([A-Za-z_][A-Za-z0-9_]*)', item)
                if cm:
                    enum_cases.add(cm.group(1))

    return funcs, inits, props, enum_cases


def synthesize_memberwise_init(td: TypeDecl) -> Optional[FuncSig]:
    if td.kind != 'struct' or td.is_extension or td.has_explicit_init_in_primary:
        return None
    params: List[ParamSpec] = []
    for p in td.stored_props:
        if p.is_static:
            continue
        if any(w in SWIFTUI_EXCLUDED_INIT_WRAPPERS for w in p.wrappers):
            continue
        if p.is_let and p.has_default:
            continue
        has_def = p.has_default or (not p.is_let and p.is_optional)
        if any(w in SWIFTUI_DEFAULTED_INIT_WRAPPERS for w in p.wrappers) and p.has_default:
            has_def = True
        params.append(ParamSpec(
            label=p.name,
            internal_name=p.name,
            type_str=p.type_str,
            norm_type=p.norm_type,
            has_default=has_def,
            is_variadic=False,
            is_closure=('->' in p.type_str),
        ))
    return FuncSig(
        name='init',
        params=params,
        is_static=False,
        file_rel=td.file_rel,
        line=td.line,
        is_synthesized=True,
        in_extension=False,
    )


# ---------------------------------------------------------------------------
# Call-site argument extraction & overload matching
# ---------------------------------------------------------------------------

@dataclass
class CallArg:
    label: Optional[str]
    text: str
    offset: int


@dataclass
class ParsedCall:
    args: List[CallArg]
    has_trailing_closure: bool
    extra_trailing_labels: List[str]
    close_paren: int


_ARG_LABEL_RE = re.compile(r'^([A-Za-z_][A-Za-z0-9_]*)[ \t]*:(?!:)')
_EXTRA_TRAILING_RE = re.compile(r'([A-Za-z_][A-Za-z0-9_]*)[ \t]*:[ \t]*\{')


def parse_call_at(code: str, open_paren: int) -> Optional[ParsedCall]:
    close_paren = find_matching_delim(code, open_paren, '(', ')')
    if close_paren == -1:
        return None
    inner = code[open_paren + 1:close_paren]
    args: List[CallArg] = []
    if inner.strip():
        for rel_off, part in split_top_level(inner, ',', respect_angles=False):
            stripped = part.strip()
            if not stripped:
                continue
            abs_off = open_paren + 1 + rel_off + (len(part) - len(part.lstrip()))
            lm = _ARG_LABEL_RE.match(stripped)
            if lm:
                args.append(CallArg(label=lm.group(1), text=stripped, offset=abs_off))
            else:
                args.append(CallArg(label=None, text=stripped, offset=abs_off))

    has_trailing = False
    extra_labels: List[str] = []
    n = len(code)
    k = close_paren + 1
    while k < n and code[k] in ' \t':
        k += 1
    if k < n and code[k] == '{':
        has_trailing = True
        close_brace = find_matching_delim(code, k, '{', '}')
        while close_brace != -1:
            j = close_brace + 1
            while j < n and code[j] in ' \t\n':
                j += 1
            m_lbl = _EXTRA_TRAILING_RE.match(code, j)
            if not m_lbl:
                break
            extra_labels.append(m_lbl.group(1))
            brace_open = m_lbl.end() - 1
            close_brace = find_matching_delim(code, brace_open, '{', '}')

    return ParsedCall(
        args=args,
        has_trailing_closure=has_trailing,
        extra_trailing_labels=extra_labels,
        close_paren=close_paren,
    )


def _match_args_against_params(
    args: Sequence[CallArg],
    params: Sequence[ParamSpec],
) -> Tuple[bool, int, str]:
    m = len(params)
    j = 0
    matched_count = 0

    for a in args:
        found_idx = -1
        scan = j
        while scan < m:
            p = params[scan]
            if p.label == a.label:
                found_idx = scan
                break
            if p.has_default:
                scan += 1
                continue
            break

        if found_idx != -1:
            matched_count += 1
            j = found_idx if params[found_idx].is_variadic else found_idx + 1
            continue

        if a.label is None and j > 0 and j <= m and params[j - 1].is_variadic:
            matched_count += 1
            continue

        if a.label is not None:
            earlier = [idx for idx in range(0, j) if params[idx].label == a.label]
            later = [idx for idx in range(j, m) if params[idx].label == a.label]
            if earlier:
                prev_label = params[j - 1].label if j > 0 else None
                return (
                    False,
                    matched_count,
                    f"argument '{a.label}:' is out of order (must appear before '{prev_label}:')"
                    if prev_label else f"argument '{a.label}:' is duplicated or out of order",
                )
            if later:
                missing_req = [
                    (params[idx].label or f"_{idx}")
                    for idx in range(j, later[0])
                    if not params[idx].has_default
                ]
                return (
                    False,
                    matched_count,
                    f"missing required argument(s) {', '.join(repr(x) for x in missing_req)} before '{a.label}:'",
                )
            if j < m and params[j].label is None:
                return (
                    False,
                    matched_count,
                    f"unexpected argument label '{a.label}:' for unlabeled parameter '_ {params[j].internal_name}'",
                )
            valid_labels = [p.label if p.label is not None else '_' for p in params]
            return (
                False,
                matched_count,
                f"unknown argument label '{a.label}:' (expected labels in order: ({', '.join(valid_labels)}))",
            )
        else:
            if j < m:
                return (
                    False,
                    matched_count,
                    f"missing argument label '{params[j].label}:' for parameter {j + 1}",
                )
            return (False, matched_count, f"extra unlabeled argument (expected at most {m} parameters)")

    missing_tail = [p.label or f"_ {p.internal_name}" for p in params[j:] if not p.has_default]
    if missing_tail:
        return (
            False,
            matched_count,
            f"missing required argument(s): {', '.join(repr(x) for x in missing_tail)}",
        )
    return (True, matched_count, "")


def match_call_to_overloads(call: ParsedCall, overloads: Sequence[FuncSig]) -> Tuple[bool, str]:
    best_score = -1
    best_reason = "no matching overload"

    for sig in overloads:
        if not call.extra_trailing_labels:
            ok, score, reason = _match_args_against_params(call.args, sig.params)
            if ok:
                return True, ""
            if score > best_score:
                best_score = score
                best_reason = reason

        if call.has_trailing_closure:
            n_params = len(sig.params)
            if call.extra_trailing_labels:
                extra_count = len(call.extra_trailing_labels)
                for tc_idx in range(n_params - 1 - extra_count, -1, -1):
                    if not sig.params[tc_idx].is_closure:
                        continue
                    rem_after = sig.params[tc_idx + 1:]
                    extra_call_args = [CallArg(label=lbl, text='', offset=0) for lbl in call.extra_trailing_labels]
                    ok_tail, _, _ = _match_args_against_params(extra_call_args, rem_after)
                    if ok_tail:
                        ok_head, score_h, reason_h = _match_args_against_params(call.args, sig.params[:tc_idx])
                        if ok_head:
                            return True, ""
                        if score_h > best_score:
                            best_score = score_h
                            best_reason = reason_h
            else:
                for tc_idx in range(n_params - 1, -1, -1):
                    if not sig.params[tc_idx].is_closure:
                        if not sig.params[tc_idx].has_default:
                            break
                        continue
                    ok_head, score_h, reason_h = _match_args_against_params(call.args, sig.params[:tc_idx])
                    if ok_head:
                        return True, ""
                    if score_h > best_score:
                        best_score = score_h
                        best_reason = reason_h

    return False, best_reason


# ---------------------------------------------------------------------------
# Rule 1: Kotlin-style named arguments (`ident = val`) inside Swift calls
# ---------------------------------------------------------------------------

NON_CALL_KEYWORDS_BEFORE_PAREN = {
    'func', 'init', 'subscript', 'macro', 'case', 'enum', 'struct', 'class',
    'protocol', 'actor', 'typealias', 'operator', 'precedencegroup', 'extension',
    'if', 'while', 'guard', 'switch', 'for', 'catch', 'return', 'throw', 'where',
    'in', 'as', 'is', 'try', 'await', 'let', 'var', 'defer', 'repeat', 'else',
    'sizeof', 'typeof', 'get', 'set', 'willSet', 'didSet',
}

DECL_HEADER_KEYWORDS = {'func', 'init', 'subscript', 'macro', 'case', 'operator'}


def _prev_token_before(code: str, idx: int) -> Tuple[str, int]:
    j = idx - 1
    while j >= 0 and code[j] in ' \t':
        j -= 1
    if j < 0:
        return '', -1
    if code[j].isalnum() or code[j] == '_':
        end = j + 1
        while j >= 0 and (code[j].isalnum() or code[j] == '_'):
            j -= 1
        return code[j + 1:end], j + 1
    return code[j], j


def _is_declaration_or_attribute_paren(code: str, open_paren: int) -> bool:
    tok, tok_start = _prev_token_before(code, open_paren)
    if not tok:
        return True

    if tok in ('?', '!') and tok_start > 0:
        prev_tok, prev_start = _prev_token_before(code, tok_start)
        if prev_tok == 'init':
            return True
        tok, tok_start = prev_tok, prev_start

    if tok == '>':
        depth = 0
        k = tok_start
        while k >= 0:
            if code[k] == '>':
                depth += 1
            elif code[k] == '<':
                depth -= 1
                if depth == 0:
                    break
            k -= 1
        if k > 0:
            tok, tok_start = _prev_token_before(code, k)

    if tok in NON_CALL_KEYWORDS_BEFORE_PAREN:
        return True

    if tok_start > 0 and code[tok_start - 1] in ('@', '#'):
        return True

    if not (tok[0].isalpha() or tok[0] == '_' or tok in (']', ')')):
        return True

    prev2, _ = _prev_token_before(code, tok_start)
    if prev2 in DECL_HEADER_KEYWORDS or prev2 in ('let', 'var'):
        return True

    return False


KOTLIN_ARG_CANDIDATE_RE = re.compile(r'[(,]\s*([A-Za-z_][A-Za-z0-9_]*)[ \t]*=(?!=)')


def _find_enclosing_open_paren(code: str, idx: int) -> int:
    """Walks backwards from idx to find the immediately enclosing unmatched `(` (stopping if `{` or `[` encloses first)."""
    p_depth = 0
    b_depth = 0
    c_depth = 0
    i = idx
    while i >= 0:
        ch = code[i]
        if ch == ')':
            p_depth += 1
        elif ch == '(':
            if p_depth == 0:
                return i if (b_depth == 0 and c_depth == 0) else -1
            p_depth -= 1
        elif ch == ']':
            b_depth += 1
        elif ch == '[':
            if b_depth == 0:
                return -1
            b_depth -= 1
        elif ch == '}':
            c_depth += 1
        elif ch == '{':
            if c_depth == 0:
                return -1
            c_depth -= 1
        i -= 1
    return -1


def check_rule1_kotlin_named_args(files: Sequence[SanitizedFile], violations: List[Violation]) -> None:
    for sf in files:
        code = sf.code
        if '=' not in code or '(' not in code:
            continue
        for m in KOTLIN_ARG_CANDIDATE_RE.finditer(code):
            delim_idx = m.start()
            arg_name = m.group(1)
            arg_pos = m.start(1)
            if code[delim_idx] == '(':
                open_p = delim_idx
            else:
                open_p = _find_enclosing_open_paren(code, delim_idx - 1)
            if open_p == -1:
                continue
            if _is_declaration_or_attribute_paren(code, open_p):
                continue
            violations.append(Violation(
                rel_path=sf.rel_path,
                line=sf.line_of(arg_pos),
                rule='KOTLIN-NAMED-ARG',
                message=(
                    f"Kotlin-style named argument '{arg_name} = ...' in Swift call; "
                    f"use '{arg_name}: ...' instead."
                ),
            ))


# ---------------------------------------------------------------------------
# Rule 2: Forbid `[!=]= .none` on `userInfo[...]` / `Any?`
# ---------------------------------------------------------------------------

ANY_DICT_DECL_RE = re.compile(
    r'\b([A-Za-z_][A-Za-z0-9_]*)[ \t]*:[ \t]*\[[ \t]*[A-Za-z_][A-Za-z0-9_]*[ \t]*:[ \t]*Any\b'
)
ANY_OPT_DECL_RE = re.compile(
    r'\b([A-Za-z_][A-Za-z0-9_]*)[ \t]*:[ \t]*(?:Any|AnyObject)\?'
)


def check_rule2_any_optional_none(files: Sequence[SanitizedFile], violations: List[Violation]) -> None:
    for sf in files:
        code = sf.code
        if '.none' not in code:
            continue

        any_dict_names: Set[str] = {'userInfo'}
        any_opt_names: Set[str] = set()

        for m in ANY_DICT_DECL_RE.finditer(code):
            any_dict_names.add(m.group(1))
        for m in ANY_OPT_DECL_RE.finditer(code):
            any_opt_names.add(m.group(1))

        dict_alt = '|'.join(re.escape(x) for x in sorted(any_dict_names))
        pat_dict_rhs = re.compile(rf'\b(?:{dict_alt})[ \t]*\[[^\]]+\][ \t]*(==|!=)[ \t]*\.none\b')
        pat_dict_lhs = re.compile(rf'\.none[ \t]*(==|!=)[ \t]*(?:[A-Za-z_][A-Za-z0-9_.]*\.)?(?:{dict_alt})[ \t]*\[[^\]]+\]')

        seen_offsets: Set[int] = set()
        for pat in (pat_dict_rhs, pat_dict_lhs):
            for m in pat.finditer(code):
                if m.start() in seen_offsets:
                    continue
                seen_offsets.add(m.start())
                violations.append(Violation(
                    rel_path=sf.rel_path,
                    line=sf.line_of(m.start()),
                    rule='ANY-OPTIONAL-NONE',
                    message=(
                        "Comparing 'Any?' / 'userInfo[...]' with '== .none' or '!= .none' fails in Xcode 26; "
                        "use '!= nil' or downcast with 'as? String'."
                    ),
                ))

        if any_opt_names:
            opt_alt = '|'.join(re.escape(x) for x in sorted(any_opt_names))
            pat_opt_rhs = re.compile(rf'\b(?:{opt_alt})[ \t]*(==|!=)[ \t]*\.none\b')
            pat_opt_lhs = re.compile(rf'\.none[ \t]*(==|!=)[ \t]*\b(?:{opt_alt})\b')
            for pat in (pat_opt_rhs, pat_opt_lhs):
                for m in pat.finditer(code):
                    if m.start() in seen_offsets:
                        continue
                    seen_offsets.add(m.start())
                    violations.append(Violation(
                        rel_path=sf.rel_path,
                        line=sf.line_of(m.start()),
                        rule='ANY-OPTIONAL-NONE',
                        message=(
                            "Comparing 'Any?' value with '== .none' or '!= .none' fails in Xcode 26; "
                            "use '!= nil' or downcast with 'as? ...'."
                        ),
                    ))


# ---------------------------------------------------------------------------
# Project Symbol Index (used by Rules 3, 4, 5d, 6)
# ---------------------------------------------------------------------------

class SwiftSymbolIndex:
    def __init__(self, files: Sequence[SanitizedFile]) -> None:
        self.files = files
        self.type_decls: List[TypeDecl] = []
        self.primary_types: Dict[str, List[TypeDecl]] = {}
        self.extension_decls: Dict[str, List[TypeDecl]] = {}

        self.static_funcs: Dict[str, Dict[str, List[FuncSig]]] = {}
        self.instance_funcs: Dict[str, Dict[str, List[FuncSig]]] = {}
        self.static_props: Dict[str, Set[str]] = {}
        self.instance_props: Dict[str, Set[str]] = {}
        self.enum_cases: Dict[str, Set[str]] = {}
        self.nested_types: Dict[str, Set[str]] = {}

        self.type_inits: Dict[str, List[FuncSig]] = {}
        self.extension_inits: Dict[str, List[FuncSig]] = {}
        self.primary_explicit_inits: Dict[str, List[FuncSig]] = {}
        self.synthesized_inits: Dict[str, List[FuncSig]] = {}

        self.view_modifiers: Dict[str, List[FuncSig]] = {}
        self.prop_optional_in: Dict[str, Set[str]] = {}
        self.prop_non_optional_in: Dict[str, Set[str]] = {}
        self.optional_extension_members: Set[str] = set(OPTIONAL_STDLIB_MEMBERS)
        self.non_view_method_names: Set[str] = set()

        self._build()

    def _build(self) -> None:
        for sf in self.files:
            decls: List[TypeDecl] = []
            parse_type_blocks_in_range(sf, 0, len(sf.code), None, decls)
            self.type_decls.extend(decls)

            for td in decls:
                if td.parent:
                    self.nested_types.setdefault(td.parent, set()).add(td.name)

                funcs, inits, props, cases = extract_members_of_type(sf, td)

                if td.is_extension:
                    self.extension_decls.setdefault(td.name, []).append(td)
                else:
                    self.primary_types.setdefault(td.name, []).append(td)
                    if inits:
                        td.has_explicit_init_in_primary = True

                if td.is_extension and td.name == 'View':
                    for fn in funcs:
                        if not fn.is_static:
                            self.view_modifiers.setdefault(fn.name, []).append(fn)

                if td.is_extension and td.name == 'Optional':
                    for fn in funcs:
                        self.optional_extension_members.add(fn.name)
                    for p in props:
                        self.optional_extension_members.add(p.name)

                for fn in funcs:
                    if fn.is_static:
                        self.static_funcs.setdefault(td.name, {}).setdefault(fn.name, []).append(fn)
                    else:
                        self.instance_funcs.setdefault(td.name, {}).setdefault(fn.name, []).append(fn)
                        if td.name != 'View':
                            self.non_view_method_names.add(fn.name)

                if inits:
                    self.type_inits.setdefault(td.name, []).extend(inits)
                    if td.is_extension:
                        self.extension_inits.setdefault(td.name, []).extend(inits)
                    else:
                        self.primary_explicit_inits.setdefault(td.name, []).extend(inits)

                for p in props:
                    if p.is_static:
                        self.static_props.setdefault(td.name, set()).add(p.name)
                    else:
                        self.instance_props.setdefault(td.name, set()).add(p.name)
                        if p.type_str:
                            if p.is_optional:
                                self.prop_optional_in.setdefault(p.name, set()).add(td.name)
                            else:
                                self.prop_non_optional_in.setdefault(p.name, set()).add(td.name)

                if cases:
                    self.enum_cases.setdefault(td.name, set()).update(cases)

        for name, tds in self.primary_types.items():
            for td in tds:
                if td.kind == 'struct' and not td.has_explicit_init_in_primary:
                    synth = synthesize_memberwise_init(td)
                    if synth is not None:
                        self.synthesized_inits.setdefault(name, []).append(synth)
                        self.type_inits.setdefault(name, []).append(synth)
                elif td.kind == 'class' and not td.has_explicit_init_in_primary:
                    if all(p.has_default or (not p.is_let and p.is_optional) for p in td.stored_props if not p.is_static):
                        default_init = FuncSig(
                            name='init',
                            params=[],
                            file_rel=td.file_rel,
                            line=td.line,
                            is_synthesized=True,
                        )
                        self.type_inits.setdefault(name, []).append(default_init)


# ---------------------------------------------------------------------------
# Rule 3: Symbol existence, unlabeled `_`, valid labels & exact order
# ---------------------------------------------------------------------------

_DECL_CONTEXT_TOKENS = {
    'struct', 'class', 'enum', 'protocol', 'actor', 'extension', 'func', 'typealias',
    'case', 'import', 'as', 'is', 'catch', 'throws', '->', ':', '.',
}

_TYPED_VAR_ALL_RE = re.compile(r'\b([A-Za-z_][A-Za-z0-9_]*)[ \t]*:[ \t]*([A-Za-z_][A-Za-z0-9_]*)\??\b')
_CAMPUS_THEME_RE = re.compile(r'(?<![A-Za-z0-9_.])CampusTheme\.([A-Za-z_][A-Za-z0-9_]*)')
_CAMPUS_ACCENT_STATIC_RE = re.compile(r'(?<![A-Za-z0-9_.])CampusAccentColor\.([A-Za-z_][A-Za-z0-9_]*)')
_CAMPUS_ACCENT_EXPR_RE = re.compile(
    r'(?:\(\s*[A-Za-z_][A-Za-z0-9_?.]*accentColor\s*\?\?\s*\.[A-Za-z_][A-Za-z0-9_]*\s*\)'
    r'|\bCampusAccentColor\.[a-z][A-Za-z0-9_]*'
    r'|\b[A-Za-z_][A-Za-z0-9_]*\??\.accentColor\??)[ \t]*\.[ \t]*([A-Za-z_][A-Za-z0-9_]*)'
)
_CAMPUS_STORE_STATIC_RE = re.compile(r'(?<![A-Za-z0-9_.])CampusStore\.([A-Za-z_][A-Za-z0-9_]*)')
_DOT_CALL_RE = re.compile(r'\.[ \t]*([a-z_][A-Za-z0-9_]*)[ \t]*\(')
_UPPER_CALL_RE = re.compile(r'(?<![A-Za-z0-9_.])([A-Z][A-Za-z0-9_]*)[ \t]*\(')
_RECV_METHOD_CALL_RE = re.compile(r'(?<![A-Za-z0-9_.])([a-z_][A-Za-z0-9_]*(?:\.store)?)\??\.([A-Za-z_][A-Za-z0-9_]*)[ \t]*\(')


def _is_declaration_context(code: str, ident_start: int) -> bool:
    prev_tok, _ = _prev_token_before(code, ident_start)
    return prev_tok in _DECL_CONTEXT_TOKENS


def check_rule3_symbols(
    files: Sequence[SanitizedFile],
    index: SwiftSymbolIndex,
    violations: List[Violation],
) -> None:
    ct_static_funcs = index.static_funcs.get('CampusTheme', {})
    ct_static_props = index.static_props.get('CampusTheme', set())
    ct_nested = index.nested_types.get('CampusTheme', set())
    ct_all_members = set(ct_static_funcs.keys()) | ct_static_props | ct_nested | {'self', 'Type'}

    cac_static_funcs = index.static_funcs.get('CampusAccentColor', {})
    cac_static_props = index.static_props.get('CampusAccentColor', set())
    cac_cases = index.enum_cases.get('CampusAccentColor', set())
    cac_inst_funcs = index.instance_funcs.get('CampusAccentColor', {})
    cac_inst_props = index.instance_props.get('CampusAccentColor', set())
    cac_all_static = (
        set(cac_static_funcs.keys()) | cac_static_props | cac_cases
        | {'allCases', 'self', 'Type', 'init', 'RawValue'}
    )
    cac_all_inst = (
        set(cac_inst_funcs.keys()) | cac_inst_props
        | {'rawValue', 'hashValue', 'hash', 'self', 'description'}
    )

    view_mods = {
        name: overloads
        for name, overloads in index.view_modifiers.items()
        if name not in index.non_view_method_names
    }

    cs_static_funcs = index.static_funcs.get('CampusStore', {})
    cs_static_props = index.static_props.get('CampusStore', set())
    cs_inst_funcs = index.instance_funcs.get('CampusStore', {})
    cs_inst_props = index.instance_props.get('CampusStore', set())
    cs_nested = index.nested_types.get('CampusStore', set())
    cs_all_static = set(cs_static_funcs.keys()) | cs_static_props | cs_nested | {'self', 'Type', 'init'}
    cs_all_inst = set(cs_inst_funcs.keys()) | cs_inst_props | {'self'}

    checked_init_types: Dict[str, List[FuncSig]] = {}
    for tname, overloads in index.type_inits.items():
        if tname in STDLIB_AND_SDK_TYPES:
            continue
        prim = index.primary_types.get(tname, [])
        if not prim or any(td.kind not in ('struct', 'class') for td in prim):
            continue
        if overloads:
            checked_init_types[tname] = overloads

    for sf in files:
        code = sf.code
        code_len = len(code)

        # Single pass per file to collect variable -> declared types map
        var_types: Dict[str, Set[str]] = {}
        for m in _TYPED_VAR_ALL_RE.finditer(code):
            var_types.setdefault(m.group(1), set()).add(m.group(2))

        cac_vars = {
            v for v, ts in var_types.items()
            if 'CampusAccentColor' in ts and 'Color' not in ts and v != 'accentColor'
        }
        cs_vars = {
            v for v, ts in var_types.items()
            if 'CampusStore' in ts
        }
        for default_store_name in ('store', 'campusStore'):
            if default_store_name not in var_types or 'CampusStore' in var_types[default_store_name]:
                cs_vars.add(default_store_name)
        cs_vars.add('viewModel.store')

        # --- 3a. CampusTheme.<member> ---
        if 'CampusTheme.' in code:
            for m in _CAMPUS_THEME_RE.finditer(code):
                member = m.group(1)
                k = m.end()
                while k < code_len and code[k] in ' \t':
                    k += 1
                is_call = (k < code_len and code[k] == '(')
                if member not in ct_all_members:
                    violations.append(Violation(
                        rel_path=sf.rel_path,
                        line=sf.line_of(m.start()),
                        rule='SWIFT-SYMBOL',
                        message=f"'CampusTheme.{member}' does not exist in CampusTheme.",
                    ))
                elif is_call and member in ct_static_funcs:
                    call = parse_call_at(code, k)
                    if call is not None:
                        ok, reason = match_call_to_overloads(call, ct_static_funcs[member])
                        if not ok:
                            violations.append(Violation(
                                rel_path=sf.rel_path,
                                line=sf.line_of(m.start()),
                                rule='SWIFT-SYMBOL',
                                message=f"Invalid call to 'CampusTheme.{member}(...)': {reason}.",
                            ))

        # --- 3b. CampusAccentColor static & expression instance calls ---
        if 'CampusAccentColor.' in code:
            for m in _CAMPUS_ACCENT_STATIC_RE.finditer(code):
                member = m.group(1)
                k = m.end()
                while k < code_len and code[k] in ' \t':
                    k += 1
                is_call = (k < code_len and code[k] == '(')
                if member not in cac_all_static:
                    violations.append(Violation(
                        rel_path=sf.rel_path,
                        line=sf.line_of(m.start()),
                        rule='SWIFT-SYMBOL',
                        message=f"'CampusAccentColor.{member}' does not exist.",
                    ))
                elif is_call and member in cac_static_funcs:
                    call = parse_call_at(code, k)
                    if call is not None:
                        ok, reason = match_call_to_overloads(call, cac_static_funcs[member])
                        if not ok:
                            violations.append(Violation(
                                rel_path=sf.rel_path,
                                line=sf.line_of(m.start()),
                                rule='SWIFT-SYMBOL',
                                message=f"Invalid call to 'CampusAccentColor.{member}(...)': {reason}.",
                            ))

        if 'accentColor' in code or 'CampusAccentColor.' in code:
            for m in _CAMPUS_ACCENT_EXPR_RE.finditer(code):
                member = m.group(1)
                k = m.end()
                while k < code_len and code[k] in ' \t':
                    k += 1
                if k < code_len and code[k] == '(':
                    if member not in cac_all_inst:
                        violations.append(Violation(
                            rel_path=sf.rel_path,
                            line=sf.line_of(m.start(1)),
                            rule='SWIFT-SYMBOL',
                            message=f"'CampusAccentColor' has no method '{member}(...)'.",
                        ))
                    elif member in cac_inst_funcs:
                        call = parse_call_at(code, k)
                        if call is not None:
                            ok, reason = match_call_to_overloads(call, cac_inst_funcs[member])
                            if not ok:
                                violations.append(Violation(
                                    rel_path=sf.rel_path,
                                    line=sf.line_of(m.start(1)),
                                    rule='SWIFT-SYMBOL',
                                    message=f"Invalid call to 'CampusAccentColor.{member}(...)': {reason}.",
                                ))

        # --- 3c. extension View modifiers (single O(1) dict lookup per `.method(`) ---
        if view_mods:
            for m in _DOT_CALL_RE.finditer(code):
                mod_name = m.group(1)
                overloads = view_mods.get(mod_name)
                if overloads is None:
                    continue
                open_p = m.end() - 1
                call = parse_call_at(code, open_p)
                if call is not None:
                    ok, reason = match_call_to_overloads(call, overloads)
                    if not ok:
                        violations.append(Violation(
                            rel_path=sf.rel_path,
                            line=sf.line_of(m.start(1)),
                            rule='SWIFT-SYMBOL',
                            message=f"Invalid call to View modifier '.{mod_name}(...)': {reason}.",
                        ))

        # --- 3d. CampusStore static & instance + CampusAccentColor typed vars (single scan) ---
        if 'CampusStore.' in code:
            for m in _CAMPUS_STORE_STATIC_RE.finditer(code):
                member = m.group(1)
                k = m.end()
                while k < code_len and code[k] in ' \t':
                    k += 1
                is_call = (k < code_len and code[k] == '(')
                if member not in cs_all_static:
                    violations.append(Violation(
                        rel_path=sf.rel_path,
                        line=sf.line_of(m.start()),
                        rule='SWIFT-SYMBOL',
                        message=f"'CampusStore.{member}' does not exist.",
                    ))
                elif is_call and member in cs_static_funcs:
                    call = parse_call_at(code, k)
                    if call is not None:
                        ok, reason = match_call_to_overloads(call, cs_static_funcs[member])
                        if not ok:
                            violations.append(Violation(
                                rel_path=sf.rel_path,
                                line=sf.line_of(m.start()),
                                rule='SWIFT-SYMBOL',
                                message=f"Invalid call to 'CampusStore.{member}(...)': {reason}.",
                            ))

        for m in _RECV_METHOD_CALL_RE.finditer(code):
            recv = m.group(1)
            method = m.group(2)
            open_p = m.end() - 1

            if recv in cs_vars:
                if method in OPTIONAL_STDLIB_MEMBERS:
                    continue
                if method not in cs_all_inst:
                    violations.append(Violation(
                        rel_path=sf.rel_path,
                        line=sf.line_of(m.start(2)),
                        rule='SWIFT-SYMBOL',
                        message=f"'CampusStore' has no method '{method}(...)'.",
                    ))
                elif method in cs_inst_funcs:
                    call = parse_call_at(code, open_p)
                    if call is not None:
                        ok, reason = match_call_to_overloads(call, cs_inst_funcs[method])
                        if not ok:
                            violations.append(Violation(
                                rel_path=sf.rel_path,
                                line=sf.line_of(m.start(2)),
                                rule='SWIFT-SYMBOL',
                                message=f"Invalid call to 'CampusStore.{method}(...)': {reason}.",
                            ))
            elif recv in cac_vars:
                if method in OPTIONAL_STDLIB_MEMBERS:
                    continue
                if method not in cac_all_inst:
                    violations.append(Violation(
                        rel_path=sf.rel_path,
                        line=sf.line_of(m.start(2)),
                        rule='SWIFT-SYMBOL',
                        message=f"'CampusAccentColor' has no method '{method}(...)'.",
                    ))
                elif method in cac_inst_funcs:
                    call = parse_call_at(code, open_p)
                    if call is not None:
                        ok, reason = match_call_to_overloads(call, cac_inst_funcs[method])
                        if not ok:
                            violations.append(Violation(
                                rel_path=sf.rel_path,
                                line=sf.line_of(m.start(2)),
                                rule='SWIFT-SYMBOL',
                                message=f"Invalid call to 'CampusAccentColor.{method}(...)': {reason}.",
                            ))

        # --- 3e. Project struct/class init(...) calls (single O(1) dict lookup per `UpperIdent(`) ---
        if checked_init_types:
            for m in _UPPER_CALL_RE.finditer(code):
                tname = m.group(1)
                overloads = checked_init_types.get(tname)
                if overloads is None:
                    continue
                if _is_declaration_context(code, m.start(1)):
                    continue
                open_p = m.end() - 1
                call = parse_call_at(code, open_p)
                if call is not None:
                    ok, reason = match_call_to_overloads(call, overloads)
                    if not ok:
                        violations.append(Violation(
                            rel_path=sf.rel_path,
                            line=sf.line_of(m.start(1)),
                            rule='SWIFT-SYMBOL',
                            message=f"Invalid initializer call '{tname}(...)': {reason}.",
                        ))


# ---------------------------------------------------------------------------
# Rule 4: Missing optional chaining (`.prop.method(` without `?`)
# ---------------------------------------------------------------------------

_OPT_CHAIN_SCAN_RE = re.compile(
    r'([A-Za-z0-9_)\]]\??)[ \t]*\.[ \t]*([a-z_][A-Za-z0-9_]*)[ \t]*\.[ \t]*([A-Za-z_][A-Za-z0-9_]*)[ \t]*(\(?)'
)


def check_rule4_optional_chaining(
    files: Sequence[SanitizedFile],
    index: SwiftSymbolIndex,
    violations: List[Violation],
) -> None:
    unambig_opt_props = {
        prop
        for prop in index.prop_optional_in
        if prop not in index.prop_non_optional_in
    }
    if not unambig_opt_props:
        return

    opt_members = index.optional_extension_members

    for sf in files:
        code = sf.code
        for m in _OPT_CHAIN_SCAN_RE.finditer(code):
            prop_name = m.group(2)
            if prop_name not in unambig_opt_props:
                continue
            member = m.group(3)
            has_paren = (m.group(4) == '(')
            if not has_paren and member not in ('isEmpty', 'count', 'utf8', 'utf16'):
                continue
            if member in opt_members:
                continue

            prefix_start = m.start()
            if prefix_start > 0 and code[prefix_start - 1] == '\\':
                continue

            k = prefix_start
            if code[k] == '?':
                k -= 1
            ident_end = k + 1
            while k >= 0 and (code[k].isalnum() or code[k] == '_'):
                k -= 1
            prev_ident = code[k + 1:ident_end]
            if k >= 0 and code[k] in ('\\', '$'):
                continue
            if prev_ident and prev_ident[0].isupper():
                continue

            violations.append(Violation(
                rel_path=sf.rel_path,
                line=sf.line_of(m.start(2)),
                rule='OPTIONAL-CHAINING',
                message=(
                    f"Missing optional chaining on optional property '.{prop_name}' before '.{member}'; "
                    f"use '.{prop_name}?.{member}' or unwrap safely."
                ),
            ))


# ---------------------------------------------------------------------------
# Rule 5: project.yml <-> disk, UIAppFonts, Assets.xcassets, Widget isolation
# ---------------------------------------------------------------------------

@dataclass
class ProjectTargetConfig:
    name: str
    sources: List[Dict[str, object]] = field(default_factory=list)
    settings: Dict[str, str] = field(default_factory=dict)


def parse_project_yml(path: Path) -> Dict[str, ProjectTargetConfig]:
    lines = path.read_text(encoding='utf-8', errors='replace').splitlines()
    targets: Dict[str, ProjectTargetConfig] = {}

    in_targets = False
    cur_target: Optional[ProjectTargetConfig] = None
    section: Optional[str] = None
    in_excludes = False
    in_settings_base = False
    cur_source: Optional[Dict[str, object]] = None

    for raw_line in lines:
        stripped = raw_line.strip()
        if not stripped or stripped.startswith('#'):
            continue
        indent = len(raw_line) - len(raw_line.lstrip(' '))

        if indent == 0:
            in_targets = stripped.startswith('targets:')
            cur_target = None
            section = None
            in_excludes = False
            in_settings_base = False
            cur_source = None
            continue

        if not in_targets:
            continue

        if indent == 2 and stripped.endswith(':'):
            tname = stripped[:-1].strip()
            cur_target = ProjectTargetConfig(name=tname)
            targets[tname] = cur_target
            section = None
            in_excludes = False
            in_settings_base = False
            cur_source = None
            continue

        if cur_target is None:
            continue

        if indent == 4 and stripped.endswith(':'):
            key = stripped[:-1].strip()
            section = key if key in ('sources', 'settings') else 'other'
            in_excludes = False
            in_settings_base = False
            cur_source = None
            continue

        if section == 'sources':
            if indent == 6 and stripped.startswith('- '):
                item_str = stripped[2:].strip()
                cur_source = {'excludes': [], 'optional': False}
                if item_str.startswith('path:'):
                    cur_source['path'] = item_str[5:].strip().strip('"\'')
                else:
                    cur_source['path'] = item_str.strip('"\'')
                cur_target.sources.append(cur_source)
                in_excludes = False
            elif indent == 8 and cur_source is not None:
                if stripped == 'excludes:':
                    in_excludes = True
                elif ':' in stripped:
                    in_excludes = False
                    k, v = stripped.split(':', 1)
                    k = k.strip()
                    v = v.strip().strip('"\'')
                    if k == 'optional':
                        cur_source['optional'] = (v.lower() == 'true')
                    else:
                        cur_source[k] = v
            elif indent == 10 and in_excludes and cur_source is not None and stripped.startswith('- '):
                excl = stripped[2:].strip().strip('"\'')
                cur_source['excludes'].append(excl)  # type: ignore[union-attr]

        elif section == 'settings':
            if indent == 6 and stripped == 'base:':
                in_settings_base = True
            elif indent == 6 and stripped.endswith(':'):
                in_settings_base = False
            elif indent == 8 and in_settings_base and ':' in stripped:
                k, v = stripped.split(':', 1)
                cur_target.settings[k.strip()] = v.strip().strip('"\'')

    return targets


def _matches_exclude(rel_under_source: str, pattern: str) -> bool:
    norm = rel_under_source.replace('\\', '/')
    pat = pattern.replace('\\', '/')
    if pat.endswith('/**'):
        prefix = pat[:-3].rstrip('/')
        return norm == prefix or norm.startswith(prefix + '/')
    return fnmatch.fnmatch(norm, pat)


def resolve_target_swift_files(ios_app_dir: Path, target: ProjectTargetConfig) -> Set[Path]:
    result: Set[Path] = set()
    for src in target.sources:
        if src.get('buildPhase') == 'resources':
            continue
        rel = str(src.get('path', ''))
        if not rel:
            continue
        full = (ios_app_dir / rel).resolve()
        excludes = list(src.get('excludes', []))  # type: ignore[arg-type]
        if full.is_file():
            if full.suffix == '.swift':
                result.add(full)
        elif full.is_dir():
            for f in full.rglob('*.swift'):
                rel_under = f.relative_to(full).as_posix()
                if any(_matches_exclude(rel_under, ex) for ex in excludes):
                    continue
                result.add(f.resolve())
    return result


_UIAPP_SHARED_RE = re.compile(r'\bUIApplication[ \t]*\.[ \t]*shared\b')
_UPPER_IDENT_RE = re.compile(r'(?<![A-Za-z0-9_.])([A-Z][A-Za-z0-9_]*)\b')


def check_rule5_project_resources_widget(
    repo_root: Path,
    ios_app_dir: Path,
    sanitized_by_path: Dict[Path, SanitizedFile],
    index: SwiftSymbolIndex,
    violations: List[Violation],
) -> None:
    project_yml = ios_app_dir / 'project.yml'
    if not project_yml.is_file():
        return

    rel_proj = project_yml.relative_to(repo_root).as_posix()
    targets = parse_project_yml(project_yml)
    if not targets:
        violations.append(Violation(rel_proj, 1, 'IOS-PROJECT', 'No targets parsed from project.yml.'))
        return

    all_target_swift: Set[Path] = set()
    target_swift_map: Dict[str, Set[Path]] = {}
    fonts_dir = ios_app_dir / 'CampusUFOP' / 'Resources' / 'Fonts'
    disk_fonts = (
        {f.name for f in fonts_dir.iterdir() if f.is_file() and f.suffix.lower() in ('.ttf', '.otf')}
        if fonts_dir.is_dir() else set()
    )

    android_assets_dir = repo_root / 'android-app' / 'app' / 'src' / 'main' / 'assets'
    for tname, tcfg in targets.items():
        for src in tcfg.sources:
            sp = str(src.get('path', ''))
            is_opt = bool(src.get('optional', False))
            if sp and not is_opt:
                full = ios_app_dir / sp
                if not full.exists():
                    # Resources/Data/*.json are copied from android-app/app/src/main/assets/ during iOS CI builds
                    sp_norm = sp.replace('\\', '/')
                    if sp_norm == 'CampusUFOP/Resources/Data' and android_assets_dir.is_dir():
                        continue
                    if sp_norm.startswith('CampusUFOP/Resources/Data/'):
                        rel_asset = sp_norm[len('CampusUFOP/Resources/Data/'):]
                        if (android_assets_dir / rel_asset).is_file():
                            continue
                    violations.append(Violation(
                        rel_proj, 0, 'IOS-PROJECT',
                        f"Target '{tname}' references missing source/resource path 'ios-app/{sp}'.",
                    ))

        for setting_key in ('INFOPLIST_FILE', 'CODE_SIGN_ENTITLEMENTS'):
            val = tcfg.settings.get(setting_key)
            if val:
                full = ios_app_dir / val
                if not full.is_file():
                    violations.append(Violation(
                        rel_proj, 0, 'IOS-PROJECT',
                        f"Target '{tname}' {setting_key} points to missing file 'ios-app/{val}'.",
                    ))

        tswift = resolve_target_swift_files(ios_app_dir, tcfg)
        target_swift_map[tname] = tswift
        all_target_swift |= tswift

        plist_rel = tcfg.settings.get('INFOPLIST_FILE')
        if plist_rel:
            plist_path = ios_app_dir / plist_rel
            if plist_path.is_file():
                rel_plist = plist_path.relative_to(repo_root).as_posix()
                try:
                    with plist_path.open('rb') as fp:
                        plist_data = plistlib.load(fp)
                except Exception as exc:
                    violations.append(Violation(
                        rel_plist, 1, 'IOS-RESOURCES',
                        f"Failed to parse Info.plist: {exc}",
                    ))
                    plist_data = {}

                ui_fonts = plist_data.get('UIAppFonts', [])
                if isinstance(ui_fonts, list):
                    for font_name in ui_fonts:
                        if font_name not in disk_fonts:
                            violations.append(Violation(
                                rel_plist, 0, 'IOS-RESOURCES',
                                f"UIAppFonts lists '{font_name}' which does not exist in Resources/Fonts/.",
                            ))
                    if tname == 'VidaAcademica':
                        declared_set = set(ui_fonts)
                        for disk_font in sorted(disk_fonts):
                            if disk_font not in declared_set:
                                violations.append(Violation(
                                    rel_plist, 0, 'IOS-RESOURCES',
                                    f"Font '{disk_font}' in Resources/Fonts/ is not registered in UIAppFonts.",
                                ))

    for full_path, sf in sanitized_by_path.items():
        if full_path not in all_target_swift:
            violations.append(Violation(
                sf.rel_path, 1, 'IOS-PROJECT',
                "Swift file is not included in any target in ios-app/project.yml.",
            ))

    xcassets_dir = ios_app_dir / 'CampusUFOP' / 'Resources' / 'Assets.xcassets'
    if xcassets_dir.is_dir():
        for cjson in sorted(xcassets_dir.rglob('Contents.json')):
            rel_cjson = cjson.relative_to(repo_root).as_posix()
            try:
                data = json.loads(cjson.read_text(encoding='utf-8'))
            except Exception as exc:
                violations.append(Violation(rel_cjson, 1, 'IOS-ASSETS', f"Invalid JSON: {exc}"))
                continue

            for key in ('images', 'data'):
                entries = data.get(key)
                if not isinstance(entries, list):
                    continue
                for entry in entries:
                    if not isinstance(entry, dict):
                        continue
                    fname = entry.get('filename')
                    if fname:
                        asset_file = cjson.parent / fname
                        if not asset_file.is_file():
                            violations.append(Violation(
                                rel_cjson, 0, 'IOS-ASSETS',
                                f"Asset catalog references missing file '{fname}'.",
                            ))
                        elif asset_file.stat().st_size == 0:
                            violations.append(Violation(
                                rel_cjson, 0, 'IOS-ASSETS',
                                f"Asset catalog file '{fname}' is empty (0 bytes).",
                            ))

        app_target = targets.get('VidaAcademica')
        if app_target:
            icon_name = app_target.settings.get('ASSETCATALOG_COMPILER_APPICON_NAME')
            if icon_name:
                icon_json = xcassets_dir / f'{icon_name}.appiconset' / 'Contents.json'
                if not icon_json.is_file():
                    violations.append(Violation(
                        rel_proj, 0, 'IOS-ASSETS',
                        f"Missing AppIcon catalog '{icon_name}.appiconset/Contents.json'.",
                    ))
            accent_name = app_target.settings.get('ASSETCATALOG_COMPILER_GLOBAL_ACCENT_COLOR_NAME')
            if accent_name:
                accent_json = xcassets_dir / f'{accent_name}.colorset' / 'Contents.json'
                if not accent_json.is_file():
                    violations.append(Violation(
                        rel_proj, 0, 'IOS-ASSETS',
                        f"Missing AccentColor catalog '{accent_name}.colorset/Contents.json'.",
                    ))

    widget_files = target_swift_map.get('VidaAcademicaWidgetExtension', set())
    if widget_files:
        widget_rels = {
            sanitized_by_path[p].rel_path for p in widget_files if p in sanitized_by_path
        }

        widget_declared_types: Set[str] = set()
        app_only_types: Set[str] = set()
        for td in index.type_decls:
            if td.is_extension or td.parent is not None:
                continue
            if td.file_rel in widget_rels:
                widget_declared_types.add(td.name)

        for td in index.type_decls:
            if td.is_extension or td.parent is not None:
                continue
            if td.file_rel not in widget_rels and td.name not in widget_declared_types and td.name not in STDLIB_AND_SDK_TYPES:
                app_only_types.add(td.name)

        for wpath in sorted(widget_files):
            sf = sanitized_by_path.get(wpath)
            if sf is None:
                continue
            code = sf.code

            for m in _UIAPP_SHARED_RE.finditer(code):
                violations.append(Violation(
                    sf.rel_path, sf.line_of(m.start()), 'WIDGET-ISOLATION',
                    "'UIApplication.shared' is unavailable in VidaAcademicaWidgetExtension (APPLICATION_EXTENSION_API_ONLY).",
                ))

            if app_only_types:
                for m in _UPPER_IDENT_RE.finditer(code):
                    tname = m.group(1)
                    if tname not in app_only_types:
                        continue
                    after = code[m.end():m.end() + 8].lstrip(' \t')
                    if after.startswith(':') and not after.startswith('::'):
                        prev_tok, _ = _prev_token_before(code, m.start())
                        if prev_tok in ('(', ','):
                            continue
                    violations.append(Violation(
                        sf.rel_path, sf.line_of(m.start()), 'WIDGET-ISOLATION',
                        f"Widget target references main-app-only type '{tname}' which is not compiled into VidaAcademicaWidgetExtension.",
                    ))


# ---------------------------------------------------------------------------
# Rule 6: Duplicate extension init + CampusMapFfiMappers <-> CampusCoreFFI parity
# ---------------------------------------------------------------------------

def _sig_key(sig: FuncSig) -> Tuple[Tuple[Optional[str], str], ...]:
    return tuple((p.label, p.norm_type) for p in sig.params)


def check_rule6_duplicate_inits(
    index: SwiftSymbolIndex,
    violations: List[Violation],
) -> None:
    for tname, ext_inits in index.extension_inits.items():
        synth_list = index.synthesized_inits.get(tname, [])
        prim_list = index.primary_explicit_inits.get(tname, [])
        synth_keys = {_sig_key(s): s for s in synth_list}
        prim_keys = {_sig_key(s): s for s in prim_list}

        for ei in ext_inits:
            ekey = _sig_key(ei)
            if ekey in synth_keys:
                s = synth_keys[ekey]
                violations.append(Violation(
                    rel_path=ei.file_rel,
                    line=ei.line,
                    rule='DUPLICATE-INIT',
                    message=(
                        f"Extension 'init' on struct '{tname}' duplicates its synthesized memberwise initializer "
                        f"(declared at {s.file_rel}:{s.line}); causes invalid redeclaration in Xcode 26."
                    ),
                ))
            elif ekey in prim_keys:
                p = prim_keys[ekey]
                violations.append(Violation(
                    rel_path=ei.file_rel,
                    line=ei.line,
                    rule='DUPLICATE-INIT',
                    message=(
                        f"Extension 'init' on '{tname}' duplicates an explicit initializer "
                        f"already declared at {p.file_rel}:{p.line}."
                    ),
                ))


_GEN_DECL_RE = re.compile(r'(?m)^public[ \t]+(enum|struct)[ \t]+([A-Za-z_][A-Za-z0-9_]*)\b[^{]*\{')
_GEN_ENUM_CASE_RE = re.compile(r'(?m)^[ \t]*case[ \t]+([A-Za-z_][A-Za-z0-9_]*)[ \t]*(\([^)]*\))?')
_GEN_STRUCT_FIELD_RE = re.compile(r'(?m)^[ \t]*(?:(?:public|internal)[ \t]+)?(?:let|var)[ \t]+([A-Za-z_][A-Za-z0-9_]*)[ \t]*:')


def _parse_generated_ffi_types(ffi_path: Path) -> Tuple[Dict[str, Dict[str, int]], Dict[str, Set[str]]]:
    """Lightweight runtime parser for CoreFFI/Generated/CampusCoreFFI.swift."""
    raw = ffi_path.read_text(encoding='utf-8', errors='replace')
    enums: Dict[str, Dict[str, int]] = {}
    structs: Dict[str, Set[str]] = {}

    for m in _GEN_DECL_RE.finditer(raw):
        kind = m.group(1)
        name = m.group(2)
        if name.startswith('FfiConverter'):
            continue
        brace_open = m.end() - 1
        brace_close = find_matching_delim(raw, brace_open, '{', '}')
        if brace_close == -1:
            continue
        body = raw[brace_open + 1:brace_close]

        if kind == 'enum':
            cases: Dict[str, int] = {}
            for cm in _GEN_ENUM_CASE_RE.finditer(body):
                cname = cm.group(1)
                assoc = cm.group(2)
                if assoc:
                    inner = assoc[1:-1].strip()
                    assoc_count = len(split_top_level(inner, ',', respect_angles=True)) if inner else 0
                else:
                    assoc_count = 0
                cases[cname] = assoc_count
            enums[name] = cases
        elif kind == 'struct':
            fields: Set[str] = set()
            for fm in _GEN_STRUCT_FIELD_RE.finditer(body):
                fields.add(fm.group(1))
            structs[name] = fields

    return enums, structs


def check_rule6_ffi_mapper_parity(
    repo_root: Path,
    ios_app_dir: Path,
    sanitized_by_path: Dict[Path, SanitizedFile],
    violations: List[Violation],
) -> None:
    mappers_path = (ios_app_dir / 'CampusUFOP' / 'Core' / 'Map' / 'CampusMapFfiMappers.swift').resolve()
    ffi_path = (ios_app_dir / 'CampusUFOP' / 'CoreFFI' / 'Generated' / 'CampusCoreFFI.swift').resolve()

    if not mappers_path.is_file() or not ffi_path.is_file():
        return

    sf = sanitized_by_path.get(mappers_path)
    if sf is None:
        sf = sanitize_swift(mappers_path, mappers_path.relative_to(repo_root).as_posix())

    gen_enums, gen_structs = _parse_generated_ffi_types(ffi_path)
    code = sf.code

    ext_re = re.compile(r'\bextension[ \t]+CampusCoreFFI\.([A-Za-z_][A-Za-z0-9_]*)[ \t]*\{')
    for m in ext_re.finditer(code):
        tname = m.group(1)
        brace_open = m.end() - 1
        brace_close = find_matching_delim(code, brace_open, '{', '}')
        if brace_close == -1:
            continue
        body = code[brace_open + 1:brace_close]
        body_abs_start = brace_open + 1

        if tname in gen_enums:
            expected_cases = gen_enums[tname]
            sw = re.search(r'\bswitch[ \t]+self[ \t]*\{', body)
            if sw:
                sw_open = body_abs_start + sw.end() - 1
                sw_close = find_matching_delim(code, sw_open, '{', '}')
                if sw_close != -1:
                    sw_body = code[sw_open + 1:sw_close]
                    has_default = bool(re.search(r'\bdefault[ \t]*:', sw_body))
                    handled_cases: Set[str] = set()
                    for cm in re.finditer(r'\bcase[ \t]+\.([A-Za-z_][A-Za-z0-9_]*)[ \t]*(\([^)]*\))?[ \t]*:', sw_body):
                        cname = cm.group(1)
                        assoc_grp = cm.group(2)
                        abs_pos = sw_open + 1 + cm.start(1)
                        handled_cases.add(cname)
                        if cname not in expected_cases:
                            violations.append(Violation(
                                sf.rel_path, sf.line_of(abs_pos), 'FFI-PARITY',
                                f"Mapper handles unknown case '.{cname}' not present in generated 'CampusCoreFFI.{tname}'.",
                            ))
                        else:
                            exp_arity = expected_cases[cname]
                            if assoc_grp:
                                inner = assoc_grp[1:-1].strip()
                                got_arity = len(split_top_level(inner, ',', respect_angles=False)) if inner else 0
                            else:
                                got_arity = 0
                            if got_arity != exp_arity:
                                violations.append(Violation(
                                    sf.rel_path, sf.line_of(abs_pos), 'FFI-PARITY',
                                    f"Mapper case '.{cname}' on 'CampusCoreFFI.{tname}' binds {got_arity} associated value(s), "
                                    f"but generated enum has {exp_arity}.",
                                ))
                    if not has_default:
                        missing = sorted(set(expected_cases.keys()) - handled_cases)
                        if missing:
                            violations.append(Violation(
                                sf.rel_path, sf.line_of(m.start()), 'FFI-PARITY',
                                f"Mapper switch on 'CampusCoreFFI.{tname}' is missing generated case(s): "
                                f"{', '.join('.' + x for x in missing)}.",
                            ))

        elif tname in gen_structs:
            expected_fields = gen_structs[tname]
            fn_m = re.search(r'\bfunc[ \t]+toBridgeModel[ \t]*\([ \t]*\)[ \t]*->[ \t]*[A-Za-z_][A-Za-z0-9_]*[ \t]*\{', body)
            if fn_m:
                fn_open = body_abs_start + fn_m.end() - 1
                fn_close = find_matching_delim(code, fn_open, '{', '}')
                if fn_close != -1:
                    fn_body = code[fn_open + 1:fn_close]
                    ctor = re.search(r'\b[A-Z][A-Za-z0-9_]*[ \t]*\(', fn_body)
                    if ctor:
                        ctor_open = fn_open + 1 + ctor.end() - 1
                        call = parse_call_at(code, ctor_open)
                        if call is not None:
                            for arg in call.args:
                                expr = arg.text
                                if arg.label is not None:
                                    colon = expr.find(':')
                                    expr = expr[colon + 1:].strip() if colon != -1 else expr
                                rm = re.match(r'^(?:self\.)?([a-z][A-Za-z0-9_]*)\b', expr)
                                if rm:
                                    ref_field = rm.group(1)
                                    if ref_field in ('true', 'false', 'nil', 'self'):
                                        continue
                                    if ref_field not in expected_fields:
                                        violations.append(Violation(
                                            sf.rel_path, sf.line_of(arg.offset), 'FFI-PARITY',
                                            f"Mapper accesses field '{ref_field}' not found in generated struct 'CampusCoreFFI.{tname}'.",
                                        ))
        else:
            violations.append(Violation(
                sf.rel_path, sf.line_of(m.start()), 'FFI-PARITY',
                f"Extension targets unknown FFI type 'CampusCoreFFI.{tname}' not found in CoreFFI/Generated/CampusCoreFFI.swift.",
            ))

    rev_re = re.compile(r'\bfunc[ \t]+toFfi[ \t]*\([ \t]*\)[ \t]*->[ \t]*CampusCoreFFI\.([A-Za-z_][A-Za-z0-9_]*)[ \t]*\{')
    for m in rev_re.finditer(code):
        tname = m.group(1)
        brace_open = m.end() - 1
        brace_close = find_matching_delim(code, brace_open, '{', '}')
        if brace_close == -1:
            continue
        if tname not in gen_enums:
            violations.append(Violation(
                sf.rel_path, sf.line_of(m.start()), 'FFI-PARITY',
                f"'toFfi()' returns unknown enum 'CampusCoreFFI.{tname}'.",
            ))
            continue
        expected_cases = gen_enums[tname]
        fn_body = code[brace_open + 1:brace_close]
        for rm in re.finditer(r'\breturn[ \t]+\.([A-Za-z_][A-Za-z0-9_]*)', fn_body):
            cname = rm.group(1)
            abs_pos = brace_open + 1 + rm.start(1)
            if cname not in expected_cases:
                violations.append(Violation(
                    sf.rel_path, sf.line_of(abs_pos), 'FFI-PARITY',
                    f"'toFfi()' returns unknown case '.{cname}' for 'CampusCoreFFI.{tname}'.",
                ))


# ---------------------------------------------------------------------------
# Entry point
# ---------------------------------------------------------------------------

def discover_swift_files(ios_root: Path) -> List[Path]:
    files: List[Path] = []
    for p in ios_root.rglob('*.swift'):
        norm = p.as_posix()
        if '/CoreFFI/Generated/' in norm:
            continue
        files.append(p.resolve())
    files.sort()
    return files


def run_checks(repo_root: Path, verbose: bool = False) -> Tuple[List[Violation], int, float]:
    t0 = time.perf_counter()
    ios_app_dir = repo_root / 'ios-app'
    ios_root = ios_app_dir / 'CampusUFOP'

    if not ios_root.is_dir():
        ios_root = repo_root

    swift_paths = discover_swift_files(ios_root)
    if not swift_paths:
        return [Violation(repo_root.as_posix(), 0, 'CONFIG', f"No Swift files found under {ios_root}")], 0, 0.0

    resolved_root = repo_root.resolve()
    sanitized_files: List[SanitizedFile] = []
    sanitized_by_path: Dict[Path, SanitizedFile] = {}
    for p in swift_paths:
        try:
            rel = p.relative_to(resolved_root).as_posix()
        except ValueError:
            rel = p.name
        sf = sanitize_swift(p, rel)
        sanitized_files.append(sf)
        sanitized_by_path[p] = sf

    index = SwiftSymbolIndex(sanitized_files)
    violations: List[Violation] = []

    check_rule1_kotlin_named_args(sanitized_files, violations)
    check_rule2_any_optional_none(sanitized_files, violations)
    check_rule3_symbols(sanitized_files, index, violations)
    check_rule4_optional_chaining(sanitized_files, index, violations)
    if ios_app_dir.is_dir():
        check_rule5_project_resources_widget(resolved_root, ios_app_dir.resolve(), sanitized_by_path, index, violations)
    check_rule6_duplicate_inits(index, violations)
    if ios_app_dir.is_dir():
        check_rule6_ffi_mapper_parity(resolved_root, ios_app_dir.resolve(), sanitized_by_path, violations)

    unique: Dict[Tuple[str, int, str, str], Violation] = {}
    for v in violations:
        unique[(v.rel_path, v.line, v.rule, v.message)] = v
    sorted_violations = sorted(unique.values(), key=lambda v: (v.rel_path, v.line, v.rule, v.message))

    elapsed_ms = (time.perf_counter() - t0) * 1000.0
    if verbose:
        print(
            f"[INFO] Indexed {len(sanitized_files)} Swift files, {len(index.primary_types)} primary types, "
            f"{len(index.view_modifiers)} View modifiers, {len(index.prop_optional_in)} optional prop names "
            f"in {elapsed_ms:.1f} ms."
        )
    return sorted_violations, len(sanitized_files), elapsed_ms


def main(argv: Optional[Sequence[str]] = None) -> int:
    parser = argparse.ArgumentParser(
        description='Static shift-left validator for iOS Swift symbols, resources, and widget isolation.'
    )
    parser.add_argument(
        '--root',
        type=Path,
        default=Path(__file__).resolve().parent.parent,
        help='Repository root directory (default: parent of scripts/).',
    )
    parser.add_argument(
        '-v', '--verbose',
        action='store_true',
        help='Print symbol indexing telemetry.',
    )
    args = parser.parse_args(argv)

    violations, file_count, elapsed_ms = run_checks(args.root, verbose=args.verbose)
    if violations:
        for v in violations:
            print(v.format())
        print(
            f"[FAIL] Swift symbol/shift-left check found {len(violations)} violation(s) "
            f"across {file_count} file(s) in {elapsed_ms:.1f} ms."
        )
        return 1

    print(
        f"[PASS] Swift symbol/shift-left check passed with 0 violations "
        f"({file_count} Swift files checked in {elapsed_ms:.1f} ms)."
    )
    return 0


if __name__ == '__main__':
    sys.exit(main())
