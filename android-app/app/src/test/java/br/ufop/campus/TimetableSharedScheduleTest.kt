package br.ufop.campus

import br.ufop.campus.core.ffi.FriendScheduleInfo
import br.ufop.campus.core.ffi.InMemoryCampusCoreRepository
import br.ufop.campus.core.ffi.StudentProfile
import br.ufop.campus.core.ffi.TimetableCell
import br.ufop.campus.core.ffi.TimetableRow
import br.ufop.campus.core.ffi.WeeklyTimetable
import br.ufop.campus.ui.timetable.TimetableGridBand
import br.ufop.campus.ui.timetable.buildInitials
import br.ufop.campus.ui.timetable.buildTimetableCellSelectionKey
import br.ufop.campus.ui.timetable.buildTimetableGridBands
import br.ufop.campus.ui.timetable.buildTimetableHeaderSubtitle
import br.ufop.campus.ui.timetable.findSelectedTimetableCellDetail
import br.ufop.campus.ui.timetable.resolveGradeSelectorAvatarSource
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TimetableSharedScheduleTest {

    private fun emptyTimetable(semester: String = "2026.2"): WeeklyTimetable = WeeklyTimetable(
        semester = semester,
        gridTitle = "Grade $semester",
        days = emptyList(),
        rows = emptyList(),
        legend = emptyList()
    )

    private fun sampleAvatarBase64(tag: String): String {
        val encoded = Base64.getEncoder().encodeToString("avatar-$tag".toByteArray(Charsets.UTF_8))
        return "data:image/png;base64,$encoded"
    }

    @Test
    fun resolveGradeSelectorAvatarSource_usesStudentAvatarForMyGrade() {
        val student = StudentProfile(
            fullName = "Mariana Souza",
            avatarPath = "/data/user/0/br.ufop.campus/files/avatar.jpg"
        )

        val source = resolveGradeSelectorAvatarSource(
            activeFriend = null,
            studentProfile = student
        )

        assertEquals("Mariana Souza", source.displayName)
        assertNull(source.avatarBase64)
        assertEquals("/data/user/0/br.ufop.campus/files/avatar.jpg", source.avatarFilePath)

        val fallbackStudent = StudentProfile(fullName = "   ", avatarPath = "   ")
        val fallbackSource = resolveGradeSelectorAvatarSource(
            activeFriend = null,
            studentProfile = fallbackStudent
        )
        assertEquals("Você", fallbackSource.displayName)
        assertNull(fallbackSource.avatarBase64)
        assertNull(fallbackSource.avatarFilePath)
    }

    @Test
    fun resolveGradeSelectorAvatarSource_usesFriendBase64AndClearsLocalFilePath() {
        val student = StudentProfile(
            fullName = "Mariana Souza",
            avatarPath = "/data/user/0/br.ufop.campus/files/avatar.jpg"
        )
        val friendAvatar = sampleAvatarBase64("friend-a")
        val friendA = FriendScheduleInfo(
            id = "friend-a",
            friendName = "Carlos Andrade",
            courseName = "Ciência da Computação",
            semester = "2026.2",
            avatarBase64 = friendAvatar,
            timetable = emptyTimetable("2026.2")
        )

        val source = resolveGradeSelectorAvatarSource(
            activeFriend = friendA,
            studentProfile = student
        )

        assertEquals("Carlos Andrade", source.displayName)
        assertEquals(friendAvatar, source.avatarBase64)
        assertNull(source.avatarFilePath)
    }

    @Test
    fun resolveGradeSelectorAvatarSource_returnsNullAvatarForFriendWithoutPhoto() {
        val student = StudentProfile(
            fullName = "Mariana Souza",
            avatarPath = "/data/user/0/br.ufop.campus/files/avatar.jpg"
        )
        val friendWithoutPhoto = FriendScheduleInfo(
            id = "friend-no-photo",
            friendName = "Beatriz Lima",
            courseName = "Engenharia de Produção",
            semester = "2026.2",
            avatarBase64 = null,
            timetable = emptyTimetable("2026.2")
        )
        val friendBlankPhoto = friendWithoutPhoto.copy(
            id = "friend-blank-photo",
            avatarBase64 = "   "
        )

        val sourceNull = resolveGradeSelectorAvatarSource(
            activeFriend = friendWithoutPhoto,
            studentProfile = student
        )
        assertEquals("Beatriz Lima", sourceNull.displayName)
        assertNull(sourceNull.avatarBase64)
        assertNull(sourceNull.avatarFilePath)

        val sourceBlank = resolveGradeSelectorAvatarSource(
            activeFriend = friendBlankPhoto,
            studentProfile = student
        )
        assertEquals("Beatriz Lima", sourceBlank.displayName)
        assertNull(sourceBlank.avatarBase64)
        assertNull(sourceBlank.avatarFilePath)
    }

    @Test
    fun resolveGradeSelectorAvatarSource_switchesCleanlyBetweenFriendsAndMyGrade() {
        val student = StudentProfile(
            fullName = "Mariana Souza",
            avatarPath = "/data/user/0/br.ufop.campus/files/avatar.jpg"
        )
        val avatarA = sampleAvatarBase64("alice")
        val avatarB = sampleAvatarBase64("bruno")
        val friendA = FriendScheduleInfo(
            id = "friend-a",
            friendName = "Alice Mendes",
            courseName = "Direito",
            semester = "2026.2",
            avatarBase64 = avatarA,
            timetable = emptyTimetable("2026.2")
        )
        val friendB = FriendScheduleInfo(
            id = "friend-b",
            friendName = "Bruno Rocha",
            courseName = "Arquitetura",
            semester = "2026.2",
            avatarBase64 = avatarB,
            timetable = emptyTimetable("2026.2")
        )
        val friendCNoPhoto = FriendScheduleInfo(
            id = "friend-c",
            friendName = "Camila Costa",
            courseName = "Farmácia",
            semester = "2026.2",
            avatarBase64 = null,
            timetable = emptyTimetable("2026.2")
        )

        val myGrade = resolveGradeSelectorAvatarSource(null, student)
        val sourceA = resolveGradeSelectorAvatarSource(friendA, student)
        val sourceB = resolveGradeSelectorAvatarSource(friendB, student)
        val sourceC = resolveGradeSelectorAvatarSource(friendCNoPhoto, student)
        val backToMyGrade = resolveGradeSelectorAvatarSource(null, student)

        assertNotEquals(sourceA.avatarBase64, sourceB.avatarBase64)
        assertEquals(avatarA, sourceA.avatarBase64)
        assertNull(sourceA.avatarFilePath)

        assertEquals(avatarB, sourceB.avatarBase64)
        assertNull(sourceB.avatarFilePath)

        assertNull(sourceC.avatarBase64)
        assertNull(sourceC.avatarFilePath)

        assertEquals(myGrade, backToMyGrade)
        assertNull(backToMyGrade.avatarBase64)
        assertEquals(student.avatarPath, backToMyGrade.avatarFilePath)
    }

    @Test
    fun buildInitials_handlesMultiWordSingleWordAndBlankNames() {
        assertEquals("CA", buildInitials("Carlos Andrade"))
        assertEquals("MS", buildInitials("  Mariana   Oliveira   Souza  "))
        assertEquals("AN", buildInitials("Ana"))
        assertEquals("X", buildInitials("x"))
        assertEquals("UF", buildInitials(""))
        assertEquals("UF", buildInitials("   "))
    }

    @Test
    fun buildTimetableHeaderSubtitle_formatsMyGradeAndSharedFriendWithoutRedundantName() {
        val myGradeSubtitle = buildTimetableHeaderSubtitle(
            effectiveSemester = "2026.2",
            timetableSemester = "2026.2",
            activeFriend = null
        )
        assertEquals(
            "Semestre 2026.2",
            myGradeSubtitle
        )

        val friendWithCourse = FriendScheduleInfo(
            id = "friend-1",
            friendName = "Lucas Ferreira",
            courseName = "Ciência da Computação",
            semester = "2026.2",
            timetable = emptyTimetable("2026.2")
        )
        val subtitleWithCourse = buildTimetableHeaderSubtitle(
            effectiveSemester = "2026.2",
            timetableSemester = "2026.2",
            activeFriend = friendWithCourse
        )
        assertEquals(
            "Grade compartilhada · Ciência da Computação · 2026.2",
            subtitleWithCourse
        )
        assertFalse(subtitleWithCourse.contains("Lucas"))
        assertFalse(subtitleWithCourse.contains("Ferreira"))
        assertTrue(subtitleWithCourse.contains("Ciência da Computação"))
        assertTrue(subtitleWithCourse.contains("2026.2"))

        val friendWithoutCourse = FriendScheduleInfo(
            id = "friend-2",
            friendName = "Fernanda Alves",
            courseName = "   ",
            semester = "2027.1",
            timetable = emptyTimetable("2027.1")
        )
        val subtitleWithoutCourse = buildTimetableHeaderSubtitle(
            effectiveSemester = "2026.2",
            timetableSemester = "2027.1",
            activeFriend = friendWithoutCourse
        )
        assertEquals(
            "Grade compartilhada · Semestre 2027.1",
            subtitleWithoutCourse
        )
        assertFalse(subtitleWithoutCourse.contains("Fernanda"))
        assertFalse(subtitleWithoutCourse.contains("Alves"))
        assertTrue(subtitleWithoutCourse.contains("2027.1"))
    }

    @Test
    fun buildTimetableGridBands_usesRealEmptyGapStartTimeAndRespectsCollapseFlag() {
        val sampleCell = TimetableCell(
            slotId = "slot-1",
            courseId = "course-1",
            courseName = "Algoritmos",
            shortLocation = "ICEB · Sala 104",
            departmentId = "decom",
            departmentName = "DECOM",
            colorHex = "#7A1C32",
            code = "BCC202"
        )
        val nightCell = sampleCell.copy(slotId = "slot-2", courseId = "course-2", code = "MTM123")
        val rows = listOf(
            TimetableRow("09:20", "11:00", mapOf(1 to sampleCell)),
            TimetableRow("13:30", "15:10", emptyMap()),
            TimetableRow("15:20", "17:00", emptyMap()),
            TimetableRow("17:10", "18:50", emptyMap()),
            TimetableRow("19:00", "20:40", mapOf(3 to nightCell))
        )

        val collapsed = buildTimetableGridBands(rows, collapseEmptyGaps = true)
        assertEquals(3, collapsed.size)
        val gap = collapsed[1] as TimetableGridBand.CollapsedEmptyGap
        assertEquals("13:30", gap.startTime)
        assertEquals("18:50", gap.endTime)
        assertEquals(3, gap.hiddenRowCount)

        val uncollapsed = buildTimetableGridBands(rows, collapseEmptyGaps = false)
        assertEquals(5, uncollapsed.size)
        assertTrue(uncollapsed.all { it is TimetableGridBand.SlotRow })
    }

    @Test
    fun findSelectedTimetableCellDetail_preservesPreferredCellKeyAcrossReloads() {
        val repo = InMemoryCampusCoreRepository()
        val firstCell = TimetableCell(
            slotId = "slot-mon",
            courseId = "course-mon",
            courseName = "Cálculo I",
            shortLocation = "ICEB · 101",
            departmentId = "demat",
            departmentName = "DEMAT",
            colorHex = "#2563EB",
            code = "MTM122"
        )
        val secondCell = TimetableCell(
            slotId = "slot-wed",
            courseId = "course-wed",
            courseName = "Estrutura de Dados",
            shortLocation = "ICEB · 204",
            departmentId = "decom",
            departmentName = "DECOM",
            colorHex = "#7A1C32",
            code = "BCC202"
        )
        val rows = listOf(
            TimetableRow("08:20", "10:00", mapOf(1 to firstCell, 3 to secondCell))
        )
        val days = listOf(1 to "SEG", 2 to "TER", 3 to "QUA", 4 to "QUI", 5 to "SEX")
        val preferredKey = buildTimetableCellSelectionKey(
            dayOfWeek = 3,
            rowStartTime = "08:20",
            cell = secondCell
        )

        val resolved = findSelectedTimetableCellDetail(
            repository = repo,
            activeFriend = null,
            displayRows = rows,
            displayDays = days,
            preferredSelectionKey = preferredKey,
            fallbackToFirst = true
        )
        assertEquals(preferredKey, resolved?.selectionKey)
        assertEquals("BCC202", resolved?.cell?.code)

        val fallback = findSelectedTimetableCellDetail(
            repository = repo,
            activeFriend = null,
            displayRows = rows,
            displayDays = days,
            preferredSelectionKey = "nonexistent-key",
            fallbackToFirst = true
        )
        assertEquals("MTM122", fallback?.cell?.code)

        val strictMissing = findSelectedTimetableCellDetail(
            repository = repo,
            activeFriend = null,
            displayRows = rows,
            displayDays = days,
            preferredSelectionKey = "nonexistent-key",
            fallbackToFirst = false
        )
        assertNull(strictMissing)
    }
}
