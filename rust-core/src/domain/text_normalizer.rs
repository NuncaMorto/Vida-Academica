//! Normalizador de texto acadêmico PT-BR UFOP (títulos de disciplinas, docentes, avaliações,
//! siglas de departamentos e fallback de códigos de disciplina).
//!
//! Mantém paridade comportamental exata com `CampusPortugueseTextNormalizer.kt`.

use std::collections::{HashMap, HashSet};
use std::sync::OnceLock;

use regex_lite::Regex;
use unicode_normalization::UnicodeNormalization;
use unicode_normalization::char::is_combining_mark;

const LOWERCASE_PARTICLES: &[&str] = &[
    "de", "da", "do", "das", "dos", "e", "em", "na", "no", "nas", "nos", "para", "por", "com",
    "sem", "sob", "a", "o", "as", "os", "ao", "aos", "ou",
];

const ROMAN_NUMERALS: &[&str] = &[
    "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X", "XI", "XII",
];

const PRESERVED_ACRONYMS: &[&str] = &[
    "UFOP", "ICEB", "ICEA", "ICHS", "ICSA", "EMED", "EFAR", "EDTM", "ENUT", "CEDUFOP", "CEAD",
    "MEC", "SISU", "ENADE", "TCC", "CLP", "PLC", "CAD", "CAM", "CAE", "CNC", "IHM", "PID", "FPGA",
    "VHDL", "DSP", "IOT", "BD", "POO", "UML", "ERP", "SIG", "BIM", "EDO", "EDP", "PIBIC", "EAD",
    "PDF", "API", "SQL", "ULA", "ALU", "CPU", "GPU", "RAM", "SGA", "DEABI", "DEACL", "DEALI",
    "DEAMB", "DEARQ", "DEART", "DEBIO", "DECAD", "DECAT", "DECBI", "DECEA", "DECGP", "DECIV",
    "DECOM", "DECPA", "DECSI", "DECSO", "DEDIR", "DEECO", "DEEDU", "DEEFD", "DEELT", "DEEMA",
    "DEENP", "DEEST", "DEETE", "DEFAR", "DEFIL", "DEFIS", "DEGEO", "DEGEP", "DEHIS", "DEISH",
    "DEJOR", "DELET", "DEMAT", "DEMEC", "DEMET", "DEMIN", "DEMSC", "DEMUL", "DEMUS", "DENCS",
    "DEPRO", "DEQUI", "DESSO", "DETUR", "DEURB",
];

const AMBIGUOUS_ACRONYMS: &[&str] = &[
    "IA", "TI", "SI", "AI", "ES", "LP", "SD", "IC", "DOU", "SO", "SUB", "PET",
];

const NON_COURSE_CODE_PREFIXES: &[&str] = &[
    "CEP", "CPF", "CNPJ", "UFOP", "ICEB", "ICEA", "ICHS", "ICSA", "MEC", "SISU", "ENEM", "SALA",
    "BLOC", "BLOCO", "LAB",
];

const ABBREVIATION_TITLES: &[&str] = &["dr", "dra", "me", "ma", "prof", "eng", "sr", "sra"];

const PORTUGUESE_WORD_MAP_ENTRIES: &[(&str, &str)] = &[
    ("academica", "acadêmica"),
    ("academicas", "acadêmicas"),
    ("academico", "acadêmico"),
    ("academicos", "acadêmicos"),
    ("acao", "ação"),
    ("acoes", "ações"),
    ("acustica", "acústica"),
    ("acustico", "acústico"),
    ("administracao", "administração"),
    ("administracoes", "administrações"),
    ("administrativa", "administrativa"),
    ("administrativas", "administrativas"),
    ("aerodinamica", "aerodinâmica"),
    ("aerodinamico", "aerodinâmico"),
    ("algebra", "álgebra"),
    ("algebrica", "algébrica"),
    ("algebrico", "algébrico"),
    ("analise", "análise"),
    ("analises", "análises"),
    ("analitica", "analítica"),
    ("analiticas", "analíticas"),
    ("analitico", "analítico"),
    ("analiticos", "analíticos"),
    ("analogica", "analógica"),
    ("analogicas", "analógicas"),
    ("analogico", "analógico"),
    ("analogicos", "analógicos"),
    ("aplicacao", "aplicação"),
    ("aplicacoes", "aplicações"),
    ("apresentacao", "apresentação"),
    ("aquisicao", "aquisição"),
    ("arquitetura", "arquitetura"),
    ("astrofisica", "astrofísica"),
    ("astronomia", "astronomia"),
    ("automacao", "automação"),
    ("automatos", "autômatos"),
    ("avancada", "avançada"),
    ("avancadas", "avançadas"),
    ("avancado", "avançado"),
    ("avancados", "avançados"),
    ("avaliacao", "avaliação"),
    ("avaliacoes", "avaliações"),
    ("basica", "básica"),
    ("basicas", "básicas"),
    ("basico", "básico"),
    ("basicos", "básicos"),
    ("biologica", "biológica"),
    ("biologicas", "biológicas"),
    ("biologico", "biológico"),
    ("biologicos", "biológicos"),
    ("bioquimica", "bioquímica"),
    ("botanica", "botânica"),
    ("calculo", "cálculo"),
    ("calculos", "cálculos"),
    ("caracterizacao", "caracterização"),
    ("cenicas", "cênicas"),
    ("ceramica", "cerâmica"),
    ("ciencia", "ciência"),
    ("ciencias", "ciências"),
    ("cientifica", "científica"),
    ("cientifico", "científico"),
    ("cinematica", "cinemática"),
    ("cinetica", "cinética"),
    ("cirurgica", "cirúrgica"),
    ("cirurgicas", "cirúrgicas"),
    ("cirurgico", "cirúrgico"),
    ("cirurgicos", "cirúrgicos"),
    ("classica", "clássica"),
    ("classico", "clássico"),
    ("clinica", "clínica"),
    ("clinicas", "clínicas"),
    ("clinico", "clínico"),
    ("clinicos", "clínicos"),
    ("codigo", "código"),
    ("codigos", "códigos"),
    ("combinatoria", "combinatória"),
    ("combinatorio", "combinatório"),
    ("computacao", "computação"),
    ("computacional", "computacional"),
    ("comunicacao", "comunicação"),
    ("comunicacoes", "comunicações"),
    ("conclusao", "conclusão"),
    ("conducao", "condução"),
    ("conservacao", "conservação"),
    ("construcao", "construção"),
    ("construcoes", "construções"),
    ("contemporanea", "contemporânea"),
    ("contemporaneo", "contemporâneo"),
    ("conversao", "conversão"),
    ("criptografia", "criptografia"),
    ("curriculo", "currículo"),
    ("danca", "dança"),
    ("didatica", "didática"),
    ("diferenciais", "diferenciais"),
    ("dimensao", "dimensão"),
    ("dinamica", "dinâmica"),
    ("dinamicas", "dinâmicas"),
    ("dinamico", "dinâmico"),
    ("dinamicos", "dinâmicos"),
    ("dispositivos", "dispositivos"),
    ("dispositvos", "dispositivos"),
    ("distribuicao", "distribuição"),
    ("distribuida", "distribuída"),
    ("distribuido", "distribuído"),
    ("ecologia", "ecologia"),
    ("economica", "econômica"),
    ("economicas", "econômicas"),
    ("economico", "econômico"),
    ("economicos", "econômicos"),
    ("edificacoes", "edificações"),
    ("educacao", "educação"),
    ("eletrica", "elétrica"),
    ("eletricas", "elétricas"),
    ("eletrico", "elétrico"),
    ("eletricos", "elétricos"),
    ("eletrodinamica", "eletrodinâmica"),
    ("eletromagnetica", "eletromagnética"),
    ("eletromagnetico", "eletromagnético"),
    ("eletromagnetismo", "eletromagnetismo"),
    ("eletronica", "eletrônica"),
    ("eletronicas", "eletrônicas"),
    ("eletronico", "eletrônico"),
    ("eletronicos", "eletrônicos"),
    ("eletroquimica", "eletroquímica"),
    ("emergencia", "emergência"),
    ("equacao", "equação"),
    ("equacoes", "equações"),
    ("equilibrio", "equilíbrio"),
    ("espaco", "espaço"),
    ("espacos", "espaços"),
    ("estatistica", "estatística"),
    ("estatisticas", "estatísticas"),
    ("estatistico", "estatístico"),
    ("estatisticos", "estatísticos"),
    ("estatica", "estática"),
    ("estatico", "estático"),
    ("estagio", "estágio"),
    ("etica", "ética"),
    ("evolucao", "evolução"),
    ("extensao", "extensão"),
    ("extracao", "extração"),
    ("familia", "família"),
    ("farmaceutica", "farmacêutica"),
    ("farmaceuticas", "farmacêuticas"),
    ("farmaceutico", "farmacêutico"),
    ("farmacia", "farmácia"),
    ("fenomenos", "fenômenos"),
    ("filosofia", "filosofia"),
    ("fisica", "física"),
    ("fisicas", "físicas"),
    ("fisico", "físico"),
    ("fisicos", "físicos"),
    ("frances", "francês"),
    ("funcao", "função"),
    ("funcoes", "funções"),
    ("fundicao", "fundição"),
    ("genetica", "genética"),
    ("geofisica", "geofísica"),
    ("geologica", "geológica"),
    ("geologico", "geológico"),
    ("geoquimica", "geoquímica"),
    ("gestao", "gestão"),
    ("ginastica", "ginástica"),
    ("grafica", "gráfica"),
    ("graficas", "gráficas"),
    ("grafico", "gráfico"),
    ("graficos", "gráficos"),
    ("hidraulica", "hidráulica"),
    ("hidraulico", "hidráulico"),
    ("hidrodinamica", "hidrodinâmica"),
    ("historia", "história"),
    ("historica", "histórica"),
    ("historicas", "históricas"),
    ("historico", "histórico"),
    ("historicos", "históricos"),
    ("indigenas", "indígenas"),
    ("informacao", "informação"),
    ("informatica", "informática"),
    ("ingles", "inglês"),
    ("inglesa", "inglesa"),
    ("iniciacao", "iniciação"),
    ("inovacao", "inovação"),
    ("inorganica", "inorgânica"),
    ("instalacao", "instalação"),
    ("instalacoes", "instalações"),
    ("instrumentacao", "instrumentação"),
    ("integracao", "integração"),
    ("inteligencia", "inteligência"),
    ("introducao", "introdução"),
    ("juridica", "jurídica"),
    ("juridicas", "jurídicas"),
    ("juridico", "jurídico"),
    ("juridicos", "jurídicos"),
    ("laboratorio", "laboratório"),
    ("laboratorios", "laboratórios"),
    ("legislacao", "legislação"),
    ("linguistica", "linguística"),
    ("logica", "lógica"),
    ("logicas", "lógicas"),
    ("logico", "lógico"),
    ("logicos", "lógicos"),
    ("manutencao", "manutenção"),
    ("maquinas", "máquinas"),
    ("matematica", "matemática"),
    ("matematicas", "matemáticas"),
    ("matematico", "matemático"),
    ("matematicos", "matemáticos"),
    ("mecanica", "mecânica"),
    ("mecanicas", "mecânicas"),
    ("mecanico", "mecânico"),
    ("mecanicos", "mecânicos"),
    ("media", "média"),
    ("medica", "médica"),
    ("medicas", "médicas"),
    ("medicao", "medição"),
    ("medico", "médico"),
    ("medicos", "médicos"),
    ("medio", "médio"),
    ("memoria", "memória"),
    ("metalurgica", "metalúrgica"),
    ("metalurgicas", "metalúrgicas"),
    ("metalurgico", "metalúrgico"),
    ("metalurgicos", "metalúrgicos"),
    ("metodologia", "metodologia"),
    ("mineracao", "mineração"),
    ("modulacao", "modulação"),
    ("musica", "música"),
    ("natacao", "natação"),
    ("numerica", "numérica"),
    ("numericas", "numéricas"),
    ("numerico", "numérico"),
    ("numericos", "numéricos"),
    ("nutricao", "nutrição"),
    ("obstetricia", "obstetrícia"),
    ("operacao", "operação"),
    ("operacoes", "operações"),
    ("optica", "óptica"),
    ("ordinaria", "ordinária"),
    ("ordinarias", "ordinárias"),
    ("ordinario", "ordinário"),
    ("ordinarios", "ordinários"),
    ("organica", "orgânica"),
    ("organico", "orgânico"),
    ("organizacao", "organização"),
    ("orientacao", "orientação"),
    ("oscilacao", "oscilação"),
    ("oscilacoes", "oscilações"),
    ("otica", "ótica"),
    ("otimizacao", "otimização"),
    ("padrao", "padrão"),
    ("padroes", "padrões"),
    ("patrimonio", "patrimônio"),
    ("pavimentacao", "pavimentação"),
    ("pediatrica", "pediátrica"),
    ("pediatricas", "pediátricas"),
    ("pediatrico", "pediátrico"),
    ("pediatricos", "pediátricos"),
    ("pneumatica", "pneumática"),
    ("politica", "política"),
    ("politicas", "políticas"),
    ("portugues", "português"),
    ("portuguesa", "portuguesa"),
    ("potencia", "potência"),
    ("pratica", "prática"),
    ("praticas", "práticas"),
    ("pratico", "prático"),
    ("praticos", "práticos"),
    ("pre", "pré"),
    ("probabilidade", "probabilidade"),
    ("producao", "produção"),
    ("programacao", "programação"),
    ("protecao", "proteção"),
    ("publica", "pública"),
    ("publicas", "públicas"),
    ("publico", "público"),
    ("publicos", "públicos"),
    ("quantica", "quântica"),
    ("quantico", "quântico"),
    ("quimica", "química"),
    ("quimicas", "químicas"),
    ("quimico", "químico"),
    ("quimicos", "químicos"),
    ("reacao", "reação"),
    ("reacoes", "reações"),
    ("redacao", "redação"),
    ("regulacao", "regulação"),
    ("relacao", "relação"),
    ("relacoes", "relações"),
    ("relatorio", "relatório"),
    ("relatorios", "relatórios"),
    ("representacao", "representação"),
    ("resistencia", "resistência"),
    ("revisao", "revisão"),
    ("robotica", "robótica"),
    ("saude", "saúde"),
    ("seguranca", "segurança"),
    ("seminario", "seminário"),
    ("seminarios", "seminários"),
    ("serie", "série"),
    ("series", "séries"),
    ("servico", "serviço"),
    ("servicos", "serviços"),
    ("simulacao", "simulação"),
    ("sistemas", "sistemas"),
    ("solucao", "solução"),
    ("solucoes", "soluções"),
    ("tecnica", "técnica"),
    ("tecnicas", "técnicas"),
    ("tecnico", "técnico"),
    ("tecnicos", "técnicos"),
    ("tecnologia", "tecnologia"),
    ("tecnologica", "tecnológica"),
    ("tecnologico", "tecnológico"),
    ("telecomunicacoes", "telecomunicações"),
    ("teorica", "teórica"),
    ("teoricas", "teóricas"),
    ("teorico", "teórico"),
    ("teoricos", "teóricos"),
    ("termodinamica", "termodinâmica"),
    ("termodinamico", "termodinâmico"),
    ("termoquimica", "termoquímica"),
    ("topicos", "tópicos"),
    ("transmissao", "transmissão"),
    ("urgencia", "urgência"),
    ("variavel", "variável"),
    ("variaveis", "variáveis"),
    // Docentes e nomes comuns em documentos da UFOP
    ("andre", "andré"),
    ("antonio", "antônio"),
    ("araujo", "araújo"),
    ("assuncao", "assunção"),
    ("barbara", "bárbara"),
    ("cesar", "césar"),
    ("claudio", "cláudio"),
    ("conceicao", "conceição"),
    ("correa", "corrêa"),
    ("fabio", "fábio"),
    ("fabiola", "fabíola"),
    ("flavio", "flávio"),
    ("glicia", "glícia"),
    ("goncalves", "gonçalves"),
    ("ines", "inês"),
    ("jessica", "jéssica"),
    ("joao", "joão"),
    ("jose", "josé"),
    ("leticia", "letícia"),
    ("lucio", "lúcio"),
    ("marcio", "márcio"),
    ("mario", "mário"),
    ("mendonca", "mendonça"),
    ("monica", "mônica"),
    ("patricia", "patrícia"),
    ("rogerio", "rogério"),
    ("savio", "sávio"),
    ("sergio", "sérgio"),
    ("veronica", "verônica"),
    ("vinicius", "vinícius"),
    ("vitor", "vítor"),
];

fn lowercase_particles_set() -> &'static HashSet<&'static str> {
    static SET: OnceLock<HashSet<&'static str>> = OnceLock::new();
    SET.get_or_init(|| LOWERCASE_PARTICLES.iter().copied().collect())
}

fn roman_numerals_set() -> &'static HashSet<&'static str> {
    static SET: OnceLock<HashSet<&'static str>> = OnceLock::new();
    SET.get_or_init(|| ROMAN_NUMERALS.iter().copied().collect())
}

fn preserved_acronyms_set() -> &'static HashSet<&'static str> {
    static SET: OnceLock<HashSet<&'static str>> = OnceLock::new();
    SET.get_or_init(|| PRESERVED_ACRONYMS.iter().copied().collect())
}

fn ambiguous_acronyms_set() -> &'static HashSet<&'static str> {
    static SET: OnceLock<HashSet<&'static str>> = OnceLock::new();
    SET.get_or_init(|| AMBIGUOUS_ACRONYMS.iter().copied().collect())
}

fn is_all_caps_text(value: &str) -> bool {
    let mut has_alpha = false;
    for c in value.chars() {
        if c.is_alphabetic() {
            has_alpha = true;
            if c.is_lowercase() {
                return false;
            }
        }
    }
    has_alpha
}

fn is_excluded_non_course_code(code: &str) -> bool {
    let prefix: String = code
        .trim()
        .to_uppercase()
        .chars()
        .take_while(|c| c.is_ascii_alphabetic())
        .collect();
    NON_COURSE_CODE_PREFIXES.contains(&prefix.as_str())
}

fn abbreviation_titles_set() -> &'static HashSet<&'static str> {
    static SET: OnceLock<HashSet<&'static str>> = OnceLock::new();
    SET.get_or_init(|| ABBREVIATION_TITLES.iter().copied().collect())
}

fn portuguese_word_map() -> &'static HashMap<&'static str, &'static str> {
    static MAP: OnceLock<HashMap<&'static str, &'static str>> = OnceLock::new();
    MAP.get_or_init(|| PORTUGUESE_WORD_MAP_ENTRIES.iter().copied().collect())
}

fn course_code_token_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"^[A-Z]{2,4}\d{3,4}[A-Z]?$").expect("valid regex"))
}

fn leading_ufop_code_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| {
        Regex::new(r"(?i)^([A-Z]{2,4}\d{3,4}[A-Z]?)\s*[-–—·:|]\s*(.+)$").expect("valid regex")
    })
}

fn assessment_code_token_regex() -> &'static Regex {
    static RE: OnceLock<Regex> = OnceLock::new();
    RE.get_or_init(|| Regex::new(r"^[A-Z]{1,5}\d{1,4}[A-Z]?$").expect("valid regex"))
}

/// Remove acentos/diacríticos (decomposição NFD + remoção de marcas combinantes) e converte para minúsculas.
pub fn strip_diacritics_lower(value: &str) -> String {
    value
        .nfd()
        .filter(|c| !is_combining_mark(*c))
        .collect::<String>()
        .to_lowercase()
}

/// Normaliza texto para buscas e comparações (sem acentos, minúsculo e sem espaços nas pontas).
pub fn normalize_search_text(value: &str) -> String {
    strip_diacritics_lower(value).trim().to_string()
}

fn capitalize_first_pt(word: &str) -> String {
    let mut chars = word.chars();
    match chars.next() {
        None => String::new(),
        Some(first) => {
            let mut out = String::with_capacity(word.len() + 2);
            if first.is_lowercase() {
                for up in first.to_uppercase() {
                    out.push(up);
                }
            } else {
                out.push(first);
            }
            out.push_str(chars.as_str());
            out
        }
    }
}

fn apply_portuguese_suffix_accents(ascii_lower: &str) -> String {
    let len = ascii_lower.len();
    if len < 6 {
        return ascii_lower.to_string();
    }
    if let Some(stem) = ascii_lower.strip_suffix("acoes")
        && len >= 7
    {
        return format!("{stem}ações");
    }
    if let Some(stem) = ascii_lower.strip_suffix("acao") {
        return format!("{stem}ação");
    }
    if let Some(stem) = ascii_lower.strip_suffix("icoes")
        && len >= 7
    {
        return format!("{stem}ições");
    }
    if let Some(stem) = ascii_lower.strip_suffix("icao") {
        return format!("{stem}ição");
    }
    if let Some(stem) = ascii_lower.strip_suffix("ucoes")
        && len >= 7
    {
        return format!("{stem}uções");
    }
    if let Some(stem) = ascii_lower.strip_suffix("ucao") {
        return format!("{stem}ução");
    }
    if let Some(stem) = ascii_lower.strip_suffix("ocoes")
        && len >= 7
    {
        return format!("{stem}oções");
    }
    if let Some(stem) = ascii_lower.strip_suffix("ocao") {
        return format!("{stem}oção");
    }
    if let Some(stem) = ascii_lower.strip_suffix("ecoes")
        && len >= 7
    {
        return format!("{stem}eções");
    }
    if let Some(stem) = ascii_lower.strip_suffix("ecao") {
        return format!("{stem}eção");
    }
    if let Some(stem) = ascii_lower.strip_suffix("encoes")
        && len >= 8
    {
        return format!("{stem}enções");
    }
    if let Some(stem) = ascii_lower.strip_suffix("encao")
        && len >= 7
    {
        return format!("{stem}enção");
    }
    ascii_lower.to_string()
}

fn normalize_ufop_word_core(
    core: &str,
    is_first_token: bool,
    prev_ascii_lower: Option<&str>,
    whole_text_all_caps: bool,
) -> String {
    if core.is_empty() {
        return String::new();
    }
    if core.contains('-') {
        return core
            .split('-')
            .enumerate()
            .map(|(sub_idx, part)| {
                if part.is_empty() {
                    String::new()
                } else {
                    normalize_ufop_word_core(
                        part,
                        (is_first_token && sub_idx == 0) || sub_idx > 0,
                        None,
                        whole_text_all_caps,
                    )
                }
            })
            .collect::<Vec<_>>()
            .join("-");
    }

    let upper = core.to_uppercase();
    if roman_numerals_set().contains(upper.as_str()) {
        return upper;
    }
    if preserved_acronyms_set().contains(upper.as_str()) {
        return upper;
    }
    if ambiguous_acronyms_set().contains(upper.as_str())
        && (whole_text_all_caps || is_all_caps_text(core))
    {
        return upper;
    }
    if course_code_token_regex().is_match(&upper) || assessment_code_token_regex().is_match(&upper)
    {
        return upper;
    }

    let ascii_lower = strip_diacritics_lower(core);
    if prev_ascii_lower == Some("introducao") && ascii_lower == "as" {
        return "às".to_string();
    }

    if !is_first_token && lowercase_particles_set().contains(ascii_lower.as_str()) {
        return match core.to_lowercase().as_str() {
            "à" => "à".to_string(),
            "às" => "às".to_string(),
            _ => ascii_lower,
        };
    }

    if let Some(mapped) = portuguese_word_map().get(ascii_lower.as_str()) {
        return capitalize_first_pt(mapped);
    }

    let has_non_ascii_letter = core.chars().any(|c| c.is_alphabetic() && (c as u32) > 127);
    let is_mixed_internal_caps = core.chars().count() > 1
        && core.chars().any(|c| c.is_lowercase())
        && core.chars().skip(1).any(|c| c.is_uppercase());
    if is_mixed_internal_caps {
        return core.to_string();
    }
    if has_non_ascii_letter {
        return capitalize_first_pt(&core.to_lowercase());
    }

    let with_suffix = apply_portuguese_suffix_accents(&ascii_lower);
    capitalize_first_pt(&with_suffix)
}

fn split_token_alnum_bounds(token: &str) -> Option<(&str, &str, &str)> {
    let first = token
        .char_indices()
        .find(|(_, c)| c.is_alphanumeric())
        .map(|(i, _)| i)?;
    let (last_idx, last_ch) = token
        .char_indices()
        .rev()
        .find(|(_, c)| c.is_alphanumeric())?;
    let end = last_idx + last_ch.len_utf8();
    Some((&token[..first], &token[first..end], &token[end..]))
}

/// Normaliza textos acadêmicos da UFOP (Atestados, Históricos, nomes de cursos e disciplinas),
/// aplicando Title Case em português e restaurando acentuação, cedilhas e crases.
pub fn normalize_ufop_portuguese_text(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    let whole_text_all_caps = is_all_caps_text(trimmed);
    let mut prev_ascii_lower: Option<String> = None;
    trimmed
        .split_whitespace()
        .enumerate()
        .map(|(idx, token)| {
            if token.to_lowercase() == "prof.ª" {
                prev_ascii_lower = Some("prof".to_string());
                return "Prof.ª".to_string();
            }
            let Some((prefix, core, suffix)) = split_token_alnum_bounds(token) else {
                prev_ascii_lower = None;
                return token.to_string();
            };
            let core_ascii_lower = strip_diacritics_lower(core);
            let normalized_core = if suffix.starts_with('.')
                && abbreviation_titles_set().contains(core_ascii_lower.as_str())
            {
                capitalize_first_pt(&core_ascii_lower)
            } else {
                normalize_ufop_word_core(
                    core,
                    idx == 0,
                    prev_ascii_lower.as_deref(),
                    whole_text_all_caps,
                )
            };
            prev_ascii_lower = Some(core_ascii_lower);
            format!("{prefix}{normalized_core}{suffix}")
        })
        .collect::<Vec<_>>()
        .join(" ")
}

/// Remove prefixo redundante de código de disciplina do título (ex.: `"BCC704 - Algoritmos"` ->
/// `"Algoritmos"`), ignorando prefixos institucionais não-disciplina (`UFOP`, `ICEB`, `SALA`, etc.)
/// e exigindo `{3,4}` dígitos de forma consistente com `CampusPortugueseTextNormalizer.kt`.
pub fn strip_leading_course_code_prefix(course_name: &str, course_code: &str) -> String {
    let trimmed = course_name.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    let clean_code = course_code.trim();
    if !clean_code.is_empty() && !is_excluded_non_course_code(clean_code) {
        let lower_trimmed = trimmed.to_ascii_lowercase();
        let lower_code = clean_code.to_ascii_lowercase();
        if lower_trimmed.starts_with(&lower_code) {
            let after_code = &trimmed[clean_code.len()..];
            let after_ws = after_code.trim_start();
            if let Some(first_ch) = after_ws.chars().next()
                && matches!(first_ch, '-' | '–' | '—' | '·' | ':' | '|')
            {
                let rest = after_ws[first_ch.len_utf8()..].trim();
                if !rest.is_empty() {
                    return rest.to_string();
                }
            }
        }
    }
    if let Some(caps) = leading_ufop_code_regex().captures(trimmed) {
        let detected = caps.get(1).map(|m| m.as_str().trim()).unwrap_or("");
        let rest = caps.get(2).map(|m| m.as_str().trim()).unwrap_or("");
        if !detected.is_empty()
            && !is_excluded_non_course_code(detected)
            && !rest.is_empty()
            && (clean_code.is_empty() || detected.eq_ignore_ascii_case(clean_code))
        {
            return rest.to_string();
        }
    }
    trimmed.to_string()
}

/// Deriva um código curto de disciplina (ex.: `BCC201`, `CALCII`) a partir de código explícito,
/// notas, nome ou ID da disciplina.
pub fn derive_course_code_fallback(
    explicit_code: Option<&str>,
    notes: &str,
    course_id: &str,
    course_name: &str,
) -> String {
    if let Some(code) = explicit_code {
        let trimmed = code.trim();
        if !trimmed.is_empty() {
            return trimmed.to_uppercase();
        }
    }

    static RE_NOTES: OnceLock<Regex> = OnceLock::new();
    let re_notes =
        RE_NOTES.get_or_init(|| Regex::new(r"(?i)c[oó]digo:\s*([A-Za-z0-9]{3,10})").expect("re"));
    if let Some(caps) = re_notes.captures(notes)
        && let Some(m) = caps.get(1)
    {
        let s = m.as_str().trim();
        if !s.is_empty() {
            return s.to_uppercase();
        }
    }

    static RE_NAME: OnceLock<Regex> = OnceLock::new();
    let re_name = RE_NAME
        .get_or_init(|| Regex::new(r"(?i)^\s*([A-Za-z]{2,4}\d{3,4}[A-Za-z]?)\b").expect("re"));
    if let Some(caps) = re_name.captures(course_name)
        && let Some(m) = caps.get(1)
    {
        let s = m.as_str().trim();
        if !s.is_empty() && !is_excluded_non_course_code(s) {
            return s.to_uppercase();
        }
    }

    static RE_ID: OnceLock<Regex> = OnceLock::new();
    let re_id =
        RE_ID.get_or_init(|| Regex::new(r"(?i)^([a-z]{2,4}\d{3,4}[a-z]?)(?:_|$)").expect("re"));
    if let Some(caps) = re_id.captures(course_id.trim())
        && let Some(m) = caps.get(1)
    {
        let s = m.as_str().trim();
        if !s.is_empty() && !is_excluded_non_course_code(s) {
            return s.to_uppercase();
        }
    }

    let stripped = strip_diacritics_lower(course_name);
    let particles = lowercase_particles_set();
    let tokens: Vec<&str> = stripped
        .split(|c: char| !c.is_ascii_alphanumeric())
        .filter(|t| !t.is_empty() && !particles.contains(*t))
        .collect();

    if !tokens.is_empty() {
        let last_upper = tokens[tokens.len() - 1].to_uppercase();
        let has_trailing_numeral = tokens.len() >= 2
            && (roman_numerals_set().contains(last_upper.as_str())
                || last_upper.chars().all(|c| c.is_ascii_digit()));
        let words = if has_trailing_numeral {
            &tokens[..tokens.len() - 1]
        } else {
            &tokens[..]
        };
        let suffix = if has_trailing_numeral {
            last_upper.as_str()
        } else {
            ""
        };
        let base = if words.len() == 1 && !suffix.is_empty() {
            let take_n = 6usize.saturating_sub(suffix.len()).clamp(3, 4);
            words[0]
                .to_uppercase()
                .chars()
                .take(take_n)
                .collect::<String>()
        } else if words.len() == 1 {
            words[0].to_uppercase().chars().take(5).collect::<String>()
        } else if words.len() == 2 {
            let take_n = if !suffix.is_empty() { 4 } else { 6 };
            let mut s = String::new();
            s.extend(words[0].chars().take(3));
            s.extend(words[1].chars().take(3));
            s.to_uppercase().chars().take(take_n).collect::<String>()
        } else if words.len() >= 4 && suffix.is_empty() {
            words
                .iter()
                .filter_map(|w| w.chars().next())
                .collect::<String>()
                .to_uppercase()
                .chars()
                .take(6)
                .collect::<String>()
        } else {
            let take_n = if !suffix.is_empty() { 4 } else { 6 };
            words
                .iter()
                .flat_map(|w| w.chars().take(2))
                .collect::<String>()
                .to_uppercase()
                .chars()
                .take(take_n)
                .collect::<String>()
        };
        let combined: String = format!("{base}{suffix}").chars().take(6).collect();
        if combined.len() >= 3 {
            return combined;
        }
    }

    let fallback: String = course_id
        .to_uppercase()
        .chars()
        .filter(|c| c.is_alphanumeric())
        .take(6)
        .collect();
    if fallback.is_empty() {
        "UFOP".to_string()
    } else {
        fallback
    }
}

/// Extrai apenas a sigla do departamento antes de separadores como `·`, `-`, `–`, `—` ou `/`.
/// Exemplo: `"DECOM · Ciência da Computação"` -> `"DECOM"`.
pub fn extract_department_acronym(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    trimmed
        .split(['·', '-', '–', '—', '/'])
        .find(|part| !part.trim().is_empty())
        .map(|part| part.trim().to_string())
        .unwrap_or_else(|| trimmed.to_string())
}

/// Formata títulos de avaliações (provas, trabalhos, listas) para exibição visual amigável.
/// Converte CAIXA ALTA importada de PDFs mantendo siglas (EDO, P1, P2, TP1, TCC, BCC721),
/// algarismos romanos (I..XII) e partículas em minúsculo (de, da, do, em).
pub fn format_academic_assessment_title(raw: &str) -> String {
    let trimmed = raw.trim();
    if trimmed.is_empty() {
        return String::new();
    }
    let has_lower = trimmed
        .chars()
        .any(|c| c.is_alphabetic() && c.is_lowercase());
    let has_upper = trimmed
        .chars()
        .any(|c| c.is_alphabetic() && c.is_uppercase());
    if has_lower && has_upper {
        return trimmed
            .split_whitespace()
            .map(|token| {
                let Some((prefix, core, suffix)) = split_token_alnum_bounds(token) else {
                    return token.to_string();
                };
                let upper = core.to_uppercase();
                let fixed_core = if preserved_acronyms_set().contains(upper.as_str())
                    || (ambiguous_acronyms_set().contains(upper.as_str()) && is_all_caps_text(core))
                    || assessment_code_token_regex().is_match(&upper)
                {
                    upper
                } else {
                    core.to_string()
                };
                format!("{prefix}{fixed_core}{suffix}")
            })
            .collect::<Vec<_>>()
            .join(" ");
    }
    normalize_ufop_portuguese_text(trimmed)
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn normalize_ufop_portuguese_text_restores_accents_particles_and_roman_numerals() {
        assert_eq!("", normalize_ufop_portuguese_text("   "));
        assert_eq!("Cálculo I", normalize_ufop_portuguese_text("CALCULO I"));
        assert_eq!(
            "Programação Orientada a Objetos",
            normalize_ufop_portuguese_text("PROGRAMACAO ORIENTADA A OBJETOS")
        );
        assert_eq!(
            "Introdução às Engenharias",
            normalize_ufop_portuguese_text("INTRODUCAO AS ENGENHARIAS")
        );
        assert_eq!(
            "Ciência da Computação na UFOP",
            normalize_ufop_portuguese_text("CIENCIA DA COMPUTACAO NA UFOP")
        );
        assert_eq!(
            "Equações Diferenciais Ordinárias III",
            normalize_ufop_portuguese_text("EQUACOES DIFERENCIAIS ORDINARIAS iii")
        );
    }

    #[test]
    fn normalize_ufop_portuguese_text_preserves_acronyms_codes_hyphens_and_titles() {
        assert_eq!(
            "Laboratório de POO e IA no ICEB",
            normalize_ufop_portuguese_text("LABORATORIO DE POO E IA NO ICEB")
        );
        assert_eq!(
            "BCC201 - Estrutura de Dados II",
            normalize_ufop_portuguese_text("bcc201 - ESTRUTURA DE DADOS II")
        );
        assert_eq!(
            "Pré-Cálculo e Termodinâmica",
            normalize_ufop_portuguese_text("PRE-CALCULO E TERMODINAMICA")
        );
        assert_eq!(
            "Prof.ª Patrícia Araújo",
            normalize_ufop_portuguese_text("prof.ª PATRICIA ARAUJO")
        );
        assert_eq!(
            "Dr. João Antônio Gonçalves",
            normalize_ufop_portuguese_text("DR. JOAO ANTONIO GONCALVES")
        );
    }

    #[test]
    fn normalize_ufop_portuguese_text_applies_suffix_accents_for_unknown_words() {
        assert_eq!(
            "Especificações e Verificação de Sistemas",
            normalize_ufop_portuguese_text("ESPECIFICACOES E VERIFICACAO DE SISTEMAS")
        );
        assert_eq!(
            "Reconstruções e Manutenções",
            normalize_ufop_portuguese_text("RECONSTRUCOES E MANUTENCOES")
        );
    }

    #[test]
    fn extract_department_acronym_splits_supported_delimiters() {
        assert_eq!("", extract_department_acronym("   "));
        assert_eq!(
            "DECOM",
            extract_department_acronym("DECOM · Ciência da Computação")
        );
        assert_eq!("DEMAT", extract_department_acronym("DEMAT - Matemática"));
        assert_eq!("DECEA", extract_department_acronym("DECEA / Engenharia"));
        assert_eq!("ICEB", extract_department_acronym("ICEB — Instituto"));
    }

    #[test]
    fn format_academic_assessment_title_normalizes_all_caps_and_preserves_mixed_case() {
        assert_eq!("", format_academic_assessment_title("  "));
        assert_eq!(
            "Prova P1 de Cálculo I",
            format_academic_assessment_title("PROVA P1 DE CALCULO I")
        );
        assert_eq!(
            "Trabalho Prático TP2 de BCC201",
            format_academic_assessment_title("TRABALHO PRATICO TP2 DE BCC201")
        );
        assert_eq!(
            "Revisão de POO para P2 de BCC201",
            format_academic_assessment_title("Revisão de poo para p2 de bcc201")
        );
    }

    #[test]
    fn strip_diacritics_lower_and_derive_course_code_fallback_cover_all_strategies() {
        assert_eq!(
            "programacao avancada",
            strip_diacritics_lower("Programação Avançada")
        );
        assert_eq!(
            "BCC201",
            derive_course_code_fallback(Some("bcc201"), "", "id_1", "Estrutura de Dados")
        );
        assert_eq!(
            "MAT105",
            derive_course_code_fallback(None, "Turma 11 · Código: mat105", "id_2", "Cálculo I")
        );
        assert_eq!(
            "ECO310",
            derive_course_code_fallback(None, "", "id_3", "ECO310 Economia Política")
        );
        assert_eq!(
            "FIS202",
            derive_course_code_fallback(None, "", "fis202_2026_2", "Física II")
        );
        assert_eq!(
            "CALCII",
            derive_course_code_fallback(None, "", "custom_id", "Cálculo II")
        );
    }

    #[test]
    fn ambiguous_acronyms_are_not_corrupted_in_lowercase_or_mixed_case_pt_br() {
        assert_eq!(
            "Eu Ia para Ti e Si",
            normalize_ufop_portuguese_text("Eu ia para ti e si")
        );
        assert_eq!(
            "Dou Suporte ao Pet em Sub-Área",
            normalize_ufop_portuguese_text("Dou suporte ao pet em sub-área")
        );
        assert_eq!(
            "Projeto de IA e TI em SI",
            normalize_ufop_portuguese_text("Projeto de IA e TI em SI")
        );
        assert_eq!(
            "Laboratório de IA e TI no DECOM",
            normalize_ufop_portuguese_text("LABORATORIO DE IA E TI NO DECOM")
        );
        assert_eq!(
            "Eu ia falar sobre IA e ti",
            format_academic_assessment_title("Eu ia falar sobre IA e ti")
        );
        assert_eq!(
            "Prova SUB de IA",
            format_academic_assessment_title("PROVA SUB DE IA")
        );
    }

    #[test]
    fn strip_leading_course_code_prefix_ignores_non_course_prefixes_and_two_digit_codes() {
        assert_eq!(
            "Algoritmos",
            strip_leading_course_code_prefix("BCC704 - Algoritmos", "")
        );
        assert_eq!(
            "Algoritmos - Parte II",
            strip_leading_course_code_prefix("BCC704 - Algoritmos - Parte II", "BCC704")
        );
        assert_eq!(
            "UFOP2026: Edital de Matrícula",
            strip_leading_course_code_prefix("UFOP2026: Edital de Matrícula", "")
        );
        assert_eq!(
            "ICEB104: Auditório",
            strip_leading_course_code_prefix("ICEB104: Auditório", "")
        );
        assert_eq!(
            "SALA102 - Laboratório",
            strip_leading_course_code_prefix("SALA102 - Laboratório", "")
        );
        assert_eq!(
            "LAB003 - Robótica",
            strip_leading_course_code_prefix("LAB003 - Robótica", "")
        );
        assert_eq!(
            "AB12 - Código Curto",
            strip_leading_course_code_prefix("AB12 - Código Curto", "")
        );
    }
}
