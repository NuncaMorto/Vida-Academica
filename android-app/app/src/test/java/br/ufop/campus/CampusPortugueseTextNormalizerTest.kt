package br.ufop.campus

import br.ufop.campus.core.ffi.deriveCourseCodeFallback
import br.ufop.campus.core.ffi.extractDepartmentAcronym
import br.ufop.campus.core.ffi.extractLeadingCourseCode
import br.ufop.campus.core.ffi.formatAcademicAssessmentTitle
import br.ufop.campus.core.ffi.normalizeUfopPortugueseText
import br.ufop.campus.core.ffi.stripDiacriticsLower
import br.ufop.campus.core.ffi.stripLeadingCourseCodePrefix
import org.junit.Assert.assertEquals
import org.junit.Test

class CampusPortugueseTextNormalizerTest {

    @Test
    fun normalizeUfopPortugueseText_restoresAccentsParticlesAndRomanNumerals() {
        assertEquals("", normalizeUfopPortugueseText("   "))
        assertEquals("Cálculo I", normalizeUfopPortugueseText("CALCULO I"))
        assertEquals(
            "Programação Orientada a Objetos",
            normalizeUfopPortugueseText("PROGRAMACAO ORIENTADA A OBJETOS")
        )
        assertEquals(
            "Introdução às Engenharias",
            normalizeUfopPortugueseText("INTRODUCAO AS ENGENHARIAS")
        )
        assertEquals(
            "Ciência da Computação na UFOP",
            normalizeUfopPortugueseText("CIENCIA DA COMPUTACAO NA UFOP")
        )
        assertEquals(
            "Equações Diferenciais Ordinárias III",
            normalizeUfopPortugueseText("EQUACOES DIFERENCIAIS ORDINARIAS iii")
        )
    }

    @Test
    fun normalizeUfopPortugueseText_preservesAcronymsCodesHyphensAndTitles() {
        assertEquals(
            "Laboratório de POO e IA no ICEB",
            normalizeUfopPortugueseText("LABORATORIO DE POO E IA NO ICEB")
        )
        assertEquals(
            "BCC201 - Estrutura de Dados II",
            normalizeUfopPortugueseText("bcc201 - ESTRUTURA DE DADOS II")
        )
        assertEquals(
            "Pré-Cálculo e Termodinâmica",
            normalizeUfopPortugueseText("PRE-CALCULO E TERMODINAMICA")
        )
        assertEquals(
            "Prof.ª Patrícia Araújo",
            normalizeUfopPortugueseText("prof.ª PATRICIA ARAUJO")
        )
        assertEquals(
            "Dr. João Antônio Gonçalves",
            normalizeUfopPortugueseText("DR. JOAO ANTONIO GONCALVES")
        )
    }

    @Test
    fun normalizeUfopPortugueseText_appliesSuffixAccentsForUnknownWords() {
        assertEquals(
            "Especificações e Verificação de Sistemas",
            normalizeUfopPortugueseText("ESPECIFICACOES E VERIFICACAO DE SISTEMAS")
        )
        assertEquals(
            "Reconstruções e Manutenções",
            normalizeUfopPortugueseText("RECONSTRUCOES E MANUTENCOES")
        )
    }

    @Test
    fun extractDepartmentAcronym_splitsSupportedDelimiters() {
        assertEquals("", extractDepartmentAcronym("   "))
        assertEquals("DECOM", extractDepartmentAcronym("DECOM · Ciência da Computação"))
        assertEquals("DEMAT", extractDepartmentAcronym("DEMAT - Matemática"))
        assertEquals("DECEA", extractDepartmentAcronym("DECEA / Engenharia"))
        assertEquals("ICEB", extractDepartmentAcronym("ICEB — Instituto"))
    }

    @Test
    fun formatAcademicAssessmentTitle_normalizesAllCapsAndPreservesMixedUserCase() {
        assertEquals("", formatAcademicAssessmentTitle("  "))
        assertEquals(
            "Prova P1 de Cálculo I",
            formatAcademicAssessmentTitle("PROVA P1 DE CALCULO I")
        )
        assertEquals(
            "Trabalho Prático TP2 de BCC201",
            formatAcademicAssessmentTitle("TRABALHO PRATICO TP2 DE BCC201")
        )
        // Texto digitado com maiúsculas/minúsculas mistas mantém estilo, mas sobe siglas/códigos
        assertEquals(
            "Revisão de POO para P2 de BCC201",
            formatAcademicAssessmentTitle("Revisão de poo para p2 de bcc201")
        )
    }

    @Test
    fun normalizeUfopPortugueseText_preservesShortAcronymsAndUserUppercaseTokens() {
        assertEquals("Cálculo QA", normalizeUfopPortugueseText("Calculo QA"))
        assertEquals("Cálculo QA", normalizeUfopPortugueseText("CALCULO QA"))
        assertEquals(
            "QUI022 - Química Geral Experimental AB",
            normalizeUfopPortugueseText("QUI022 - Química Geral Experimental AB")
        )
        assertEquals(
            "Química Geral Experimental AB",
            normalizeUfopPortugueseText("QUIMICA GERAL EXPERIMENTAL AB")
        )
        assertEquals(
            "Projeto de TCC II em IA no DECOM",
            normalizeUfopPortugueseText("PROJETO DE TCC II EM IA NO DECOM")
        )
        assertEquals(
            "Seminário de BCC e UX/UI",
            normalizeUfopPortugueseText("Seminario de BCC e UX/UI")
        )
        assertEquals(
            "Laboratório de FPGA e NLP",
            normalizeUfopPortugueseText("Laboratorio de FPGA e NLP")
        )
        assertEquals(
            "Prova de QA e AB",
            formatAcademicAssessmentTitle("PROVA DE QA E AB")
        )
    }

    @Test
    fun stripDiacriticsLower_andDeriveCourseCodeFallback_coverAllStrategies() {
        assertEquals("programacao avancada", stripDiacriticsLower("Programação Avançada"))

        assertEquals(
            "BCC201",
            deriveCourseCodeFallback("bcc201", "", "id_1", "Estrutura de Dados")
        )
        assertEquals(
            "MAT105",
            deriveCourseCodeFallback(null, "Turma 11 · Código: mat105", "id_2", "Cálculo I")
        )
        assertEquals(
            "ECO310",
            deriveCourseCodeFallback(null, "", "id_3", "ECO310 Economia Política")
        )
        assertEquals(
            "FIS202",
            deriveCourseCodeFallback(null, "", "fis202_2026_2", "Física II")
        )
        assertEquals(
            "CALCII",
            deriveCourseCodeFallback(null, "", "custom_id", "Cálculo II")
        )
    }

    @Test
    fun ambiguousAcronyms_notCorruptedInLowercaseOrMixedCase_andPreservedInUppercase() {
        assertEquals(
            "Eu Ia para Ti e Si",
            normalizeUfopPortugueseText("Eu ia para ti e si")
        )
        assertEquals(
            "Dou Suporte ao Pet em Sub-Área",
            normalizeUfopPortugueseText("Dou suporte ao pet em sub-área")
        )
        assertEquals(
            "Projeto de IA e TI em SI",
            normalizeUfopPortugueseText("Projeto de IA e TI em SI")
        )
        assertEquals(
            "Projeto de IA e SI no DECOM",
            normalizeUfopPortugueseText("PROJETO DE IA E SI NO DECOM")
        )
        assertEquals(
            "Eu ia revisar ti e si sobre IA",
            formatAcademicAssessmentTitle("Eu ia revisar ti e si sobre IA")
        )
        assertEquals(
            "Prova SUB de IA",
            formatAcademicAssessmentTitle("PROVA SUB DE IA")
        )
    }

    @Test
    fun stripLeadingCourseCodePrefix_excludesNonCoursePrefixesAndRequires3To4Digits() {
        assertEquals("Algoritmos", stripLeadingCourseCodePrefix("BCC704 - Algoritmos"))
        assertEquals(
            "Algoritmos - Parte II",
            stripLeadingCourseCodePrefix("BCC704 - Algoritmos - Parte II", "BCC704")
        )
        assertEquals("BCC704", extractLeadingCourseCode("BCC704 - Algoritmos"))

        val preservedTitles = listOf(
            "UFOP2026: Edital de Matrícula",
            "ICEB104: Auditório",
            "ICEA201 - Bloco de Salas",
            "ICHS100 - Auditório",
            "ICSA100 - Secretaria",
            "MEC2026 - Portaria",
            "SISU2026 - Lista de Espera",
            "ENEM2025 - Nota de Corte",
            "SALA102 - Laboratório",
            "BLOC101 - Ala Norte",
            "LAB003 - Robótica",
            "AB12 - Código com dois dígitos"
        )
        preservedTitles.forEach { title ->
            assertEquals("Não deve remover prefixo de: $title", title, stripLeadingCourseCodePrefix(title))
            assertEquals("Não deve extrair código de: $title", "", extractLeadingCourseCode(title))
        }
    }
}
