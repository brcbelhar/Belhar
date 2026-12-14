package com.nikhil.belhar

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ReviewInChargeHeadRoute {
    const val ROUTE = "review_incharge_head"
}

private fun matchesCategory(actualType: String, category: String): Boolean {
    val actual = actualType.trim().lowercase()
    val target = category.trim().lowercase()
    if (target == "all" || actual.isEmpty() || target.isEmpty()) return true
    if (actual == target || actual.contains(target)) return true

    return when (target) {
        "primary" -> actual.contains("p.s") || actual.contains("ps") || actual.contains("pratmik") || actual.contains("1-5") || actual.contains("1 to 5")
        "middle" -> actual.contains("m.s") || actual.contains("ms") || actual.contains("madhyamik") || actual.contains("6-8") || actual.contains("6 to 8")
        "high" -> actual.contains("h.s") || actual.contains("hs") || actual.contains("uchcha") || actual.contains("9-10") || actual.contains("10-12")
        else -> false
    }
}

private fun loadAllReviewedDates(prefs: SharedPreferences): Map<String, String> {
    val result = mutableMapOf<String, String>()
    val prefix = "reviewed_date_"
    prefs.all.forEach { (key, value) ->
        if (key.startsWith(prefix) && value is String) {
            val udise = key.substring(prefix.length)
            result[udise] = value
        }
    }
    return result
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewInChargeHeadScreen(
    viewModel: MainViewModel,
    navController: NavController
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("belhar_reviewed_prefs", Context.MODE_PRIVATE) }
    var reviewedDatesMap by remember { mutableStateOf(loadAllReviewedDates(prefs)) }

    val allTeachers by viewModel.allTeachers.collectAsStateWithLifecycle()

    var selectedCategory by remember { mutableStateOf("PRIMARY") } // PRIMARY, MIDDLE, HIGH
    var searchQuery by remember { mutableStateOf("") }
    
    // Holds the currently targeted teacher/school for changing In-Charge Head
    var targetTeacherForChange by remember { mutableStateOf<Teacher?>(null) }

    // Filter teachers who are In-Charge Head (headOfSchool = true && isFullHead = false) or matching search
    val inChargeTeachers by remember(allTeachers, selectedCategory, searchQuery) {
        derivedStateOf {
            val query = searchQuery.trim()
            val queryFormatted = Api.formatId(query)

            allTeachers.filter { teacher ->
                val isInCharge = teacher.headOfSchool && !teacher.isFullHead
                val categoryMatches = matchesCategory(teacher.teacherClass, selectedCategory)
                val searchMatches = query.isEmpty() || (
                    teacher.name.contains(query, ignoreCase = true) ||
                    teacher.schoolName.contains(query, ignoreCase = true) ||
                    teacher.udise.contains(query, ignoreCase = true) ||
                    (queryFormatted.isNotEmpty() && teacher.udise.contains(queryFormatted, ignoreCase = true)) ||
                    teacher.mobile.toString().contains(query)
                )

                if (query.isNotEmpty()) {
                    categoryMatches && searchMatches
                } else {
                    isInCharge && categoryMatches
                }
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("In-Charge Head Review") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    titleContentColor = MaterialTheme.colorScheme.onPrimary,
                    navigationIconContentColor = MaterialTheme.colorScheme.onPrimary
                )
            )
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .padding(paddingValues)
                .fillMaxSize()
                .padding(16.dp)
        ) {
            // Category Filter Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                val categories = listOf("PRIMARY", "MIDDLE", "HIGH")
                categories.forEach { category ->
                    FilterChip(
                        selected = selectedCategory == category,
                        onClick = { selectedCategory = category },
                        label = {
                            Text(
                                text = category,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        modifier = Modifier.weight(1f).padding(horizontal = 2.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Search Bar
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("Search Teacher, School, or UDISE...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Clear")
                        }
                    }
                },
                singleLine = true,
                shape = MaterialTheme.shapes.medium
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "In-Charge Head Teachers (${inChargeTeachers.size}):",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (inChargeTeachers.isEmpty()) {
                Text(
                    text = if (searchQuery.isEmpty()) "No In-Charge Head teachers found." else "No matches found for '$searchQuery'",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 16.dp)
                )
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    items(inChargeTeachers, key = { "${it.id}_${it.udise}" }) { teacher ->
                        val reviewedDate = reviewedDatesMap[teacher.udise]

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                // 1. School Name (Top Header)
                                Text(
                                    text = teacher.schoolName,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )

                                Spacer(modifier = Modifier.height(6.dp))

                                // 2. In-Charge Teacher Name
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.secondary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "In-Charge: ${teacher.name.uppercase(Locale.getDefault())}",
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                Spacer(modifier = Modifier.height(6.dp))

                                // 3. UDISE & Mobile
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "UDISE: ${teacher.udise}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Mobile: ${teacher.mobile}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // 4. Bottom Row: Reviewed Tag (Left) & Change Button (Right)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (!reviewedDate.isNullOrEmpty()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = "Reviewed: $reviewedDate",
                                                style = MaterialTheme.typography.labelMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.width(1.dp))
                                    }

                                    Button(
                                        onClick = {
                                            targetTeacherForChange = teacher
                                        },
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = "Change",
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

        // Dialog showing ALL teachers in that school (UDISE) with RadioButtons
        targetTeacherForChange?.let { targetTeacher ->
            val teachersInSchool = remember(allTeachers, targetTeacher.udise) {
                allTeachers.filter { it.udise == targetTeacher.udise }
            }

            var selectedTeacherId by remember { mutableStateOf(targetTeacher.id) }

            AlertDialog(
                onDismissRequest = { targetTeacherForChange = null },
                title = { Text("Select In-Charge Head for ${targetTeacher.schoolName}") },
                text = {
                    Column {
                        Text(
                            text = "UDISE: ${targetTeacher.udise}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.outline
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Select teacher to assign as In-Charge Head:",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        if (teachersInSchool.isEmpty()) {
                            Text(
                                text = "No other teachers found in this UDISE.",
                                style = MaterialTheme.typography.bodySmall
                            )
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                            ) {
                                items(teachersInSchool, key = { "${it.id}_${it.udise}" }) { teacherInSchool ->
                                    val isCurrentSelected = selectedTeacherId == teacherInSchool.id
                                    val currentStatusText = if (teacherInSchool.isFullHead) " (HEAD)" else if (teacherInSchool.headOfSchool) " (IN-CHARGE)" else ""

                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clickable { selectedTeacherId = teacherInSchool.id }
                                            .padding(vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(
                                            selected = isCurrentSelected,
                                            onClick = { selectedTeacherId = teacherInSchool.id }
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column {
                                            Text(
                                                text = "${teacherInSchool.name.uppercase(Locale.getDefault())}$currentStatusText",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = if (isCurrentSelected) FontWeight.Bold else FontWeight.Normal
                                            )
                                            Text(
                                                text = "Mobile: ${teacherInSchool.mobile}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            val chosenTeacher = teachersInSchool.find { it.id == selectedTeacherId } ?: targetTeacher
                            viewModel.updateTeacher(
                                id = chosenTeacher.id,
                                name = chosenTeacher.name,
                                mobile = chosenTeacher.mobile.toString(),
                                school = chosenTeacher.schoolName,
                                udise = chosenTeacher.udise,
                                type = chosenTeacher.teacherClass,
                                headStr = "IN-CHARGE HEAD"
                            )

                            // Save current date to SharedPreferences locally for this UDISE
                            val currentDate = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date())
                            prefs.edit { putString("reviewed_date_${targetTeacher.udise}", currentDate) }
                            reviewedDatesMap = loadAllReviewedDates(prefs)

                            targetTeacherForChange = null
                        },
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "OK",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                dismissButton = {
                    TextButton(onClick = { targetTeacherForChange = null }) {
                        Text(
                            text = "Cancel",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            )
        }
    }
}
