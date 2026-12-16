package com.nikhil.belhar

import android.Manifest
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CallMade
import androidx.compose.material.icons.automirrored.filled.CallMissed
import androidx.compose.material.icons.automirrored.filled.CallReceived
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SortByAlpha
import androidx.compose.material.icons.filled.SupervisorAccount
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.nikhil.belhar.call.CallLogRepository
import com.nikhil.belhar.call.LogActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class MenuSubPage { MAIN, FILTERS, MANAGE }

private val callLogDateFormat = SimpleDateFormat("dd MMM, hh:mm a", Locale.getDefault())

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun MainScreen(viewModel: MainViewModel = viewModel(), navController: NavController) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val filteredItems by viewModel.filteredTeachers.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val teacherClassFilter by viewModel.teacherClassFilter.collectAsStateWithLifecycle()
    val showPinnedOnly by viewModel.showPinnedOnly.collectAsStateWithLifecycle()
    val showHeadOnly by viewModel.showHeadOnly.collectAsStateWithLifecycle()
    val showCrcOnly by viewModel.showCrcOnly.collectAsStateWithLifecycle()
    val showTeacherOnly by viewModel.showTeacherOnly.collectAsStateWithLifecycle()
    val showAll by viewModel.showAll.collectAsStateWithLifecycle()
    val sortOrder by viewModel.sortOrder.collectAsStateWithLifecycle()
    val isSelectionMode by viewModel.isSelectionMode.collectAsStateWithLifecycle()
    val selectedIds by viewModel.selectedTeacherIds.collectAsStateWithLifecycle()
    val taggedUdises by viewModel.taggedUdises.collectAsStateWithLifecycle()
    val clustersMap by viewModel.clustersMap.collectAsStateWithLifecycle()
    val schools by viewModel.schools.collectAsStateWithLifecycle()
    
    var showMenu by remember { mutableStateOf(false) }
    var menuSubPage by remember { mutableStateOf(MenuSubPage.MAIN) }
    val showAboutDialog = remember { mutableStateOf(false) }
    val showSecurityDialog = remember { mutableStateOf(false) }
    val teacherToDelete = remember { mutableStateOf<Teacher?>(null) }
    val teacherForInfo = remember { mutableStateOf<Teacher?>(null) }
    val context = LocalContext.current
    var teacherToCall by remember { mutableStateOf<Teacher?>(null) }

    val listState = rememberLazyListState()

    LaunchedEffect(uiState) {
        if (uiState is TeacherListUiState.Error) {
            Toast.makeText(context, (uiState as TeacherListUiState.Error).message, Toast.LENGTH_LONG).show()
        }
    }

    LaunchedEffect(searchQuery, teacherClassFilter, showPinnedOnly, showHeadOnly, showAll, sortOrder) {
        if (filteredItems.isNotEmpty()) {
            listState.scrollToItem(0)
        }
    }

    val callLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = { isGranted ->
            if (isGranted) {
                teacherToCall?.let { teacher ->
                    CoroutineScope(Dispatchers.IO).launch {
                        CallLogRepository.getInstance(context).logCall(teacher)
                    }
                    val intent = Intent(Intent.ACTION_CALL, "tel:${teacher.mobile}".toUri())
                    context.startActivity(intent)
                }
            }
        }
    )

    // Optimized lambdas
    val onEdit = remember(navController) { { id: String -> navController.navigate(EditScreenRoute.getRouteForEdit(id)) } }
    val onDelete = remember { { teacher: Teacher -> teacherToDelete.value = teacher } }
    val onPin = remember(viewModel) { { teacher: Teacher -> viewModel.togglePin(teacher) } }
    val onInfo = remember { { teacher: Teacher -> teacherForInfo.value = teacher } }
    val onCall = remember(viewModel) {
        { teacher: Teacher ->
            teacherToCall = teacher
            callLauncher.launch(Manifest.permission.CALL_PHONE)
        }
    }
    val onWhatsApp = remember(viewModel) {
        { teacher: Teacher ->
            val intent = Intent(Intent.ACTION_VIEW)
            intent.data = "https://api.whatsapp.com/send?phone=91${teacher.mobile}".toUri()
            context.startActivity(intent)
        }
    }
    val onUdiseClick = remember(viewModel) { { udise: String -> viewModel.onUdiseClicked(udise) } }

    Scaffold(
        topBar = {
            Column {
                if (isSelectionMode) {
                    TopAppBar(
                        title = { Text("Select Teachers (${selectedIds.size})") },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary,
                            navigationIconContentColor = MaterialTheme.colorScheme.onPrimary,
                            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        navigationIcon = {
                            IconButton(onClick = {
                                viewModel.setSelectionMode(false)
                                navController.popBackStack()
                            }) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                            }
                        },
                        actions = {
                            TextButton(onClick = {
                                val idsToSelect = filteredItems.mapNotNull { it.teacher?.let { t -> "${t.id}_${t.udise}" } }
                                viewModel.selectAllTeachers(idsToSelect)
                            }) {
                                Text("Select All", color = MaterialTheme.colorScheme.onPrimary)
                            }
                            TextButton(onClick = {
                                viewModel.setSelectionMode(false)
                                navController.popBackStack()
                            }) {
                                Text("Done", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    )
                } else {
                    TopAppBar(
                        title = { Text("Belhar (${filteredItems.size})") },
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            titleContentColor = MaterialTheme.colorScheme.onPrimary,
                            actionIconContentColor = MaterialTheme.colorScheme.onPrimary
                        ),
                        actions = {
                            IconButton(onClick = { 
                                val intent = Intent(context, LogActivity::class.java)
                                context.startActivity(intent)
                            }) {
                                Icon(Icons.Default.History, contentDescription = "Logs")
                            }
                            
                            IconButton(onClick = { viewModel.resetFilters() }) {
                                Icon(Icons.Default.Refresh, contentDescription = "Reset")
                            }
                            Box {
                                IconButton(onClick = { 
                                    showMenu = !showMenu 
                                    if (showMenu) menuSubPage = MenuSubPage.MAIN
                                }) {
                                    Icon(Icons.Default.MoreVert, contentDescription = "More")
                                }
                                DropdownMenu(
                                    expanded = showMenu, 
                                    onDismissRequest = { 
                                        showMenu = false
                                        menuSubPage = MenuSubPage.MAIN
                                    },
                                    modifier = Modifier.heightIn(max = 400.dp)
                                ) {
                                    when (menuSubPage) {
                                        MenuSubPage.MAIN -> {
                                            DropdownMenuItem(
                                                text = { Text("Manage") },
                                                onClick = { menuSubPage = MenuSubPage.MANAGE },
                                                leadingIcon = { Icon(Icons.Default.Edit, null) },
                                                trailingIcon = { Icon(Icons.Default.ChevronRight, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Bulk WhatsApp") },
                                                onClick = {
                                                    viewModel.setSelectionMode(false)
                                                    navController.navigate(BulkWhatsAppRoute.ROUTE)
                                                    showMenu = false
                                                },
                                                leadingIcon = { Icon(painterResource(R.drawable.ic_whatsapp), null, tint = Color.Unspecified) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Filters") },
                                                onClick = { menuSubPage = MenuSubPage.FILTERS },
                                                leadingIcon = { Icon(Icons.Default.FilterList, null) },
                                                trailingIcon = { Icon(Icons.Default.ChevronRight, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Reload") },
                                                onClick = { 
                                                    viewModel.reloadAll()
                                                    navController.navigate("status")
                                                    showMenu = false 
                                                },
                                                enabled = NetworkUtils.isNetworkAvailable(context),
                                                leadingIcon = { Icon(Icons.Default.Refresh, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Location") },
                                                onClick = {
                                                    navController.navigate(LocationRoute.ROUTE)
                                                    showMenu = false
                                                },
                                                leadingIcon = { Icon(Icons.Default.LocationOn, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Private School") },
                                                onClick = {
                                                    navController.navigate(PrivateSchoolRoute.ROUTE)
                                                    showMenu = false
                                                },
                                                leadingIcon = { Icon(Icons.Default.School, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("About") },
                                                onClick = {
                                                    navController.navigate(AboutRoute.ROUTE)
                                                    showMenu = false
                                                },
                                                leadingIcon = { Icon(Icons.Default.Info, null) }
                                            )
                                        }
                                        MenuSubPage.FILTERS -> {
                                            DropdownMenuItem(
                                                text = { Text("Back") },
                                                onClick = { menuSubPage = MenuSubPage.MAIN },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                                            )
                                            HorizontalDivider()
                                            DropdownMenuItem(text = { Text("Double HOS") }, onClick = { viewModel.onDoubleHmHtFilterChanged(true); showMenu = false; menuSubPage = MenuSubPage.MAIN })
                                            DropdownMenuItem(text = { Text("Duplicate contact") }, onClick = { viewModel.onDuplicateContactFilterChanged(true); showMenu = false; menuSubPage = MenuSubPage.MAIN })
                                            DropdownMenuItem(text = { Text("Without HOS") }, onClick = { viewModel.onWithoutHmHtFilterChanged(true); showMenu = false; menuSubPage = MenuSubPage.MAIN })
                                        }
                                        MenuSubPage.MANAGE -> {
                                            DropdownMenuItem(
                                                text = { Text("Back") },
                                                onClick = { menuSubPage = MenuSubPage.MAIN },
                                                leadingIcon = { Icon(Icons.AutoMirrored.Filled.ArrowBack, null) }
                                            )
                                            HorizontalDivider()
                                            DropdownMenuItem(
                                                text = { Text("Add Staff") },
                                                onClick = { navController.navigate(EditScreenRoute.ADD_ROUTE); showMenu = false; menuSubPage = MenuSubPage.MAIN },
                                                enabled = NetworkUtils.isNetworkAvailable(context),
                                                leadingIcon = { Icon(Icons.Default.Add, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("Update Cluster") },
                                                onClick = {
                                                    navController.navigate(UpdateClusterRoute.ROUTE)
                                                    showMenu = false
                                                    menuSubPage = MenuSubPage.MAIN
                                                },
                                                enabled = NetworkUtils.isNetworkAvailable(context),
                                                leadingIcon = { Icon(Icons.Default.Edit, null) }
                                            )
                                            DropdownMenuItem(
                                                text = { Text("In-Charge Head") },
                                                onClick = {
                                                    navController.navigate(ReviewInChargeHeadRoute.ROUTE)
                                                    showMenu = false
                                                    menuSubPage = MenuSubPage.MAIN
                                                },
                                                leadingIcon = { Icon(Icons.Default.SupervisorAccount, null) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    )
                }
                SearchBar(
                    query = searchQuery,
                    onQueryChanged = viewModel::onSearchQueryChanged,
                    enabled = !showCrcOnly,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        },
    ) { paddingValues ->
        Column(modifier = Modifier.padding(paddingValues)) {
            FilterRow(
                showAll = showAll,
                showPinnedOnly = showPinnedOnly,
                showHeadOnly = showHeadOnly,
                showCrcOnly = showCrcOnly,
                showTeacherOnly = showTeacherOnly,
                teacherClassFilter = teacherClassFilter,
                onShowAllChanged = viewModel::onShowAllChanged,
                onShowPinnedOnlyChanged = viewModel::onShowPinnedOnlyChanged,
                onShowHeadOnlyChanged = viewModel::onShowHeadOnlyChanged,
                onShowCrcOnlyChanged = viewModel::onShowCrcOnlyChanged,
                onShowTeacherOnlyChanged = viewModel::onShowTeacherOnlyChanged,
                onTeacherClassToggled = viewModel::onTeacherClassToggled
            )

            Box(modifier = Modifier.fillMaxSize()) {
                PullToRefreshBox(
                    isRefreshing = uiState is TeacherListUiState.Loading,
                    onRefresh = { viewModel.reloadAll() },
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (filteredItems.isNotEmpty()) {
                        TeacherList(
                            items = filteredItems,
                            listState = listState,
                            isSelectionMode = isSelectionMode,
                            selectedIds = selectedIds,
                            taggedUdises = taggedUdises,
                            clustersMap = clustersMap,
                            showCrcOnly = showCrcOnly,
                            onToggleSelection = { teacherId -> viewModel.toggleTeacherSelection(teacherId) },
                            onEdit = onEdit,
                            onDelete = { itemData -> itemData.teacher?.let { onDelete(it) } },
                            onPin = onPin,
                            onCall = onCall,
                            onWhatsApp = onWhatsApp,
                            onInfo = onInfo,
                            onUdiseClick = onUdiseClick
                        )
                    } else if (uiState !is TeacherListUiState.Loading) {
                        EmptyState(uiState)
                    }
                }
            }
        }
    }

    if (showAboutDialog.value) AboutDialog { showAboutDialog.value = false }
    
    if (showSecurityDialog.value) {
        SecurityCodeDialog(
            currentCode = viewModel.getSecurityCode(),
            onDismiss = { showSecurityDialog.value = false },
            onSave = { 
                viewModel.saveSecurityCode(it)
                showSecurityDialog.value = false
            }
        )
    }

    if (teacherToDelete.value != null) {
        AlertDialog(
            onDismissRequest = { teacherToDelete.value = null },
            title = { Text("Delete Staff") },
            text = { Text("Are you sure you want to delete ${teacherToDelete.value?.name?.uppercase(Locale.getDefault())} from both local database and server?") },
            confirmButton = {
                TextButton(onClick = {
                    teacherToDelete.value?.let { 
                        viewModel.deleteTeacher(it.id)
                        navController.navigate("status")
                    }
                    teacherToDelete.value = null
                }) {
                    Text("Delete", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            },
            dismissButton = {
                TextButton(onClick = { teacherToDelete.value = null }) {
                    Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                }
            }
        )
    }

    if (teacherForInfo.value != null) {
        TeacherInfoDialog(
            teacher = teacherForInfo.value!!,
            schools = schools,
            clustersMap = clustersMap,
            onDismiss = { teacherForInfo.value = null },
            onUdiseClick = { code ->
                teacherForInfo.value = null
                viewModel.onUdiseClicked(code)
            }
        )
    }
}

@Composable
fun FilterRow(
    showAll: Boolean,
    showPinnedOnly: Boolean,
    showHeadOnly: Boolean,
    showCrcOnly: Boolean,
    showTeacherOnly: Boolean = false,
    teacherClassFilter: List<String>,
    onShowAllChanged: (Boolean) -> Unit,
    onShowPinnedOnlyChanged: (Boolean) -> Unit,
    onShowHeadOnlyChanged: (Boolean) -> Unit,
    onShowCrcOnlyChanged: (Boolean) -> Unit,
    onShowTeacherOnlyChanged: (Boolean) -> Unit = {},
    onTeacherClassToggled: (String) -> Unit
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp)) {
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            FilterChip(
                selected = showAll,
                onClick = { onShowAllChanged(!showAll) },
                label = { Text("All", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.padding(end = 8.dp)
            )
            FilterChip(
                selected = showPinnedOnly,
                onClick = { onShowPinnedOnlyChanged(!showPinnedOnly) },
                label = { Text("Pinned", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.padding(end = 8.dp)
            )
            FilterChip(
                selected = showHeadOnly,
                onClick = { onShowHeadOnlyChanged(!showHeadOnly) },
                label = { Text("HOS", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.padding(end = 8.dp)
            )
            FilterChip(
                selected = showCrcOnly,
                onClick = { onShowCrcOnlyChanged(!showCrcOnly) },
                label = { Text("CRC", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                modifier = Modifier.padding(end = 8.dp)
            )
            FilterChip(
                selected = showTeacherOnly,
                onClick = { onShowTeacherOnlyChanged(!showTeacherOnly) },
                label = { Text("!Teacher", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
            )
        }
        Row(modifier = Modifier.horizontalScroll(rememberScrollState())) {
            listOf("Primary", "Middle", "High", "Private").forEach { cls ->
                FilterChip(
                    selected = teacherClassFilter.contains(cls),
                    onClick = { onTeacherClassToggled(cls) },
                    label = { Text(cls, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) },
                    enabled = !showCrcOnly,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TeacherList(
    items: List<TeacherListItemData>,
    listState: androidx.compose.foundation.lazy.LazyListState,
    isSelectionMode: Boolean = false,
    selectedIds: Set<String> = emptySet(),
    taggedUdises: Set<String> = emptySet(),
    clustersMap: Map<String, Cluster> = emptyMap(),
    showCrcOnly: Boolean = false,
    onToggleSelection: (String) -> Unit = {},
    onEdit: (String) -> Unit,
    onDelete: (TeacherListItemData) -> Unit,
    onPin: (Teacher) -> Unit,
    onCall: (Teacher) -> Unit,
    onWhatsApp: (Teacher) -> Unit,
    onInfo: (Teacher) -> Unit,
    onUdiseClick: (String) -> Unit
) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp)
    ) {
        items(items = items, key = { it.itemId }) { item ->
            if (item.teacher != null) {
                TeacherListItem(
                    item = item,
                    isSelectionMode = isSelectionMode,
                    isSelected = selectedIds.contains("${item.teacher.id}_${item.teacher.udise}"),
                    taggedUdises = taggedUdises,
                    clustersMap = clustersMap,
                    showCrcOnly = showCrcOnly,
                    onToggleSelection = { onToggleSelection("${item.teacher.id}_${item.teacher.udise}") },
                    onEdit = { onEdit(item.teacher.id) },
                    onDelete = { onDelete(item) },
                    onPin = { onPin(item.teacher) },
                    onCall = { onCall(item.teacher) },
                    onWhatsApp = { onWhatsApp(item.teacher) },
                    onInfo = { onInfo(item.teacher) },
                    onUdiseClick = onUdiseClick
                )
            }
        }
    }
}

@Composable
fun EmptyState(uiState: TeacherListUiState) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (uiState is TeacherListUiState.Error) Icons.Default.Info else Icons.Default.Search,
                contentDescription = null,
                modifier = Modifier.size(64.dp),
                tint = MaterialTheme.colorScheme.secondary.copy(alpha = 0.5f)
            )
            Spacer(modifier = Modifier.size(16.dp))
            Text(
                text = when (uiState) {
                    is TeacherListUiState.Error -> "Error: ${uiState.message}"
                    else -> "No teachers found. Try adjusting your filters or search query."
                },
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
fun SearchBar(
    query: String,
    onQueryChanged: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChanged,
        enabled = enabled,
        modifier = modifier.fillMaxWidth(),
        placeholder = { Text("Search teachers...") },
        leadingIcon = { Icon(Icons.Default.Search, null) },
        trailingIcon = {
            if (enabled && query.isNotEmpty()) {
                IconButton(onClick = { onQueryChanged("") }) {
                    Icon(Icons.Default.Clear, contentDescription = "Clear")
                }
            }
        },
        singleLine = true,
        shape = MaterialTheme.shapes.medium
    )
}

@Composable
fun AboutDialog(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About") },
        text = { Text("Developer: NIKHIL SAURAV\nWork: ICT Co-ordinator in BRC Belhar") },
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) } }
    )
}

@Composable
fun SecurityCodeDialog(currentCode: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var code by remember { mutableStateOf(currentCode) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Security Code") },
        text = {
            Column {
                Text("Enter the security code for server operations:")
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    placeholder = { Text("Enter Code") },
                    singleLine = true
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(code) }) {
                Text("Save", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}

@Composable
fun TeacherListItem(
    item: TeacherListItemData,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    taggedUdises: Set<String> = emptySet(),
    clustersMap: Map<String, Cluster> = emptyMap(),
    showCrcOnly: Boolean = false,
    onToggleSelection: () -> Unit = {},
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onPin: () -> Unit,
    onCall: () -> Unit,
    onWhatsApp: () -> Unit,
    onInfo: () -> Unit,
    onUdiseClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val teacher = item.teacher ?: return
    var showMenu by remember { mutableStateOf(false) }
    val context = LocalContext.current

    val cardModifier = if (isSelectionMode) {
        modifier.fillMaxWidth().padding(vertical = 3.dp).clickable { onToggleSelection() }
    } else {
        modifier.fillMaxWidth().padding(vertical = 3.dp)
    }

    val isNotTeacherCard = teacher.teacherClass.startsWith("!Teacher", ignoreCase = true)
    val isPrivateCard = teacher.teacherClass.equals("Private", ignoreCase = true)
    val isRegularTeacher = !isNotTeacherCard && !isPrivateCard

    val isTaggedUdise = teacher.udise.isNotEmpty() && taggedUdises.contains(teacher.udise)
    val matchingCluster = if (showCrcOnly) clustersMap[teacher.udise] else null

    val containerColor = when {
        isSelectionMode && isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
        isNotTeacherCard -> Color(0xFFFFCDD2) // Light Red for all !Teacher cards
        isPrivateCard -> {
            if (teacher.headOfSchool || teacher.isFullHead) {
                Color(0xFFBBDEFB) // Light Blue for Private Head
            } else {
                MaterialTheme.colorScheme.surface
            }
        }
        teacher.headOfSchool -> {
            if (isTaggedUdise) {
                Color(0xFFA5D6A7) // Light Green for tagged cluster HOS
            } else {
                Color(0xFFFFA500) // Orange for untagged HOS
            }
        }
        else -> MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = cardModifier,
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isSelectionMode) {
                        RadioButton(
                            selected = isSelected,
                            onClick = onToggleSelection,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                    if (teacher.isPinned) Icon(Icons.Default.PushPin, null, modifier = Modifier.padding(end = 8.dp))
                    Text(teacher.name.uppercase(Locale.getDefault()), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (teacher.isFullHead && isRegularTeacher) {
                        Spacer(Modifier.width(4.dp))
                        Icon(
                            imageVector = Icons.Default.Verified,
                            contentDescription = "Head of School",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
                if (!isSelectionMode) {
                    Box {
                        IconButton(onClick = { showMenu = true }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.MoreVert, null) }
                        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                            DropdownMenuItem(text = { Text("Info") }, onClick = { onInfo(); showMenu = false }, leadingIcon = { Icon(Icons.Default.Info, null) })
                            DropdownMenuItem(text = { Text("Edit") }, onClick = { onEdit(); showMenu = false }, enabled = NetworkUtils.isNetworkAvailable(context), leadingIcon = { Icon(Icons.Default.Edit, null) })
                            DropdownMenuItem(text = { Text("Delete") }, onClick = { onDelete(); showMenu = false }, enabled = NetworkUtils.isNetworkAvailable(context), leadingIcon = { Icon(Icons.Default.Delete, null) })
                            DropdownMenuItem(text = { Text("Share") }, onClick = {
                                context.startActivity(Intent.createChooser(Intent().apply { action = Intent.ACTION_SEND; putExtra(Intent.EXTRA_TEXT, teacher.toString()); type = "text/plain" }, null))
                                showMenu = false
                            }, leadingIcon = { Icon(Icons.Default.Share, null) })
                            DropdownMenuItem(text = { Text(if (teacher.isPinned) "Unpin" else "Pin") }, onClick = { onPin(); showMenu = false }, leadingIcon = { Icon(if (teacher.isPinned) Icons.Default.PinDrop else Icons.Default.PushPin, null) })
                        }
                    }
                }
            }
            Text("Mobile: ${teacher.mobile}", style = MaterialTheme.typography.bodyMedium)
            
            if (showCrcOnly) {
                val clusterName = matchingCluster?.clusterName ?: teacher.schoolName
                val clusterCode = matchingCluster?.clusterCode ?: teacher.udise
                Text("Cluster: $clusterName", style = MaterialTheme.typography.bodySmall)
                Text("Code: $clusterCode", modifier = Modifier.clickable { onUdiseClick(clusterCode) }, color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline, style = MaterialTheme.typography.bodySmall)
            } else {
                Text("School: ${teacher.schoolName}", style = MaterialTheme.typography.bodySmall)
                Row {
                    Text("UDISE: ${teacher.udise}", modifier = Modifier.clickable { onUdiseClick(teacher.udise) }, color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(16.dp))
                    val displayLevel = if (teacher.teacherClass.startsWith("!Teacher", ignoreCase = true)) {
                        val clean = teacher.teacherClass.removePrefix("!Teacher:").removePrefix("!Teacher").trim()
                        if (clean.isEmpty()) "Primary" else clean
                    } else {
                        teacher.teacherClass
                    }
                    Text("Level: $displayLevel", style = MaterialTheme.typography.bodySmall)
                }
            }
            
            if (item.callType != null) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                    val (icon, tint) = when (item.callType) {
                        "OUTGOING" -> Icons.AutoMirrored.Filled.CallMade to Color(0xFF4CAF50)
                        "INCOMING" -> Icons.AutoMirrored.Filled.CallReceived to Color(0xFF2196F3)
                        "MISSED" -> Icons.AutoMirrored.Filled.CallMissed to Color.Red
                        else -> Icons.Default.Call to MaterialTheme.colorScheme.onSurface
                    }
                    Icon(icon, null, tint = tint, modifier = Modifier.size(16.dp))
                    Text(item.callType, color = tint, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(start = 4.dp))
                    item.callTime?.let {
                        Text(callLogDateFormat.format(Date(it)), modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (!isSelectionMode) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onCall,
                        modifier = Modifier.weight(1f).heightIn(min = 36.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Call, null, tint = Color.Black, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Call",
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Button(
                        onClick = onWhatsApp,
                        modifier = Modifier.weight(1f).heightIn(min = 36.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                    ) {
                        Icon(painterResource(R.drawable.ic_whatsapp), null, tint = Color.Unspecified, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "WhatsApp",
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

@Composable
fun TeacherInfoDialog(
    teacher: Teacher,
    schools: List<School>,
    clustersMap: Map<String, Cluster>,
    onDismiss: () -> Unit,
    onUdiseClick: (String) -> Unit
) {
    val cleanUdise = Api.formatId(teacher.udise)
    val school = schools.find { Api.formatId(it.udise) == cleanUdise || it.udise == teacher.udise }
    val cluster = clustersMap[cleanUdise] ?: clustersMap[teacher.udise]

    val crcName = when {
        cluster?.clusterName?.isNotEmpty() == true -> cluster.clusterName
        school?.clusterName?.isNotEmpty() == true -> school.clusterName
        else -> "N/A"
    }

    val crcCode = when {
        cluster?.clusterCode?.isNotEmpty() == true -> cluster.clusterCode
        school?.clusterCode?.isNotEmpty() == true -> school.clusterCode
        else -> "N/A"
    }

    val tClass = teacher.teacherClass
    val staffType = when {
        tClass.startsWith("!Teacher", ignoreCase = true) || tClass.contains("!Teacher", ignoreCase = true) -> {
            if (tClass.contains("clerk", ignoreCase = true)) "Clerk" else "Shiksha Sevak"
        }
        teacher.isFullHead -> "Head"
        teacher.headOfSchool -> "Incharge Head"
        else -> "Teacher"
    }

    val isPrivate = tClass.equals("Private", ignoreCase = true) || school?.schoolType?.equals("Private", ignoreCase = true) == true
    val schoolType = if (isPrivate) {
        "Private"
    } else {
        val rawType = when {
            school?.schoolType?.isNotEmpty() == true -> school.schoolType
            tClass.startsWith("!Teacher", ignoreCase = true) -> {
                val clean = tClass.removePrefix("!Teacher:").removePrefix("!Teacher").trim()
                clean.split(":").firstOrNull { it.isNotBlank() } ?: "Primary"
            }
            else -> tClass
        }.trim().lowercase()

        val level = when {
            rawType.contains("primary") || rawType.contains("p.s") || rawType.contains("ps") || rawType.contains("1-5") -> "Primary"
            rawType.contains("middle") || rawType.contains("m.s") || rawType.contains("ms") || rawType.contains("6-8") -> "Middle"
            rawType.contains("high") || rawType.contains("h.s") || rawType.contains("hs") || rawType.contains("9-10") || rawType.contains("10-12") -> "High"
            else -> rawType.replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.getDefault()) else it.toString() }
        }
        "Government ($level)"
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Info, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("Teacher Details", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                InfoDetailRow(label = "ID", value = teacher.id)
                InfoDetailRow(label = "Name", value = teacher.name.uppercase(Locale.getDefault()), isBold = true)
                InfoDetailRow(label = "Mobile", value = teacher.mobile.toString())
                InfoDetailRow(label = "Staff Type", value = staffType)
                InfoDetailRow(label = "School Type", value = schoolType)
                InfoDetailRow(label = "School", value = teacher.schoolName)
                
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "UDISE:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (teacher.udise.isEmpty()) "N/A" else teacher.udise,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (teacher.udise.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        textDecoration = if (teacher.udise.isEmpty()) TextDecoration.None else TextDecoration.Underline,
                        modifier = if (teacher.udise.isEmpty()) Modifier else Modifier.clickable {
                            onDismiss()
                            onUdiseClick(teacher.udise)
                        }
                    )
                }

                InfoDetailRow(label = "CRC", value = crcName)

                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        text = "CRC Code:",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = crcCode,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (crcCode == "N/A" || crcCode.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        textDecoration = if (crcCode == "N/A" || crcCode.isEmpty()) TextDecoration.None else TextDecoration.Underline,
                        modifier = if (crcCode == "N/A" || crcCode.isEmpty()) Modifier else Modifier.clickable {
                            onDismiss()
                            onUdiseClick(crcCode)
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
            }
        }
    )
}

@Composable
private fun InfoDetailRow(label: String, value: String, isBold: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "$label:",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value.ifEmpty { "N/A" },
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (isBold) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f, fill = false)
        )
    }
}
