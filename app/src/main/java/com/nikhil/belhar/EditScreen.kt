package com.nikhil.belhar

import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Numbers
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

enum class StaffCategory(val label: String) {
    TEACHER("TEACHER"),
    PRIVATE("PRIVATE"),
    NOT_TEACHER("!TEACHER")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditScreen(
    navController: NavController,
    viewModel: MainViewModel,
    teacherId: String?
) {
    val primaryOption = stringResource(R.string.option_primary)
    val middleOption = stringResource(R.string.option_middle)
    val highOption = stringResource(R.string.option_high)
    val privateOption = stringResource(R.string.option_private)

    var name by rememberSaveable { mutableStateOf("") }
    var mobile by rememberSaveable { mutableStateOf("") }
    var school by rememberSaveable { mutableStateOf("") }
    var udise by rememberSaveable { mutableStateOf("") }
    
    var category by rememberSaveable { mutableStateOf(StaffCategory.TEACHER) }
    var schoolLevel by rememberSaveable { mutableStateOf(primaryOption) } // Primary, Middle, High, Private
    var selectedRole by rememberSaveable { mutableStateOf("TEACHER") } // TEACHER, INCHARGE, HEAD, SHIKSHASEVAK, CLERK

    val screenTitle = if (teacherId != null) {
        when (category) {
            StaffCategory.NOT_TEACHER -> "Edit Not Teacher"
            StaffCategory.PRIVATE -> "Edit Private Staff"
            StaffCategory.TEACHER -> "Edit Teacher"
        }
    } else {
        stringResource(R.string.add_staff_title)
    }
    
    // Handle result from SchoolSelectionScreen
    val savedStateHandle = navController.currentBackStackEntry?.savedStateHandle
    LaunchedEffect(savedStateHandle) {
        savedStateHandle?.getStateFlow<String?>("selected_school", null)?.collect { selectedSchool ->
            if (selectedSchool != null) {
                school = selectedSchool
                savedStateHandle.remove<String>("selected_school")
            }
        }
    }
    LaunchedEffect(savedStateHandle) {
        savedStateHandle?.getStateFlow<String?>("selected_udise", null)?.collect { selectedUdise ->
            if (selectedUdise != null) {
                udise = selectedUdise
                savedStateHandle.remove<String>("selected_udise")
            }
        }
    }

    val isInitialized = rememberSaveable(teacherId) { mutableStateOf(false) }

    if (teacherId != null && !isInitialized.value) {
        LaunchedEffect(teacherId) {
            val teacher = viewModel.getTeacher(teacherId)
            if (teacher != null) {
                name = teacher.name
                mobile = teacher.mobile.toString()
                school = teacher.schoolName
                udise = teacher.udise
                
                val tClass = teacher.teacherClass
                when {
                    tClass.startsWith("!Teacher", ignoreCase = true) || tClass.contains("!Teacher", ignoreCase = true) -> {
                        category = StaffCategory.NOT_TEACHER
                        schoolLevel = when {
                            tClass.contains(middleOption, ignoreCase = true) -> middleOption
                            tClass.contains(highOption, ignoreCase = true) -> highOption
                            else -> primaryOption
                        }
                        selectedRole = if (tClass.contains("clerk", ignoreCase = true)) "CLERK" else "SHIKSHASEVAK"
                    }
                    tClass.equals(privateOption, ignoreCase = true) -> {
                        category = StaffCategory.PRIVATE
                        schoolLevel = privateOption
                        selectedRole = if (teacher.isFullHead) "HEAD" else "TEACHER"
                    }
                    else -> {
                        category = StaffCategory.TEACHER
                        schoolLevel = when {
                            tClass.equals(middleOption, ignoreCase = true) -> middleOption
                            tClass.equals(highOption, ignoreCase = true) -> highOption
                            else -> primaryOption
                        }
                        selectedRole = when {
                            teacher.isFullHead -> "HEAD"
                            teacher.headOfSchool -> "INCHARGE"
                            else -> "TEACHER"
                        }
                    }
                }
                isInitialized.value = true
            }
        }
    }

    val isFormValid = name.isNotBlank() && 
                     mobile.length == 10 && 
                     school.isNotBlank() && 
                     udise.isNotBlank()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(screenTitle) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                ),
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Staff Category Selection Card
            FormSectionCard(title = "Select Staff Category", icon = Icons.Default.Category) {
                ChipGroup(
                    title = "Category",
                    options = listOf(
                        StaffCategory.TEACHER.label,
                        StaffCategory.PRIVATE.label,
                        StaffCategory.NOT_TEACHER.label
                    ),
                    selectedOption = category.label,
                    onOptionSelected = { selectedLabel ->
                        val newCategory = StaffCategory.entries.first { it.label == selectedLabel }
                        if (category != newCategory) {
                            category = newCategory
                            school = ""
                            udise = ""
                            when (newCategory) {
                                StaffCategory.TEACHER -> {
                                    if (schoolLevel == privateOption) schoolLevel = primaryOption
                                    selectedRole = "TEACHER"
                                }
                                StaffCategory.PRIVATE -> {
                                    schoolLevel = privateOption
                                    selectedRole = "TEACHER"
                                }
                                StaffCategory.NOT_TEACHER -> {
                                    if (schoolLevel == privateOption) schoolLevel = primaryOption
                                    selectedRole = "SHIKSHASEVAK"
                                }
                            }
                        }
                    }
                )
            }

            // 2. Class / School Level Card
            FormSectionCard(title = "School Level", icon = Icons.Default.School) {
                val levelOptions = when (category) {
                    StaffCategory.TEACHER, StaffCategory.NOT_TEACHER -> listOf(primaryOption, middleOption, highOption)
                    StaffCategory.PRIVATE -> listOf(privateOption)
                }
                ChipGroup(
                    title = "Level",
                    options = levelOptions,
                    selectedOption = schoolLevel,
                    onOptionSelected = { selected ->
                        if (schoolLevel != selected) {
                            schoolLevel = selected
                            school = ""
                            udise = ""
                        }
                    }
                )

                Spacer(modifier = Modifier.height(12.dp))

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            navController.navigate(SchoolSelectionRoute.getRoute(schoolLevel))
                        }
                ) {
                    OutlinedTextField(
                        value = school.ifEmpty { "Select School" },
                        onValueChange = { },
                        label = { Text(stringResource(R.string.label_school)) },
                        leadingIcon = { Icon(Icons.Default.School, contentDescription = null) },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true,
                        enabled = false,
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            disabledTextColor = MaterialTheme.colorScheme.onSurface,
                            disabledBorderColor = MaterialTheme.colorScheme.outline,
                            disabledLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledTrailingIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            disabledLeadingIconColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        trailingIcon = {
                            Icon(Icons.Default.ArrowDropDown, contentDescription = "Select School")
                        }
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .clickable {
                                navController.navigate(SchoolSelectionRoute.getRoute(schoolLevel))
                            }
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = udise,
                    onValueChange = { input ->
                        udise = input.filter { it.isDigit() }
                    },
                    label = { Text(stringResource(R.string.label_udise)) },
                    leadingIcon = { Icon(Icons.Default.Numbers, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }

            // 3. Role / Designation Card
            FormSectionCard(
                title = when (category) {
                    StaffCategory.NOT_TEACHER -> "NON Teacher Type"
                    else -> "School Responsibility"
                },
                icon = Icons.Default.SupervisorAccount
            ) {
                val roleOptions = when (category) {
                    StaffCategory.TEACHER -> listOf("INCHARGE", "TEACHER", "HEAD")
                    StaffCategory.PRIVATE -> listOf("HEAD", "TEACHER")
                    StaffCategory.NOT_TEACHER -> listOf("SHIKSHASEVAK", "CLERK")
                }
                val roleLabels = when (category) {
                    StaffCategory.TEACHER -> mapOf("INCHARGE" to "INCHARGE", "TEACHER" to "TEACHER", "HEAD" to "HEAD")
                    StaffCategory.PRIVATE -> mapOf("HEAD" to "HEAD", "TEACHER" to "TEACHER")
                    StaffCategory.NOT_TEACHER -> mapOf("SHIKSHASEVAK" to "SHIKSHASEVAK", "CLERK" to "CLERK")
                }

                ChipGroup(
                    title = "Role Option",
                    options = roleOptions.map { roleLabels[it] ?: it },
                    selectedOption = roleLabels[selectedRole] ?: selectedRole,
                    onOptionSelected = { selectedLabel ->
                        val matchedRole = roleOptions.firstOrNull { (roleLabels[it] ?: it) == selectedLabel } ?: selectedLabel
                        selectedRole = matchedRole
                    }
                )
            }

            // 4. Personal Information Card
            FormSectionCard(title = "Personal Information", icon = Icons.Default.Person) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.label_name)) },
                    leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = mobile,
                    onValueChange = { input ->
                        if (input.length <= 10 && input.all { it.isDigit() }) {
                            mobile = input
                        }
                    },
                    label = { Text(stringResource(R.string.label_mobile)) },
                    leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = mobile.isNotEmpty() && mobile.length != 10,
                    supportingText = {
                        if (mobile.isNotEmpty() && mobile.length != 10) {
                            Text(text = "Must be exactly 10 digits")
                        } else {
                            Text(text = "${mobile.length}/10 digits")
                        }
                    }
                )
            }

            // 5. Save Button
            Button(
                onClick = {
                    val finalType = when (category) {
                        StaffCategory.TEACHER -> schoolLevel
                        StaffCategory.PRIVATE -> privateOption
                        StaffCategory.NOT_TEACHER -> if (selectedRole == "CLERK") "!Teacher:$schoolLevel:clerk" else "!Teacher:$schoolLevel"
                    }
                    val finalHeadStr = when (category) {
                        StaffCategory.TEACHER -> when (selectedRole) {
                            "INCHARGE" -> "IN-CHARGE HEAD"
                            "HEAD" -> "HEAD"
                            else -> "Teacher"
                        }
                        StaffCategory.PRIVATE -> when (selectedRole) {
                            "HEAD" -> "HEAD"
                            else -> "Teacher"
                        }
                        StaffCategory.NOT_TEACHER -> when (selectedRole) {
                            "CLERK" -> "Clerk"
                            else -> "Shiksha Sevak"
                        }
                    }

                    if (teacherId != null) {
                        viewModel.updateTeacher(teacherId, name, mobile, school, udise, finalType, finalHeadStr)
                    } else {
                        viewModel.addTeacher(name, mobile, school, udise, finalType, finalHeadStr)
                    }
                    navController.navigate("status")
                },
                enabled = isFormValid,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (teacherId != null) "Update Staff" else "Save Staff",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FormSectionCard(
    title: String,
    icon: ImageVector,
    content: @Composable () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(bottom = 12.dp)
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
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipGroup(
    title: String,
    options: List<String>,
    selectedOption: String,
    onOptionSelected: (String) -> Unit,
    isOptionEnabled: (String) -> Boolean = { true }
) {
    Column(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            options.forEach { option ->
                val enabled = isOptionEnabled(option)
                val selected = selectedOption == option
                FilterChip(
                    selected = selected,
                    onClick = { onOptionSelected(option) },
                    enabled = enabled,
                    label = {
                        Text(
                            text = option,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                )
            }
        }
    }
}

object EditScreenRoute {
    const val ADD_ROUTE = "add_teacher"
    const val EDIT_ROUTE = "edit_teacher/{teacherId}"
    const val TEACHER_ID_ARG = "teacherId"

    fun getRouteForEdit(teacherId: String): String {
        return "edit_teacher/${Uri.encode(teacherId)}"
    }
}
