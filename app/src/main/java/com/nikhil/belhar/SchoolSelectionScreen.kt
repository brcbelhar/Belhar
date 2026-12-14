package com.nikhil.belhar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

private fun isMatchingSchoolType(actualType: String, targetType: String): Boolean {
    val actual = actualType.trim().lowercase()
    val target = targetType.trim().lowercase()
    if (actual.isEmpty() || target.isEmpty()) return true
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
fun SchoolSelectionScreen(
    navController: NavController,
    viewModel: MainViewModel,
    schoolType: String
) {
    val allSchools by viewModel.schools.collectAsStateWithLifecycle()
    var searchQuery by remember { mutableStateOf("") }

    val filteredSchools = remember(allSchools, schoolType, searchQuery) {
        val query = searchQuery.trim()
        val queryFormatted = Api.formatId(query)

        if (query.isNotEmpty()) {
            allSchools.filter { school ->
                school.schoolName.contains(query, ignoreCase = true) ||
                        school.udise.contains(query, ignoreCase = true) ||
                        (queryFormatted.isNotEmpty() && school.udise.contains(queryFormatted, ignoreCase = true)) ||
                        school.clusterCode.contains(query, ignoreCase = true)
            }
        } else {
            val matched = allSchools.filter { isMatchingSchoolType(it.schoolType, schoolType) }
            if (matched.isNotEmpty()) matched else allSchools
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Select $schoolType School") },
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
                .padding(paddingValues)
                .fillMaxSize()
        ) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                placeholder = { Text("Search by name or UDISE") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true
            )

            LazyColumn(modifier = Modifier.fillMaxSize()) {
                items(filteredSchools, key = { it.udise }) { school ->
                    ListItem(
                        headlineContent = { Text(school.schoolName) },
                        supportingContent = { Text("UDISE: ${school.udise}") },
                        modifier = Modifier.clickable {
                            navController.previousBackStackEntry?.savedStateHandle?.set("selected_school", school.schoolName)
                            navController.previousBackStackEntry?.savedStateHandle?.set("selected_udise", school.udise)
                            navController.popBackStack()
                        }
                    )
                    HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp))
                }
                
                if (filteredSchools.isEmpty()) {
                    item {
                        Text(
                            text = if (searchQuery.isEmpty()) "No schools found for $schoolType" else "No matches found for '$searchQuery'",
                            modifier = Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }
        }
    }
}

object SchoolSelectionRoute {
    const val ROUTE = "school_selection/{schoolType}"
    const val SCHOOL_TYPE_ARG = "schoolType"

    fun getRoute(schoolType: String): String {
        return "school_selection/$schoolType"
    }
}
