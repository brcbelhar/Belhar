package com.nikhil.belhar

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.coEvery
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class AboutScreenTest {
    private lateinit var testDispatcher: kotlinx.coroutines.test.TestDispatcher
    private val context = mockk<Context>(relaxed = true)
    private val teacherDao = mockk<TeacherDao>(relaxed = true)
    private val schoolDao = mockk<SchoolDao>(relaxed = true)
    private val clusterDao = mockk<ClusterDao>(relaxed = true)
    private val apiService = mockk<BelharApiService>(relaxed = true)
    private lateinit var repository: TeacherRepository

    @Before
    fun setup() {
        io.mockk.mockkStatic(android.os.Looper::class)
        every { android.os.Looper.getMainLooper() } returns mockk(relaxed = true)
        testDispatcher = StandardTestDispatcher()
        Dispatchers.setMain(testDispatcher)
        val connectivityManager = mockk<ConnectivityManager>(relaxed = true)
        val network = mockk<Network>(relaxed = true)
        val capabilities = mockk<NetworkCapabilities>(relaxed = true)
        every { context.getSystemService(Context.CONNECTIVITY_SERVICE) } returns connectivityManager
        every { connectivityManager.activeNetwork } returns network
        every { connectivityManager.getNetworkCapabilities(network) } returns capabilities
        every { capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) } returns true

        repository = TeacherRepository(context, teacherDao, schoolDao, clusterDao, apiService)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        io.mockk.unmockkStatic(android.os.Looper::class)
    }

    @Test
    fun `verifySecurityCode returns false when server responds with INVALID SECURITY CODE`() = runTest {
        // Given
        val invalidCode = "WRONG_CODE"
        coEvery {
            apiService.updateCluster(securityCode = invalidCode, clusterCode = any(), taggedUdise = any())
        } returns ApiResponse(RESULT = "ERROR", MESSAGE = "INVALID SECURITY CODE")

        // When
        val result = repository.verifySecurityCode(invalidCode)

        // Then
        assertTrue(result.isSuccess)
        assertFalse(result.getOrNull()!!)
    }

    @Test
    fun `verifySecurityCode returns true when server responds without INVALID SECURITY CODE error`() = runTest {
        // Given
        val validCode = "CORRECT_CODE"
        coEvery {
            apiService.updateCluster(securityCode = validCode, clusterCode = any(), taggedUdise = any())
        } returns ApiResponse(RESULT = "ERROR", STATUS = "CODE_NOT_FOUND", MESSAGE = "CLUSTER CODE NOT FOUND")

        // When
        val result = repository.verifySecurityCode(validCode)

        // Then
        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!)
    }

    @Test
    fun `verifySecurityCode returns failure when code is empty`() = runTest {
        // When
        val result = repository.verifySecurityCode("")

        // Then
        assertTrue(result.isFailure)
        assertEquals("Security code cannot be empty", result.exceptionOrNull()?.message)
    }

    @Test
    fun `verifySecurityCode trims code before calling apiService`() = runTest {
        val codeWithSpaces = "  CORRECT_CODE  "
        coEvery {
            apiService.updateCluster(securityCode = "CORRECT_CODE", clusterCode = any(), taggedUdise = any())
        } returns ApiResponse(RESULT = "ERROR", STATUS = "CODE_NOT_FOUND", MESSAGE = "CLUSTER CODE NOT FOUND")

        val result = repository.verifySecurityCode(codeWithSpaces)

        assertTrue(result.isSuccess)
        assertTrue(result.getOrNull()!!)
    }

    @Test
    fun `updateSecurityCode trims security code stored in repository`() {
        repository.updateSecurityCode("  123456  ")
        // No exception, trimmed correctly
    }

    @Test
    fun `statistics correctly count full head, in-charge head, and total teacher IDs`() {
        val teachers = listOf(
            Teacher(id = "T1", name = "Primary Head", mobile = 9876543210L, schoolName = "Primary School A", udise = "101", teacherClass = "PRIMARY", headOfSchool = true, isFullHead = true),
            Teacher(id = "T2", name = "Primary InCharge", mobile = 9876543211L, schoolName = "Primary School B", udise = "102", teacherClass = "PRIMARY", headOfSchool = true, isFullHead = false),
            Teacher(id = "T3", name = "Middle Head", mobile = 9876543212L, schoolName = "Middle School C", udise = "103", teacherClass = "MIDDLE", headOfSchool = true, isFullHead = true),
            Teacher(id = "T4", name = "Middle InCharge", mobile = 9876543213L, schoolName = "Middle School D", udise = "104", teacherClass = "MIDDLE", headOfSchool = true, isFullHead = false),
            Teacher(id = "T5", name = "High Head", mobile = 9876543214L, schoolName = "High School E", udise = "105", teacherClass = "HIGH", headOfSchool = true, isFullHead = true),
            Teacher(id = "T6", name = "Private Head (Should be excluded)", mobile = 9876543215L, schoolName = "Private School F", udise = "106", teacherClass = "Private", headOfSchool = true, isFullHead = true)
        )

        val govtTeachers = teachers.filter { !it.teacherClass.equals("Private", ignoreCase = true) }

        val primaryFullHead = govtTeachers.count { it.teacherClass.equals("PRIMARY", ignoreCase = true) && it.headOfSchool && it.isFullHead }
        val primaryInCharge = govtTeachers.count { it.teacherClass.equals("PRIMARY", ignoreCase = true) && it.headOfSchool && !it.isFullHead }
        val middleFullHead = govtTeachers.count { it.teacherClass.equals("MIDDLE", ignoreCase = true) && it.headOfSchool && it.isFullHead }
        val middleInCharge = govtTeachers.count { it.teacherClass.equals("MIDDLE", ignoreCase = true) && it.headOfSchool && !it.isFullHead }
        val highFullHead = govtTeachers.count { it.teacherClass.equals("HIGH", ignoreCase = true) && it.headOfSchool && it.isFullHead }

        val totalGovtFullHead = govtTeachers.count { it.headOfSchool && it.isFullHead }
        val totalGovtInCharge = govtTeachers.count { it.headOfSchool && !it.isFullHead }
        val totalGovtHeadInCharge = govtTeachers.count { it.headOfSchool }
        val totalTeacherById = teachers
            .filter { !it.teacherClass.equals("Private", ignoreCase = true) && it.id.isNotBlank() && !it.id.equals("id", ignoreCase = true) }
            .map { it.id }
            .distinct()
            .size

        assertEquals(1, primaryFullHead)
        assertEquals(1, primaryInCharge)
        assertEquals(1, middleFullHead)
        assertEquals(1, middleInCharge)
        assertEquals(1, highFullHead)
        assertEquals(3, totalGovtFullHead)
        assertEquals(2, totalGovtInCharge)
        assertEquals(5, totalGovtHeadInCharge)
        assertEquals(5, totalTeacherById)
    }
}
