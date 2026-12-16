package com.nikhil.belhar

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

object AboutRoute {
    const val ROUTE = "about"
}

private fun isSchoolCategory(schoolType: String, category: String): Boolean {
    val actual = schoolType.trim().lowercase()
    val target = category.trim().lowercase()
    if (actual.isEmpty()) return false
    if (actual == target || actual.contains(target)) return true

    return when (target) {
        "primary" -> actual.contains("p.s") || actual.contains("ps") || actual.contains("pratmik") || actual.contains("1-5") || actual.contains("1 to 5")
        "middle" -> actual.contains("m.s") || actual.contains("ms") || actual.contains("madhyamik") || actual.contains("6-8") || actual.contains("6 to 8")
        "high" -> actual.contains("h.s") || actual.contains("hs") || actual.contains("uchcha") || actual.contains("9-10") || actual.contains("10-12")
        else -> false
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    navController: NavController,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val allTeachers by viewModel.allTeachers.collectAsStateWithLifecycle()
    val allSchools by viewModel.schools.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var securityCodeInput by remember { mutableStateOf(viewModel.getSecurityCode()) }
    var isCodeVisible by remember { mutableStateOf(false) }
    var isVerifying by remember { mutableStateOf(false) }
    var verificationStatus by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var expandedSectionTitle by remember { mutableStateOf<String?>("App Version & Updates") }
    val toggleSection = { title: String ->
        expandedSectionTitle = if (expandedSectionTitle == title) null else title
    }

    // Auto-reload data from Google Sheets when About Screen opens
    LaunchedEffect(Unit) {
        viewModel.reloadAll()
    }

    // Comprehensive School & Teacher Statistics Calculations
    val stats by remember(allSchools, allTeachers) {
        derivedStateOf {
            // Map of UDISE to School Type/Category
            val schoolMap = mutableMapOf<String, String>()

            allSchools.forEach { school ->
                if (school.udise.isNotBlank()) {
                    schoolMap[school.udise] = school.schoolType
                }
            }

            // Derive type for any missing school UDISE from teachers
            allTeachers.forEach { teacher ->
                if (teacher.udise.isNotBlank() && !schoolMap.containsKey(teacher.udise)) {
                    schoolMap[teacher.udise] = teacher.teacherClass
                }
            }

            val privateSchoolUdises = schoolMap.filter {
                it.value.equals("PRIVATE", ignoreCase = true) || it.value.equals("Private", ignoreCase = true)
            }.keys

            val govtSchoolEntries = schoolMap.filter { it.key !in privateSchoolUdises }

            var primaryGovtCount = 0
            var middleGovtCount = 0
            var highGovtCount = 0
            var otherGovtCount = 0

            govtSchoolEntries.values.forEach { type ->
                when {
                    isSchoolCategory(type, "primary") -> primaryGovtCount++
                    isSchoolCategory(type, "middle") -> middleGovtCount++
                    isSchoolCategory(type, "high") -> highGovtCount++
                    else -> otherGovtCount++
                }
            }

            val totalGovtCount = govtSchoolEntries.size
            val totalPrivateCount = privateSchoolUdises.size

            // Government Head & In-Charge calculations (strictly excluding Private teachers)
            var primaryFullHead = 0
            var primaryInCharge = 0
            var middleFullHead = 0
            var middleInCharge = 0
            var highFullHead = 0
            var highInCharge = 0
            var otherFullHead = 0
            var otherInCharge = 0

            allTeachers.forEach { teacher ->
                val isPrivate = teacher.teacherClass.equals("Private", ignoreCase = true) ||
                        (teacher.udise.isNotBlank() && privateSchoolUdises.contains(teacher.udise))

                if (!isPrivate && teacher.headOfSchool) {
                    val schoolType = schoolMap[teacher.udise] ?: teacher.teacherClass
                    val isPrimary = isSchoolCategory(teacher.teacherClass, "primary") || isSchoolCategory(schoolType, "primary")
                    val isMiddle = isSchoolCategory(teacher.teacherClass, "middle") || isSchoolCategory(schoolType, "middle")
                    val isHigh = isSchoolCategory(teacher.teacherClass, "high") || isSchoolCategory(schoolType, "high")

                    if (teacher.isFullHead) {
                        when {
                            isPrimary -> primaryFullHead++
                            isMiddle -> middleFullHead++
                            isHigh -> highFullHead++
                            else -> otherFullHead++
                        }
                    } else {
                        when {
                            isPrimary -> primaryInCharge++
                            isMiddle -> middleInCharge++
                            isHigh -> highInCharge++
                            else -> otherInCharge++
                        }
                    }
                }
            }

            val totalGovtFullHead = primaryFullHead + middleFullHead + highFullHead + otherFullHead
            val totalGovtInCharge = primaryInCharge + middleInCharge + highInCharge + otherInCharge
            val totalGovtHeadInCharge = totalGovtFullHead + totalGovtInCharge

            val govtTeacherUniqueIds = allTeachers
                .filter { !it.teacherClass.startsWith("!Teacher", ignoreCase = true) && !it.teacherClass.equals("Private", ignoreCase = true) && it.id.isNotBlank() && !it.id.equals("id", ignoreCase = true) }
                .map { it.id }
                .distinct()
                .size

            val nonTeacherUniqueIds = allTeachers
                .filter { it.teacherClass.startsWith("!Teacher", ignoreCase = true) && it.id.isNotBlank() && !it.id.equals("id", ignoreCase = true) }
                .map { it.id }
                .distinct()
                .size

            val privateTeacherUniqueIds = allTeachers
                .filter { it.teacherClass.equals("Private", ignoreCase = true) && it.id.isNotBlank() && !it.id.equals("id", ignoreCase = true) }
                .map { it.id }
                .distinct()
                .size

            val totalUniqueTeacherIds = allTeachers
                .filter { it.id.isNotBlank() && !it.id.equals("id", ignoreCase = true) }
                .map { it.id }
                .distinct()
                .size

            AboutStats(
                primaryGovt = primaryGovtCount,
                middleGovt = middleGovtCount,
                highGovt = highGovtCount,
                otherGovt = if (otherGovtCount > 0) otherGovtCount else 0,
                totalGovt = totalGovtCount,
                totalPrivate = totalPrivateCount,
                primaryFullHead = primaryFullHead,
                primaryInCharge = primaryInCharge,
                middleFullHead = middleFullHead,
                middleInCharge = middleInCharge,
                highFullHead = highFullHead,
                highInCharge = highInCharge,
                otherFullHead = otherFullHead,
                otherInCharge = otherInCharge,
                totalGovtFullHead = totalGovtFullHead,
                totalGovtInCharge = totalGovtInCharge,
                totalGovtHeadInCharge = totalGovtHeadInCharge,
                govtTeacherUniqueIds = govtTeacherUniqueIds,
                nonTeacherUniqueIds = nonTeacherUniqueIds,
                privateTeacherUniqueIds = privateTeacherUniqueIds,
                totalUniqueTeacherIds = totalUniqueTeacherIds
            )
        }
    }

    val isRefreshing = uiState is TeacherListUiState.Loading

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About & Statistics") },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                    actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.reloadAll() },
                        enabled = !isRefreshing
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh from Sheets")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            PullToRefreshBox(
                isRefreshing = isRefreshing,
                onRefresh = { viewModel.reloadAll() },
                modifier = Modifier.fillMaxSize()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // 1. Developer Details Card
                    SectionCard(
                        title = "Developer Details",
                        icon = Icons.Default.Person,
                        isExpanded = expandedSectionTitle == "Developer Details",
                        onToggle = { toggleSection("Developer Details") }
                    ) {
                        InfoRow(label = "Developer Name", value = "NIKHIL SAURAV", isBoldValue = true)
                        InfoRow(label = "Designation / Role", value = "ICT Co-ordinator in BRC Belhar")
                        InfoRow(label = "App Name", value = "Belhar Teacher & School Info System")
                    }

                    // 2. App Version & Updates Card
                    val appUpdateStatus by viewModel.appUpdateStatus.collectAsStateWithLifecycle()
                    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
                    val isDownloading by viewModel.isDownloading.collectAsStateWithLifecycle()
                    val downloadError by viewModel.downloadError.collectAsStateWithLifecycle()

                    SectionCard(
                        title = "App Version & Updates",
                        icon = Icons.Default.SystemUpdate,
                        isExpanded = expandedSectionTitle == "App Version & Updates",
                        onToggle = { toggleSection("App Version & Updates") }
                    ) {
                        InfoRow(
                            label = "Installed App Version",
                            value = "v${viewModel.getInstalledVersionName()} (Build ${viewModel.getInstalledVersionCode()})",
                            isBoldValue = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        val updateInfoToDownload = when (val status = appUpdateStatus) {
                            is AppUpdateStatus.Checking -> {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Checking for updates from GitHub...", style = MaterialTheme.typography.bodyMedium)
                                }
                                null
                            }
                            is AppUpdateStatus.UpToDate -> {
                                Text(
                                    "App is up to date!",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                null
                            }
                            is AppUpdateStatus.Error -> {
                                Text(
                                    "Status: ${status.message}",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                null
                            }
                            is AppUpdateStatus.OptionalUpdateAvailable -> {
                                Text(
                                    "New Version Available: v${status.info.latestVersionName}",
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                status.info
                            }
                            is AppUpdateStatus.ForceUpdateRequired -> {
                                Text(
                                    "Mandatory Update Required: v${status.info.latestVersionName}",
                                    color = MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.bodyMedium
                                )
                                status.info
                            }
                            else -> null
                        }

                        if (isDownloading) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { downloadProgress / 100f },
                                modifier = Modifier.fillMaxWidth().height(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Downloading update from GitHub... $downloadProgress%",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        } else {
                            downloadError?.let { err ->
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Download Error: $err",
                                    color = MaterialTheme.colorScheme.error,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        if (updateInfoToDownload != null && !isDownloading) {
                            Button(
                                onClick = {
                                    if (!AppUpdateDownloader.canInstallApks(context)) {
                                        AppUpdateDownloader.openInstallPermissionSettings(context)
                                    } else {
                                        viewModel.startApkDownload(context, updateInfoToDownload.apkUrl)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(if (!AppUpdateDownloader.canInstallApks(context)) "Allow Installation & Download Update" else "Download & Install v${updateInfoToDownload.latestVersionName}")
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                        }

                        OutlinedButton(
                            onClick = { viewModel.checkForUpdates(isManualCheck = true) },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = !isDownloading
                        ) {
                            Text("Check for Updates")
                        }
                    }

                    // 3. Card Color Information Card
                    SectionCard(
                        title = "Card Color Information",
                        icon = Icons.Default.Palette,
                        isExpanded = expandedSectionTitle == "Card Color Information",
                        onToggle = { toggleSection("Card Color Information") }
                    ) {
                        Text(
                            text = "Staff list cards are color-coded to highlight roles and status:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        ColorInfoRow(
                            color = Color(0xFFA5D6A7),
                            title = "Light Green",
                            description = "Govt Head / In-Charge Head tagged to CRC Cluster"
                        )
                        ColorInfoRow(
                            color = Color(0xFFFFA500),
                            title = "Orange",
                            description = "Govt Head / In-Charge Head not tagged to CRC Cluster"
                        )
                        ColorInfoRow(
                            color = Color(0xFFBBDEFB),
                            title = "Light Blue",
                            description = "Private School Head / In-Charge Head"
                        )
                        ColorInfoRow(
                            color = Color(0xFFFFCDD2),
                            title = "Light Red",
                            description = "Non-Teacher Staff (!Teacher cards: Shiksha Sevak, Clerk, etc.)"
                        )
                        ColorInfoRow(
                            color = MaterialTheme.colorScheme.surface,
                            title = "Default (White / Surface)",
                            description = "Regular Government and Private Teachers",
                            showBorder = true
                        )
                    }

                    // 4. Government Schools Statistics Card
                    SectionCard(
                        title = "Government Schools Statistics",
                        icon = Icons.Default.School,
                        isExpanded = expandedSectionTitle == "Government Schools Statistics",
                        onToggle = { toggleSection("Government Schools Statistics") }
                    ) {
                        InfoRow(label = "Primary Government Schools", value = "${stats.primaryGovt}")
                        InfoRow(label = "Middle Government Schools", value = "${stats.middleGovt}")
                        InfoRow(label = "High Government Schools", value = "${stats.highGovt}")
                        if (stats.otherGovt > 0) {
                            InfoRow(label = "Other Government Schools", value = "${stats.otherGovt}")
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        InfoRow(label = "Total Government Schools", value = "${stats.totalGovt}", isBoldValue = true)
                    }

                    // 5. Private Schools Statistics Card
                    SectionCard(
                        title = "Private Schools Statistics",
                        icon = Icons.Default.School,
                        isExpanded = expandedSectionTitle == "Private Schools Statistics",
                        onToggle = { toggleSection("Private Schools Statistics") }
                    ) {
                        InfoRow(label = "Total Private Schools", value = "${stats.totalPrivate}", isBoldValue = true)
                    }

                    // 6. Head & In-Charge Statistics Card (Government Schools)
                    SectionCard(
                        title = "Head & In-Charge Statistics (Govt)",
                        icon = Icons.Default.SupervisorAccount,
                        isExpanded = expandedSectionTitle == "Head & In-Charge Statistics (Govt)",
                        onToggle = { toggleSection("Head & In-Charge Statistics (Govt)") }
                    ) {
                        Text(
                            text = "Primary Government Schools:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        InfoRow(label = "  • Primary Head (HM)", value = "${stats.primaryFullHead}")
                        InfoRow(label = "  • Primary In-Charge Head", value = "${stats.primaryInCharge}")
                        InfoRow(label = "  • Total Primary Head/In-Charge", value = "${stats.primaryFullHead + stats.primaryInCharge}", isBoldValue = true)

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Middle Government Schools:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        InfoRow(label = "  • Middle Head (HM)", value = "${stats.middleFullHead}")
                        InfoRow(label = "  • Middle In-Charge Head", value = "${stats.middleInCharge}")
                        InfoRow(label = "  • Total Middle Head/In-Charge", value = "${stats.middleFullHead + stats.middleInCharge}", isBoldValue = true)

                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "High Government Schools:",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        InfoRow(label = "  • High Head (HM)", value = "${stats.highFullHead}")
                        InfoRow(label = "  • High In-Charge Head", value = "${stats.highInCharge}")
                        InfoRow(label = "  • Total High Head/In-Charge", value = "${stats.highFullHead + stats.highInCharge}", isBoldValue = true)

                        if (stats.otherFullHead + stats.otherInCharge > 0) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Other Government Schools:",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                            InfoRow(label = "  • Other Head (HM)", value = "${stats.otherFullHead}")
                            InfoRow(label = "  • Other In-Charge Head", value = "${stats.otherInCharge}")
                        }

                        HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                        InfoRow(label = "Total Govt Full Head (HM)", value = "${stats.totalGovtFullHead}")
                        InfoRow(label = "Total Govt In-Charge Head", value = "${stats.totalGovtInCharge}")
                        InfoRow(label = "Total Govt Head / In-Charge Combined", value = "${stats.totalGovtHeadInCharge}", isBoldValue = true)
                    }

                    // 7. Staff & Teacher Statistics Card (Unique IDs)
                    SectionCard(
                        title = "Staff & Teacher Statistics (Unique IDs)",
                        icon = Icons.Default.Code,
                        isExpanded = expandedSectionTitle == "Staff & Teacher Statistics (Unique IDs)",
                        onToggle = { toggleSection("Staff & Teacher Statistics (Unique IDs)") }
                    ) {
                        InfoRow(label = "Government Teachers (Unique IDs)", value = "${stats.govtTeacherUniqueIds}", isBoldValue = true)
                        if (stats.nonTeacherUniqueIds > 0) {
                            InfoRow(label = "Non-Teacher Staff (Unique IDs)", value = "${stats.nonTeacherUniqueIds}")
                        }
                        if (stats.privateTeacherUniqueIds > 0) {
                            InfoRow(label = "Private School Teachers (Unique IDs)", value = "${stats.privateTeacherUniqueIds}")
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        InfoRow(label = "Total Unique Teacher IDs", value = "${stats.totalUniqueTeacherIds}", isBoldValue = true)
                    }

                    // 8. Security Code Management Card (Verify & Update)
                    SectionCard(
                        title = "Security Code Configuration",
                        icon = Icons.Default.Lock,
                        isExpanded = expandedSectionTitle == "Security Code Configuration",
                        onToggle = { toggleSection("Security Code Configuration") }
                    ) {
                        Text(
                            text = "Enter the security code required for server updates:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = securityCodeInput,
                            onValueChange = {
                                securityCodeInput = it
                                verificationStatus = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("Security Code") },
                            singleLine = true,
                            visualTransformation = if (isCodeVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            trailingIcon = {
                                IconButton(onClick = { isCodeVisible = !isCodeVisible }) {
                                    Icon(
                                        imageVector = if (isCodeVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                        contentDescription = if (isCodeVisible) "Hide Code" else "Show Code"
                                    )
                                }
                            }
                        )

                        verificationStatus?.let { (success, message) ->
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    imageVector = if (success) Icons.Default.CheckCircle else Icons.Default.Error,
                                    contentDescription = null,
                                    tint = if (success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (success) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    isVerifying = true
                                    verificationStatus = null
                                    viewModel.verifySecurityCode(securityCodeInput) { success, msg ->
                                        isVerifying = false
                                        if (success) {
                                            securityCodeInput = securityCodeInput.trim()
                                        }
                                        verificationStatus = Pair(success, msg)
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                enabled = !isVerifying,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                if (isVerifying) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "Verifying...",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                } else {
                                    Text(
                                        text = "Verify Code",
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Button(
                                onClick = {
                                    isVerifying = true
                                    verificationStatus = null
                                    viewModel.verifySecurityCode(securityCodeInput) { success, msg ->
                                        isVerifying = false
                                        if (success) {
                                            securityCodeInput = securityCodeInput.trim()
                                            verificationStatus = Pair(true, "Security code updated successfully!")
                                            Toast.makeText(context, "Security code updated successfully!", Toast.LENGTH_SHORT).show()
                                        } else {
                                            verificationStatus = Pair(false, msg)
                                        }
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp),
                                enabled = !isVerifying,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                            ) {
                                Text(
                                    text = "Update Code",
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class AboutStats(
    val primaryGovt: Int,
    val middleGovt: Int,
    val highGovt: Int,
    val otherGovt: Int,
    val totalGovt: Int,
    val totalPrivate: Int,
    val primaryFullHead: Int,
    val primaryInCharge: Int,
    val middleFullHead: Int,
    val middleInCharge: Int,
    val highFullHead: Int,
    val highInCharge: Int,
    val otherFullHead: Int,
    val otherInCharge: Int,
    val totalGovtFullHead: Int,
    val totalGovtInCharge: Int,
    val totalGovtHeadInCharge: Int,
    val govtTeacherUniqueIds: Int,
    val nonTeacherUniqueIds: Int,
    val privateTeacherUniqueIds: Int,
    val totalUniqueTeacherIds: Int
)

@Composable
private fun SectionCard(
    title: String,
    icon: ImageVector,
    isExpanded: Boolean = true,
    onToggle: () -> Unit = {},
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle() },
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onToggle) {
                    Icon(
                        imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = if (isExpanded) "Collapse section" else "Expand section",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            AnimatedVisibility(
                visible = isExpanded,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                Column(modifier = Modifier.padding(top = 12.dp)) {
                    content()
                }
            }
        }
    }
}

@Composable
private fun InfoRow(
    label: String,
    value: String,
    isBoldValue: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBoldValue) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun ColorInfoRow(
    color: Color,
    title: String,
    description: String,
    showBorder: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .background(color, shape = RoundedCornerShape(6.dp))
                .then(
                    if (showBorder) {
                        Modifier.border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(6.dp))
                    } else Modifier
                )
        )
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
