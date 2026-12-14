package com.nikhil.belhar

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TeacherRepositoryTest {
    private lateinit var testDispatcher: kotlinx.coroutines.test.TestDispatcher
    private val context = mockk<Context>(relaxed = true)
    private val teacherDao = mockk<TeacherDao>(relaxed = true)
    private val schoolDao = mockk<SchoolDao>(relaxed = true)
    private val clusterDao = mockk<ClusterDao>(relaxed = true)
    private val apiService = mockk<BelharApiService>(relaxed = true)
    private val gitHubVersionService = mockk<GitHubVersionService>(relaxed = true)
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

        coEvery { apiService.fetchTeachers() } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchExclamationTeachers() } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchPrivateTeachers() } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchSchools() } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchPrivateSchools() } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchClusters() } returns ApiResponse("SUCCESS")

        repository = TeacherRepository(context, teacherDao, schoolDao, clusterDao, apiService, gitHubVersionService)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        io.mockk.unmockkStatic(android.os.Looper::class)
    }

    @Test
    fun `when updating teacher to head, other heads for same UDISE are cleared`() = runTest {
        // Given
        val udise = "12345"
        val existingHead = Teacher(
            id = "old_hm",
            name = "Old HM",
            mobile = 9876543210L,
            schoolName = "School A",
            udise = udise,
            teacherClass = "Primary",
            headOfSchool = true
        )
        
        coEvery { teacherDao.getByUdise(udise) } returns listOf(existingHead)
        coEvery { apiService.updateTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchPrivateTeachers() } returns ApiResponse("SUCCESS")

        // When
        repository.updateTeacher("new_hm", "New HM", 1234567890L, "School A", udise, "Primary", true)

        // Then
        // Verify other HM was updated on server to NO
        coVerify {
            apiService.updateTeacher(
                code = any(),
                id = "old_hm",
                name = "Old HM",
                mobile = 9876543210L,
                school = "School A",
                udise = udise,
                type = "Primary",
                head = "Teacher"
            )
        }
        // Verify other HM was updated locally to false
        coVerify {
            teacherDao.update(match { it.id == "old_hm" && !it.headOfSchool })
        }
    }

    @Test
    fun `when updating teacher to head, existing non-teacher head for same UDISE is cleared via updateNotTeacher`() = runTest {
        // Given
        val udise = "12345"
        val existingNotTeacherHead = Teacher(
            id = "old_sevak",
            name = "Old Shiksha Sevak",
            mobile = 9876543219L,
            schoolName = "School A",
            udise = udise,
            teacherClass = "!Teacher:Primary",
            headOfSchool = true
        )

        coEvery { teacherDao.getByUdise(udise) } returns listOf(existingNotTeacherHead)
        coEvery { apiService.updateNotTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS")
        coEvery { apiService.updateTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchPrivateTeachers() } returns ApiResponse("SUCCESS")

        // When
        repository.updateTeacher("new_hm", "New HM", 1234567890L, "School A", udise, "Primary", true)

        // Then
        // Verify non-teacher HM was updated on server via updateNotTeacher
        coVerify {
            apiService.updateNotTeacher(
                code = any(),
                id = "old_sevak",
                name = "Old Shiksha Sevak",
                mobile = 9876543219L,
                school = "School A",
                udise = udise,
                type = "Primary",
                head = "Shiksha Sevak"
            )
        }
        // Verify non-teacher HM was updated locally to false
        coVerify {
            teacherDao.update(match { it.id == "old_sevak" && !it.headOfSchool })
        }
    }

    @Test
    fun `when updateCluster is called, apiService updateCluster and fetchClusters are invoked`() = runTest {
        // Given
        val clusterCode = "C101"
        val taggedUdise = "12345678"
        coEvery { apiService.updateCluster(any(), any(), any()) } returns ApiResponse("SUCCESS")
        coEvery { apiService.fetchClusters() } returns ApiResponse("SUCCESS", ALL_DATA = listOf(listOf("C101", "Cluster 1", taggedUdise)))

        // When
        repository.updateCluster(clusterCode, taggedUdise)

        // Then
        coVerify {
            apiService.updateCluster(
                securityCode = any(),
                clusterCode = clusterCode,
                taggedUdise = taggedUdise
            )
        }
        coVerify {
            apiService.fetchClusters()
        }
    }

    @Test
    fun `when reloadSchools is called, school clusterCode, clusterName, latitude, and longitude are parsed and saved`() = runTest {
        // Given
        val mockData = listOf(
            listOf("10101", "Middle School A", "Middle", "C101", "CRC Cluster Alpha", 24.88667, 86.54461)
        )
        coEvery { apiService.fetchSchools() } returns ApiResponse("SUCCESS", ALL_DATA = mockData)

        // When
        repository.reloadSchools()

        // Then
        coVerify {
            schoolDao.insertAll(match { list ->
                list.size == 1 &&
                        list[0].udise == "10101" &&
                        list[0].schoolName == "Middle School A" &&
                        list[0].schoolType == "Middle" &&
                        list[0].clusterCode == "C101" &&
                        list[0].clusterName == "CRC Cluster Alpha" &&
                        list[0].latitude == 24.88667 &&
                        list[0].longitude == 86.54461
            })
        }
    }

    @Test
    fun `when reloadTeachers is called, both HEAD and IN-CHARGE HEAD set headOfSchool true but only HEAD sets isFullHead true`() = runTest {
        // Given
        val mockTeacherData = listOf(
            listOf("2026-12-08", "T101", "Teacher YES", 9876543210L, "School A", "101", "PRIMARY", "YES"),
            listOf("2026-12-08", "T102", "Teacher HEAD", 9876543211L, "School B", "102", "MIDDLE", "HEAD"),
            listOf("2026-12-08", "T103", "Teacher IN-CHARGE", 9876543212L, "School C", "103", "PRIMARY", "IN-CHARGE HEAD")
        )
        coEvery { apiService.fetchTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockTeacherData)
        coEvery { teacherDao.getAll() } returns kotlinx.coroutines.flow.flowOf(emptyList())

        // When
        repository.reloadTeachers()

        // Then
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 3 &&
                        list[0].id == "T101" && list[0].headOfSchool && !list[0].isFullHead &&
                        list[1].id == "T102" && list[1].headOfSchool && list[1].isFullHead &&
                        list[2].id == "T103" && list[2].headOfSchool && !list[2].isFullHead
            })
        }
    }

    @Test
    fun `when reloadTeachers is called with duplicate IDs across different UDISEs, all entries are saved`() = runTest {
        // Given
        val mockTeacherData = listOf(
            listOf("2026-12-08", "2321502100103", "ANNAPURNA KUMARI", 9570371884L, "MS MATIHANI", "10232814001", "MIDDLE", "IN-CHARGE HEAD"),
            listOf("2026-12-08", "2321502100103", "ANNAPURNA KUMARI", 9570371884L, "UCHCHA MADHAYMIK VIDYALAY GHORBAHIYAR", "10232814006", "HIGH", "IN-CHARGE HEAD")
        )
        coEvery { apiService.fetchTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockTeacherData)
        coEvery { teacherDao.getAll() } returns kotlinx.coroutines.flow.flowOf(emptyList())

        // When
        repository.reloadTeachers()

        // Then
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 2 &&
                        list[0].id == "2321502100103" && list[0].udise == "10232814001" &&
                        list[1].id == "2321502100103" && list[1].udise == "10232814006"
            })
        }
    }

    @Test
    fun `when fetchPrivateSchools is called, private school entries are correctly parsed and returned`() = runTest {
        // Given
        val mockPrivateData = listOf(
            listOf("10232800408", "BLUE DIAMOND PUBLIC SCHOOL", "", "")
        )
        coEvery { apiService.fetchPrivateSchools() } returns ApiResponse("SUCCESS", ALL_DATA = mockPrivateData)

        // When
        val result = repository.fetchPrivateSchools()

        // Then
        org.junit.Assert.assertEquals(1, result.size)
        org.junit.Assert.assertEquals("10232800408", result[0].udise)
        org.junit.Assert.assertEquals("BLUE DIAMOND PUBLIC SCHOOL", result[0].schoolName)
        org.junit.Assert.assertEquals("PRIVATE", result[0].schoolType)
    }

    @Test
    fun `when addTeacher is called with Primary type, addTeacher API is invoked with Primary type`() = runTest {
        // Given
        coEvery { apiService.addTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS", ID = "PR101")

        // When
        repository.addTeacher("Primary Teacher", 9876543210L, "Primary School A", "10001", "Primary", false)

        // Then
        coVerify {
            apiService.addTeacher(
                code = any(),
                name = "Primary Teacher",
                mobile = 9876543210L,
                school = "Primary School A",
                udise = "10001",
                type = "Primary",
                head = "Teacher",
                date = any()
            )
        }
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 1 && list[0].id == "PR101" && list[0].teacherClass == "Primary"
            })
        }
    }

    @Test
    fun `when addTeacher is called with Middle type, addTeacher API is invoked with Middle type`() = runTest {
        // Given
        coEvery { apiService.addTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS", ID = "MD101")

        // When
        repository.addTeacher("Middle Teacher", 9876543211L, "Middle School B", "10002", "Middle", false)

        // Then
        coVerify {
            apiService.addTeacher(
                code = any(),
                name = "Middle Teacher",
                mobile = 9876543211L,
                school = "Middle School B",
                udise = "10002",
                type = "Middle",
                head = "Teacher",
                date = any()
            )
        }
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 1 && list[0].id == "MD101" && list[0].teacherClass == "Middle"
            })
        }
    }

    @Test
    fun `when addTeacher is called with High type, addTeacher API is invoked with High type`() = runTest {
        // Given
        coEvery { apiService.addTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS", ID = "HG101")

        // When
        repository.addTeacher("High Teacher", 9876543212L, "High School C", "10003", "High", false)

        // Then
        coVerify {
            apiService.addTeacher(
                code = any(),
                name = "High Teacher",
                mobile = 9876543212L,
                school = "High School C",
                udise = "10003",
                type = "High",
                head = "Teacher",
                date = any()
            )
        }
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 1 && list[0].id == "HG101" && list[0].teacherClass == "High"
            })
        }
    }

    @Test
    fun `when addTeacher is called with Private type, addPrivateTeacher API is invoked with empty type string`() = runTest {
        // Given
        coEvery { apiService.addPrivateTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS", ID = "P101")

        // When
        repository.addTeacher("John Private", 9876543210L, "Private Academy", "10999", "Private", false)

        // Then
        coVerify {
            apiService.addPrivateTeacher(
                code = any(),
                name = "John Private",
                mobile = 9876543210L,
                school = "Private Academy",
                udise = "10999",
                type = "",
                head = "Teacher",
                date = any()
            )
        }
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 1 && list[0].id == "P101" && list[0].teacherClass == "Private"
            })
        }
    }

    @Test
    fun `when addTeacher is called with NotTeacher type, addNotTeacher API is invoked with stripped type`() = runTest {
        // Given
        coEvery { apiService.addNotTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS", ID = "NT101")

        // When
        repository.addTeacher("Shiksha Sevak 1", 9876543219L, "Primary School A", "10001", "!Teacher:Primary", "Shiksha Sevak")

        // Then
        coVerify {
            apiService.addNotTeacher(
                code = any(),
                name = "Shiksha Sevak 1",
                mobile = 9876543219L,
                school = "Primary School A",
                udise = "10001",
                type = "Primary",
                head = "Shiksha Sevak",
                date = any()
            )
        }
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 1 && list[0].id == "NT101" && list[0].teacherClass == "!Teacher:Primary"
            })
        }
    }

    @Test
    fun `when updateTeacher is called with Private type, updatePrivateTeacher API is invoked with empty type string`() = runTest {
        // Given
        coEvery { apiService.updatePrivateTeacher(any(), any(), any(), any(), any(), any(), any(), any()) } returns ApiResponse("SUCCESS")

        // When
        repository.updateTeacher("P101", "John Private Updated", 9876543210L, "Private Academy", "10999", "Private", false)

        // Then
        coVerify {
            apiService.updatePrivateTeacher(
                code = any(),
                id = "P101",
                name = "John Private Updated",
                mobile = 9876543210L,
                school = "Private Academy",
                udise = "10999",
                type = "",
                head = "Teacher"
            )
        }
    }

    @Test
    fun `when reloadTeachers is called, both read_teacher and read_private data are merged and saved`() = runTest {
        // Given
        val mockTeacherData = listOf(
            listOf("2026-12-08", "T101", "Govt Teacher", 9876543210L, "School A", "101", "PRIMARY", "NO")
        )
        val mockPrivateTeacherData = listOf(
            listOf("2026-12-08", "P101", "Private Teacher", 9876543211L, "Private School B", "102", "PRIVATE", "NO")
        )
        coEvery { apiService.fetchTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockTeacherData)
        coEvery { apiService.fetchPrivateTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockPrivateTeacherData)
        coEvery { teacherDao.getAll() } returns kotlinx.coroutines.flow.flowOf(emptyList())

        // When
        repository.reloadTeachers()

        // Then
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 2 &&
                        list[0].id == "T101" && list[0].teacherClass == "PRIMARY" &&
                        list[1].id == "P101" && list[1].teacherClass == "Private"
            })
        }
    }

    @Test
    fun `when reloadTeachers is called with blank class for private teacher, teacherClass is set to Private`() = runTest {
        // Given
        val mockTeacherData = listOf(
            listOf("2026-12-08", "T101", "Govt Teacher", 9876543210L, "School A", "101", "PRIMARY", "NO")
        )
        val mockPrivateTeacherData = listOf(
            listOf("2026-12-08", "P101", "Private Teacher", 9876543211L, "Private School B", "102", "", "NO")
        )
        coEvery { apiService.fetchTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockTeacherData)
        coEvery { apiService.fetchPrivateTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockPrivateTeacherData)
        coEvery { teacherDao.getAll() } returns kotlinx.coroutines.flow.flowOf(emptyList())

        // When
        repository.reloadTeachers()

        // Then
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 2 &&
                        list[0].id == "T101" && list[0].teacherClass == "PRIMARY" &&
                        list[1].id == "P101" && list[1].teacherClass == "Private"
            })
        }
    }

    @Test
    fun `when reloadTeachers is called with exclamation teacher having Clerk head string, teacherClass preserves clerk tag`() = runTest {
        // Given
        val mockTeacherData = listOf(
            listOf("2026-12-08", "T101", "Govt Teacher", 9876543210L, "School A", "101", "PRIMARY", "NO")
        )
        val mockExclamationData = listOf(
            listOf("2026-12-08", "NT101", "Clerk Staff", 9876543215L, "School A", "101", "Primary", "Clerk")
        )
        coEvery { apiService.fetchTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockTeacherData)
        coEvery { apiService.fetchExclamationTeachers() } returns ApiResponse("SUCCESS", ALL_DATA = mockExclamationData)
        coEvery { teacherDao.getAll() } returns kotlinx.coroutines.flow.flowOf(emptyList())

        // When
        repository.reloadTeachers()

        // Then
        coVerify {
            teacherDao.insertAll(match { list ->
                list.size == 2 &&
                        list[1].id == "NT101" && list[1].teacherClass == "!Teacher:Primary:clerk"
            })
        }
    }

    @Test
    fun `checkAppUpdate returns ForceUpdateRequired when installed version is lower than min_version_code`() = runTest {
        // Given
        val config = GitHubVersionConfig(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            minVersionCode = 2,
            forceUpdate = true
        )
        coEvery { gitHubVersionService.fetchVersionConfigMaster() } returns config

        // When
        val status = repository.checkAppUpdate(installedVersionCode = 1)

        // Then
        org.junit.Assert.assertTrue(status is AppUpdateStatus.ForceUpdateRequired)
        val info = (status as AppUpdateStatus.ForceUpdateRequired).info
        org.junit.Assert.assertEquals(2, info.latestVersionCode)
        org.junit.Assert.assertEquals("1.1", info.latestVersionName)
    }

    @Test
    fun `checkAppUpdate returns OptionalUpdateAvailable when installed version is lower than latest but forceUpdate is false`() = runTest {
        // Given
        val config = GitHubVersionConfig(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            minVersionCode = 1,
            forceUpdate = false
        )
        coEvery { gitHubVersionService.fetchVersionConfigMaster() } returns config

        // When
        val status = repository.checkAppUpdate(installedVersionCode = 1)

        // Then
        org.junit.Assert.assertTrue(status is AppUpdateStatus.OptionalUpdateAvailable)
    }

    @Test
    fun `checkAppUpdate returns UpToDate when installed version equals latest version`() = runTest {
        // Given
        val config = GitHubVersionConfig(
            latestVersionCode = 2,
            latestVersionName = "1.1",
            minVersionCode = 1,
            forceUpdate = false
        )
        coEvery { gitHubVersionService.fetchVersionConfigMaster() } returns config

        // When
        val status = repository.checkAppUpdate(installedVersionCode = 2)

        // Then
        org.junit.Assert.assertTrue(status is AppUpdateStatus.UpToDate)
    }
}
