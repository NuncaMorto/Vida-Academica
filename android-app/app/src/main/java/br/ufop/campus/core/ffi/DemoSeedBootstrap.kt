package br.ufop.campus.core.ffi

import android.content.Context
import br.ufop.campus.BuildConfig
import java.time.LocalDate

/**
 * Popula dados fictícios realistas (100% anônimos) exclusivamente no build `demo`
 * (`BuildConfig.IS_DEMO_BUILD == true`), permitindo capturas de tela para site/portfólio
 * sem tocar nos dados reais do estudante.
 */
object DemoSeedBootstrap {

    private const val DEMO_SEMESTER = "2026.2"

    fun seedIfDemoBuild(context: Context, repository: CampusCoreRepository) {
        if (!BuildConfig.IS_DEMO_BUILD) return
        seedDemoShowcase(repository = repository, today = LocalDate.now())
        CampusRepositoryHolder.setGuidedTourCompleted(context, repository, true)
        CampusRepositoryHolder.setLastSeenReleaseVersion(
            context = context,
            repository = repository,
            version = BuildConfig.VERSION_NAME
        )
    }

    internal fun seedDemoShowcase(
        repository: CampusCoreRepository,
        today: LocalDate = LocalDate.now()
    ) {
        if (repository.listDisciplines(DEMO_SEMESTER, null).isNotEmpty()) return

        val inOfficial2026_2Window = !today.isBefore(LocalDate.of(2026, 8, 1)) &&
            today.isBefore(LocalDate.of(2027, 2, 22))
        val semesterStart = if (inOfficial2026_2Window) "2026-08-24" else today.minusDays(45).toString()
        val semesterEnd = if (inOfficial2026_2Window) "2026-12-23" else today.plusDays(65).toString()

        repository.saveStudentProfile(
            StudentProfile(
                fullName = "Gabriel Moreira",
                registrationNumber = "26.1.4018",
                courseName = "Engenharia de Controle e Automação",
                campusName = "Ouro Preto",
                activeSemester = DEMO_SEMESTER,
                semesterStartDate = semesterStart,
                semesterEndDate = semesterEnd,
                onboardingCompleted = true
            )
        )
        runCatching { repository.setActiveCampus("OP_MC") }

        val departments = repository.listDepartments()
        val defaultDeptId = departments.firstOrNull()?.id ?: "dept_decom"
        fun deptFor(prefix: String): String =
            departments.firstOrNull { it.id.contains(prefix, ignoreCase = true) || it.name.contains(prefix, ignoreCase = true) }?.id
                ?: defaultDeptId

        // 2º Período oficial da matriz 2026/2 (currículo 3) — Engenharia de Controle e Automação (Morro do Cruzeiro)
        val bcc704 = repository.createCourse(
            semester = DEMO_SEMESTER,
            departmentId = deptFor("decom"),
            name = "BCC704 - Algoritmos e Estruturas de Dados",
            professor = "Prof. Dr. André Luiz",
            workloadHours = 60,
            colorOverrideHex = "#1E6FD9"
        )
        val cat411 = repository.createCourse(
            semester = DEMO_SEMESTER,
            departmentId = deptFor("decat"),
            name = "CAT411 - Introdução à Aquisição de Dados e Controle",
            professor = "Prof. Dr. Marcelo Tavares",
            workloadHours = 30,
            colorOverrideHex = "#7C3AED"
        )
        val fis106 = repository.createCourse(
            semester = DEMO_SEMESTER,
            departmentId = deptFor("defis"),
            name = "FIS106 - Fundamentos de Mecânica",
            professor = "Profa. Dra. Helena Duarte",
            workloadHours = 60,
            colorOverrideHex = "#0D9488"
        )
        val mtm123 = repository.createCourse(
            semester = DEMO_SEMESTER,
            departmentId = deptFor("demat"),
            name = "MTM123 - Cálculo Diferencial e Integral II",
            professor = "Prof. Dr. Ricardo Mendes",
            workloadHours = 60,
            colorOverrideHex = "#D97706"
        )
        val qui075 = repository.createCourse(
            semester = DEMO_SEMESTER,
            departmentId = deptFor("dequi"),
            name = "QUI075 - Química Geral B",
            professor = "Profa. Dra. Camila Nogueira",
            workloadHours = 30,
            colorOverrideHex = "#E11D48"
        )
        val qui022 = repository.createCourse(
            semester = DEMO_SEMESTER,
            departmentId = deptFor("dequi"),
            name = "QUI022 - Química Geral Experimental AB",
            professor = "Profa. Dra. Camila Nogueira",
            workloadHours = 30,
            colorOverrideHex = "#059669"
        )

        // Horários semanais alinhados às ofertas oficiais 2026/2 (Planejador Semestral ↔ Grade Semanal)
        // BCC704 (Turma 21T+P) · SEG/QUA 21:00–22:40
        val bccMon = repository.addScheduleSlot(bcc704.courseId, 1, "21:00", "22:40", "Bloco de Salas de Aula", "Sala 204", "BSA · 204")
        repository.addScheduleSlot(bcc704.courseId, 3, "21:00", "22:40", "Bloco de Salas de Aula", "Sala 204", "BSA · 204")

        // FIS106 (Turma 90T) · SEG/QUA 10:10–12:00
        repository.addScheduleSlot(fis106.courseId, 1, "10:10", "12:00", "ICEB (I)", "Sala 104", "ICEB I · 104")
        val fisWed = repository.addScheduleSlot(fis106.courseId, 3, "10:10", "12:00", "ICEB (I)", "Sala 104", "ICEB I · 104")

        // MTM123 (Turma 4T) · TER/QUI 08:20–10:10
        val mtmTue = repository.addScheduleSlot(mtm123.courseId, 2, "08:20", "10:10", "ICEB (I)", "Sala 202", "ICEB I · 202")
        repository.addScheduleSlot(mtm123.courseId, 4, "08:20", "10:10", "ICEB (I)", "Sala 202", "ICEB I · 202")

        // QUI075 (Turma 11T) · TER 10:10–12:00
        repository.addScheduleSlot(qui075.courseId, 2, "10:10", "12:00", "ICEB (II)", "Sala 108", "ICEB II · 108")

        // CAT411 (Turma 11T+P) · TER 19:00–20:40
        repository.addScheduleSlot(cat411.courseId, 2, "19:00", "20:40", "Escola de Minas", "Lab Automação", "EM · Lab Auto")

        // QUI022 (Turma 5P) · SEX 08:20–10:10
        repository.addScheduleSlot(qui022.courseId, 5, "08:20", "10:10", "ICEB (II)", "Lab Química 02", "ICEB II · Lab 02")

        // Registra algumas faltas realistas no passado para enriquecer o painel de frequência
        runCatching {
            repository.saveClassCheckIn(bccMon.slotId, today.minusDays(7).toString(), AttendanceStatus.ABSENT, null)
            repository.saveClassCheckIn(fisWed.slotId, today.minusDays(10).toString(), AttendanceStatus.ABSENT, null)
            repository.saveClassCheckIn(mtmTue.slotId, today.minusDays(5).toString(), AttendanceStatus.CANCELLED, null)
        }

        // Avaliações: entrega amanhã (ativa o Radar de Prazos na Home) + provas e trabalhos futuros/concluídos
        val p1Mtm = repository.createAssessment(mtm123.courseId, "Prova 1 — Integrais Múltiplas", "Prova", today.minusDays(12).toString(), "08:20")
        repository.toggleAssessmentCompleted(p1Mtm.id, true)
        val p1Bcc = repository.createAssessment(bcc704.courseId, "Trabalho Prático 1 — Listas e Filas", "Trabalho", today.minusDays(6).toString(), "23:59")
        repository.toggleAssessmentCompleted(p1Bcc.id, true)

        repository.createAssessment(cat411.courseId, "Relatório de Sensores e Sinais", "Trabalho", today.plusDays(1).toString(), "23:59")
        repository.createAssessment(fis106.courseId, "Prova 2 — Dinâmica e Conservação", "Prova", today.plusDays(4).toString(), "10:10")
        repository.createAssessment(bcc704.courseId, "Trabalho Prático 2 — Árvores Balanceadas", "Trabalho", today.plusDays(9).toString(), "23:59")
        repository.createAssessment(qui075.courseId, "Lista 3 — Equilíbrio Químico", "Atividade", today.plusDays(6).toString(), "18:00")

        // Compromissos pessoais (IC e monitoria)
        repository.createCommitment(
            title = "Reunião de IC · Robótica",
            description = "Calibração de sensores PID no laboratório",
            commitmentDate = today.toString(),
            startTime = "16:00",
            endTime = "17:30",
            location = "Escola de Minas · Lab Robótica"
        )
        repository.createCommitment(
            title = "Monitoria de Cálculo II",
            description = "Resolução de exercícios de séries",
            commitmentDate = today.plusDays(1).toString(),
            startTime = "14:00",
            endTime = "15:30",
            location = "ICEB (I) · Sala 106"
        )

        // Histórico escolar fictício do 1º período (2026/1) — preenche Métricas/CRE e Grade Dinâmica
        val demoTranscriptText = """
            UNIVERSIDADE FEDERAL DE OURO PRETO
            HISTÓRICO ESCOLAR
            Aluno: Gabriel Moreira   Matrícula: 26.1.4018
            Curso: Engenharia de Controle e Automação
            2026/1 ARQ700 - Expressão Gráfica 60/72 8,6 0/72 AP
            2026/1 BCC703 - Fundamentos de Programação 60/72 9,2 0/72 AP
            2026/1 CAT410 - Introdução à Engenharia de Controle e Automação 30/36 9,5 0/36 AP
            2026/1 MTM122 - Cálculo Diferencial e Integral I 90/108 8,1 2/108 AP
            2026/1 MTM730 - Geometria Analítica e Álgebra Linear 60/72 8,4 0/72 AP
        """.trimIndent()
        runCatching { repository.importAcademicTranscriptText(demoTranscriptText) }
        runCatching { repository.setTotalRequiredHours(3390) }

        // 1 grade de amiga para demonstração da comparação de horários livres na Grade Semanal
        val friendPayload = """
            {
              "version": 1,
              "semester": "$DEMO_SEMESTER",
              "ownerName": "Marina Costa",
              "slots": [
                {"courseCode":"BCC704","courseName":"Algoritmos e Estruturas de Dados","dayOfWeek":1,"startTime":"21:00","endTime":"22:40","location":"BSA · 204","colorHex":"#1E6FD9"},
                {"courseCode":"BCC704","courseName":"Algoritmos e Estruturas de Dados","dayOfWeek":3,"startTime":"21:00","endTime":"22:40","location":"BSA · 204","colorHex":"#1E6FD9"},
                {"courseCode":"MTM123","courseName":"Cálculo Diferencial e Integral II","dayOfWeek":2,"startTime":"08:20","endTime":"10:10","location":"ICEB I · 202","colorHex":"#D97706"},
                {"courseCode":"MTM123","courseName":"Cálculo Diferencial e Integral II","dayOfWeek":4,"startTime":"08:20","endTime":"10:10","location":"ICEB I · 202","colorHex":"#D97706"},
                {"courseCode":"FIS107","courseName":"Fundamentos de Termodinâmica","dayOfWeek":2,"startTime":"13:30","endTime":"15:10","location":"ICEB I · 108","colorHex":"#0D9488"}
              ]
            }
        """.trimIndent()
        runCatching { repository.importFriendScheduleJson("Marina Costa", friendPayload) }

        repository.setGuidedTourCompleted(true)
        repository.setLastSeenReleaseVersion(BuildConfig.VERSION_NAME)
        repository.flush()
    }
}
