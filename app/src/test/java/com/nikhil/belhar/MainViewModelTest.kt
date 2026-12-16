package com.nikhil.belhar

import android.app.Application
import android.content.Context
import android.content.SharedPreferences
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MainViewModelTest {

    private val application = mockk<Application>(relaxed = true)
    private val sharedPrefs = mockk<SharedPreferences>(relaxed = true)
    private val editor = mockk<SharedPreferences.Editor>(relaxed = true)
    private var storedSecurityCode = ""
    private lateinit var viewModel: MainViewModel
    private val testDispatcher = UnconfinedTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        storedSecurityCode = ""
        every { application.getSharedPreferences("belhar_prefs", Context.MODE_PRIVATE) } returns sharedPrefs
        every { sharedPrefs.edit() } returns editor
        every { sharedPrefs.getString("security_code", any()) } answers { storedSecurityCode }
        every { editor.putString("security_code", any()) } answers {
            storedSecurityCode = secondArg()
            editor
        }
        viewModel = MainViewModel(application)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `when onUdiseClicked is called, search query is updated and showAll is set to true`() {
        // Given
        val testUdise = "21010100101"
        viewModel.onShowHeadOnlyChanged(true)
        assertTrue(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showAll.value)

        // When
        viewModel.onUdiseClicked(testUdise)

        // Then
        assertEquals(testUdise, viewModel.searchQuery.value)
        assertTrue(viewModel.showAll.value)
        assertFalse(viewModel.showHeadOnly.value)
    }

    @Test
    fun `when toggleTeacherSelection is called, teacher id is added or removed from selectedTeacherIds`() {
        val teacherId1 = "teacher_1"
        val teacherId2 = "teacher_2"

        assertTrue(viewModel.selectedTeacherIds.value.isEmpty())

        // Toggle on teacher 1
        viewModel.toggleTeacherSelection(teacherId1)
        assertTrue(viewModel.selectedTeacherIds.value.contains(teacherId1))

        // Toggle on teacher 2
        viewModel.toggleTeacherSelection(teacherId2)
        assertTrue(viewModel.selectedTeacherIds.value.contains(teacherId1))
        assertTrue(viewModel.selectedTeacherIds.value.contains(teacherId2))

        // Toggle off teacher 1
        viewModel.toggleTeacherSelection(teacherId1)
        assertFalse(viewModel.selectedTeacherIds.value.contains(teacherId1))
        assertTrue(viewModel.selectedTeacherIds.value.contains(teacherId2))
    }

    @Test
    fun `when selectAllTeachers and deselectAllTeachers are called, selection set updates accordingly`() {
        val teacherIds = listOf("teacher_1", "teacher_2", "teacher_3")

        viewModel.selectAllTeachers(teacherIds)
        assertEquals(3, viewModel.selectedTeacherIds.value.size)
        assertTrue(viewModel.selectedTeacherIds.value.containsAll(teacherIds))

        viewModel.deselectAllTeachers()
        assertTrue(viewModel.selectedTeacherIds.value.isEmpty())
    }

    @Test
    fun `when setBulkWhatsAppMessage is called, message state is updated`() {
        val testMessage = "Meeting alert for tomorrow"
        viewModel.setBulkWhatsAppMessage(testMessage)
        assertEquals(testMessage, viewModel.bulkWhatsAppMessage.value)
    }

    @Test
    fun `when setSelectionMode is called, isSelectionMode state is updated`() {
        assertFalse(viewModel.isSelectionMode.value)
        viewModel.setSelectionMode(true)
        assertTrue(viewModel.isSelectionMode.value)
        viewModel.setSelectionMode(false)
        assertFalse(viewModel.isSelectionMode.value)
    }

    @Test
    fun `when removeSelectedTeacher is called, specified teacher is removed from selected set`() {
        val teacherIds = listOf("t1", "t2", "t3")
        viewModel.selectAllTeachers(teacherIds)
        assertEquals(3, viewModel.selectedTeacherIds.value.size)

        viewModel.removeSelectedTeacher("t2")
        assertEquals(2, viewModel.selectedTeacherIds.value.size)
        assertFalse(viewModel.selectedTeacherIds.value.contains("t2"))
        assertTrue(viewModel.selectedTeacherIds.value.contains("t1"))
        assertTrue(viewModel.selectedTeacherIds.value.contains("t3"))
    }

    @Test
    fun `when cluster code is clicked, searchQuery is updated to cluster code and CRC filter is disabled`() {
        val clusterCode = "C101"
        viewModel.onShowCrcOnlyChanged(true)
        assertTrue(viewModel.showCrcOnly.value)

        viewModel.onUdiseClicked(clusterCode)

        assertEquals(clusterCode, viewModel.searchQuery.value)
        assertFalse(viewModel.showCrcOnly.value)
        assertTrue(viewModel.showAll.value)
    }

    @Test
    fun `when CRC filter is enabled, searchQuery is cleared`() {
        viewModel.onSearchQueryChanged("search text")
        assertEquals("search text", viewModel.searchQuery.value)

        viewModel.onShowCrcOnlyChanged(true)

        assertTrue(viewModel.showCrcOnly.value)
        assertEquals("", viewModel.searchQuery.value)
    }

    @Test
    fun `TeacherListItemData generates correct itemId for teacher and empty school`() {
        val teacher = Teacher("id_101", "Teacher A", 9876543210L, "School A", "101", "Primary", false)
        val teacherItem = TeacherListItemData(teacher = teacher)
        assertEquals("id_101_101", teacherItem.itemId)

        val school = School("102", "School B", "Primary", "C101", "Cluster Alpha")
        val emptySchoolItem = TeacherListItemData(emptySchool = school)
        assertEquals("empty_school_102", emptySchoolItem.itemId)
    }

    @Test
    fun `when onDoubleHmHtFilterChanged is called, state updates correctly`() {
        viewModel.onDoubleHmHtFilterChanged(true)
        assertFalse(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showPinnedOnly.value)
        assertFalse(viewModel.showAll.value)
    }

    @Test
    fun `when onWithoutHmHtFilterChanged is called, state updates correctly`() {
        viewModel.onWithoutHmHtFilterChanged(true)
        assertFalse(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showPinnedOnly.value)
        assertFalse(viewModel.showAll.value)
    }

    @Test
    fun `when onDuplicateContactFilterChanged is called, state updates correctly`() {
        viewModel.onDuplicateContactFilterChanged(true)
        assertFalse(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showPinnedOnly.value)
        assertFalse(viewModel.showAll.value)
    }

    @Test
    fun `when reloadAll is called, operation state is set to loading`() {
        viewModel.reloadAll()
        assertTrue(viewModel.operationState.value is OperationState.Loading)
        assertEquals("Reload All", (viewModel.operationState.value as OperationState.Loading).action)
    }

    @Test
    fun `when onSearchQueryChanged is called, searchQuery is updated`() {
        viewModel.onSearchQueryChanged("10210100101")
        assertEquals("10210100101", viewModel.searchQuery.value)
    }

    @Test
    fun `when cluster code is clicked and then Head filter is selected, showHeadOnly is true and searchQuery retains cluster code`() {
        val clusterCode = "C101"

        // Click on cluster code
        viewModel.onUdiseClicked(clusterCode)
        assertEquals(clusterCode, viewModel.searchQuery.value)
        assertTrue(viewModel.showAll.value)
        assertFalse(viewModel.showHeadOnly.value)

        // Select Head filter
        viewModel.onShowHeadOnlyChanged(true)
        assertEquals(clusterCode, viewModel.searchQuery.value)
        assertTrue(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showAll.value)
    }

    @Test
    fun `when search query is set for teacher, school name, or code, searchQuery is updated`() {
        val teacherSearch = "Ramesh Kumar"
        viewModel.onSearchQueryChanged(teacherSearch)
        assertEquals(teacherSearch, viewModel.searchQuery.value)

        val schoolSearch = "Primary School Belhar"
        viewModel.onSearchQueryChanged(schoolSearch)
        assertEquals(schoolSearch, viewModel.searchQuery.value)

        val codeSearch = "C101"
        viewModel.onSearchQueryChanged(codeSearch)
        assertEquals(codeSearch, viewModel.searchQuery.value)
    }

    @Test
    fun `when CRC filter is enabled, searchQuery is cleared and showCrcOnly is true`() {
        viewModel.onSearchQueryChanged("test")
        viewModel.onShowCrcOnlyChanged(true)
        assertTrue(viewModel.showCrcOnly.value)
        assertEquals("", viewModel.searchQuery.value)
    }

    @Test
    fun `when second line class filter is toggled while showAll is true, showAll remains true and line 2 filter updates`() {
        viewModel.onShowAllChanged(true)
        assertTrue(viewModel.showAll.value)

        viewModel.onTeacherClassToggled("Primary")

        assertTrue(viewModel.showAll.value)
        assertFalse(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showPinnedOnly.value)
        assertFalse(viewModel.showCrcOnly.value)
        assertEquals(listOf("Primary"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when second line class filter is toggled while showHeadOnly is true, showHeadOnly remains true and line 2 filter updates`() {
        viewModel.onShowHeadOnlyChanged(true)
        assertTrue(viewModel.showHeadOnly.value)

        viewModel.onTeacherClassToggled("Primary")

        assertTrue(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showAll.value)
        assertEquals(listOf("Primary"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when showHeadOnly is deselected while class filter is active, showAll becomes true on line 1`() {
        viewModel.onShowHeadOnlyChanged(true)
        viewModel.onTeacherClassToggled("Primary")
        assertTrue(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showAll.value)

        // Deselect HOS on line 1
        viewModel.onShowHeadOnlyChanged(false)

        assertFalse(viewModel.showHeadOnly.value)
        assertTrue(viewModel.showAll.value)
        assertEquals(listOf("Primary"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when showPinnedOnly is deselected while class filter is active, showAll becomes true on line 1`() {
        viewModel.onShowPinnedOnlyChanged(true)
        viewModel.onTeacherClassToggled("Middle")
        assertTrue(viewModel.showPinnedOnly.value)
        assertFalse(viewModel.showAll.value)

        // Deselect Pinned on line 1
        viewModel.onShowPinnedOnlyChanged(false)

        assertFalse(viewModel.showPinnedOnly.value)
        assertTrue(viewModel.showAll.value)
        assertEquals(listOf("Middle"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when onShowAllChanged is called, showAll is true and second line class filters are preserved`() {
        viewModel.onTeacherClassToggled("Primary")
        viewModel.onTeacherClassToggled("High")
        assertEquals(listOf("Primary", "High"), viewModel.teacherClassFilter.value)

        viewModel.onShowAllChanged(true)

        assertTrue(viewModel.showAll.value)
        assertEquals(listOf("Primary", "High"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when Teacher filter is enabled, showTeacherOnly is true and searchQuery and class filter are retained`() {
        viewModel.onSearchQueryChanged("test teacher")
        viewModel.onTeacherClassToggled("Primary")
        viewModel.onShowTeacherOnlyChanged(true)

        assertTrue(viewModel.showTeacherOnly.value)
        assertFalse(viewModel.showHeadOnly.value)
        assertFalse(viewModel.showPinnedOnly.value)
        assertFalse(viewModel.showCrcOnly.value)
        assertFalse(viewModel.showAll.value)
        assertEquals("test teacher", viewModel.searchQuery.value)
        assertEquals(listOf("Primary"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when Teacher filter is active, class filters Primary, Middle, High can be toggled`() {
        viewModel.onShowTeacherOnlyChanged(true)
        assertTrue(viewModel.showTeacherOnly.value)

        viewModel.onTeacherClassToggled("Primary")
        viewModel.onTeacherClassToggled("Middle")

        assertTrue(viewModel.showTeacherOnly.value)
        assertEquals(listOf("Primary", "Middle"), viewModel.teacherClassFilter.value)
    }

    @Test
    fun `when Teacher filter is deselected, showAll becomes true`() {
        viewModel.onShowTeacherOnlyChanged(true)
        assertTrue(viewModel.showTeacherOnly.value)

        viewModel.onShowTeacherOnlyChanged(false)
        assertFalse(viewModel.showTeacherOnly.value)
        assertTrue(viewModel.showAll.value)
    }

    @Test
    fun `when resetFilters is called, showTeacherOnly is reset to false`() {
        viewModel.onShowTeacherOnlyChanged(true)
        assertTrue(viewModel.showTeacherOnly.value)

        viewModel.resetFilters()

        assertFalse(viewModel.showTeacherOnly.value)
        assertTrue(viewModel.showHeadOnly.value)
    }

    @Test
    fun `when search query is set, search query is updated and retains value`() {
        viewModel.onShowHeadOnlyChanged(true)
        viewModel.onSearchQueryChanged("Belhar")
        assertEquals("Belhar", viewModel.searchQuery.value)
    }

    @Test
    fun `saveSecurityCode trims whitespace from security code`() {
        val codeWithSpaces = "  123456  "
        viewModel.saveSecurityCode(codeWithSpaces)
        // Check that saved code stored in repository is trimmed
        assertEquals("123456", viewModel.getSecurityCode())
    }
}
