package com.nikhil.belhar

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController

object UpdateClusterRoute {
    const val ROUTE = "update_cluster"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateClusterScreen(
    viewModel: MainViewModel,
    navController: NavController
) {
    val clusters by viewModel.clusters.collectAsStateWithLifecycle()
    val schools by viewModel.schools.collectAsStateWithLifecycle()
    val allTeachers by viewModel.allTeachers.collectAsStateWithLifecycle()

    var selectedCluster by remember { mutableStateOf<Cluster?>(null) }
    var selectedSchool by remember { mutableStateOf<School?>(null) }
    var clusterDropdownExpanded by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }

    // Update selectedSchool if selectedCluster changes
    LaunchedEffect(selectedCluster) {
        val currentCluster = selectedCluster
        if (currentCluster != null && currentCluster.taggedUdise.isNotEmpty()) {
            val matchingSchool = schools.find { it.udise == currentCluster.taggedUdise }
            if (matchingSchool != null) {
                selectedSchool = matchingSchool
            }
        }
    }

    // Filter Middle Schools strictly for the selected Cluster / CRC
    val middleSchools by remember(schools, selectedCluster, searchQuery) {
        derivedStateOf {
            val cluster = selectedCluster
            val query = searchQuery.trim()
            val queryFormatted = Api.formatId(query)

            if (query.isNotEmpty()) {
                schools.filter { school ->
                    school.schoolName.contains(query, ignoreCase = true) ||
                            school.udise.contains(query, ignoreCase = true) ||
                            (queryFormatted.isNotEmpty() && school.udise.contains(queryFormatted, ignoreCase = true)) ||
                            school.clusterCode.contains(query, ignoreCase = true)
                }
            } else if (cluster == null) {
                emptyList()
            } else {
                // Filter schools belonging to the selected Cluster / CRC
                val clusterSchools = schools.filter { school ->
                    val codeMatch = school.clusterCode.isNotEmpty() &&
                            (school.clusterCode.equals(cluster.clusterCode, ignoreCase = true) ||
                             school.clusterCode.equals(cluster.clusterName, ignoreCase = true))
                    val nameMatch = school.clusterName.isNotEmpty() &&
                            (school.clusterName.equals(cluster.clusterName, ignoreCase = true) ||
                             school.clusterName.equals(cluster.clusterCode, ignoreCase = true))
                    val taggedMatch = cluster.taggedUdise.isNotEmpty() && school.udise == cluster.taggedUdise

                    codeMatch || nameMatch || taggedMatch
                }

                val schoolsForCluster = if (clusterSchools.isNotEmpty()) clusterSchools else schools

                // Filter by Middle school type
                val filteredByType = schoolsForCluster.filter { school ->
                    val type = school.schoolType.trim()
                    type.equals("Middle", ignoreCase = true) ||
                            type.equals("MS", ignoreCase = true) ||
                            type.contains("Middle", ignoreCase = true) ||
                            type.contains("MS", ignoreCase = true)
                }

                if (filteredByType.isNotEmpty()) filteredByType else schoolsForCluster
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Update Cluster") },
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
                .padding(16.dp)
        ) {
            // Cluster Selection Section
            Text(
                text = "1. Select Cluster / CRC",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            Box(modifier = Modifier.fillMaxWidth()) {
                OutlinedCard(
                    onClick = { clusterDropdownExpanded = true },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = selectedCluster?.let { "${it.clusterName} (${it.clusterCode})" } ?: "Select Cluster / CRC",
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (selectedCluster != null) FontWeight.SemiBold else FontWeight.Normal
                            )
                            selectedCluster?.let { cluster ->
                                val taggedSchool = schools.find { it.udise == cluster.taggedUdise }
                                val taggedText = taggedSchool?.let { "${it.schoolName} (${it.udise})" } ?: cluster.taggedUdise.ifEmpty { "None" }
                                Text(
                                    text = "Currently Tagged: $taggedText",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Icon(Icons.Default.ArrowDropDown, contentDescription = "Expand")
                    }
                }

                DropdownMenu(
                    expanded = clusterDropdownExpanded,
                    onDismissRequest = { clusterDropdownExpanded = false },
                    modifier = Modifier
                        .fillMaxWidth(0.9f)
                        .heightIn(max = 300.dp)
                ) {
                    if (clusters.isEmpty()) {
                        DropdownMenuItem(
                            text = { Text("No clusters available") },
                            onClick = { clusterDropdownExpanded = false },
                            enabled = false
                        )
                    } else {
                        clusters.forEach { cluster ->
                            val taggedSchool = schools.find { it.udise == cluster.taggedUdise }
                            val subtext = taggedSchool?.let { "Tagged: ${it.schoolName}" } ?: if (cluster.taggedUdise.isNotEmpty()) "Tagged UDISE: ${cluster.taggedUdise}" else ""

                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text("${cluster.clusterName} (${cluster.clusterCode})", fontWeight = FontWeight.Medium)
                                        if (subtext.isNotEmpty()) {
                                            Text(subtext, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                },
                                onClick = {
                                    selectedCluster = cluster
                                    clusterDropdownExpanded = false
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Middle School Selection Section
            Text(
                text = "2. Select Middle School / CRC School",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(bottom = 8.dp)
            )

            if (selectedCluster == null) {
                Text(
                    text = "Please select a Cluster first above.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
                Spacer(modifier = Modifier.weight(1f))
            } else {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 8.dp),
                    placeholder = { Text("Search school by name or UDISE") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true
                )

                LazyColumn(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    items(middleSchools, key = { it.udise }) { school ->
                        val isSelected = selectedSchool?.udise == school.udise
                        val isCurrentlyTaggedInDb = selectedCluster?.taggedUdise == school.udise
                        val hosTeacher = allTeachers.find { it.udise == school.udise && it.headOfSchool }
                        val hosText = hosTeacher?.let { " | HOS: ${it.name}" } ?: ""

                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 4.dp)
                                .clickable { selectedSchool = school }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = isSelected,
                                    onClick = { selectedSchool = school }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = school.schoolName,
                                        style = MaterialTheme.typography.bodyLarge,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "UDISE: ${school.udise}$hosText",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (isCurrentlyTaggedInDb) {
                                        Text(
                                            text = "Currently Tagged",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (middleSchools.isEmpty()) {
                        item {
                            Text(
                                text = if (searchQuery.isEmpty()) "No middle schools found in ${selectedCluster?.clusterName ?: "this cluster"}." else "No schools match '$searchQuery'",
                                modifier = Modifier.padding(16.dp),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Button(
                onClick = {
                    val cluster = selectedCluster
                    val school = selectedSchool
                    if (cluster != null && school != null) {
                        viewModel.updateCluster(cluster.clusterCode, school.udise)
                        navController.navigate("status")
                    }
                },
                enabled = selectedCluster != null && selectedSchool != null,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "UPDATE CLUSTER",
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
