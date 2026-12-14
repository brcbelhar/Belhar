package com.nikhil.belhar

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.nikhil.belhar.ui.theme.BelharTheme

class MainActivity : ComponentActivity() {
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BelharTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    val appUpdateStatus by viewModel.appUpdateStatus.collectAsStateWithLifecycle()

                    when (val status = appUpdateStatus) {
                        is AppUpdateStatus.ForceUpdateRequired -> {
                            ForceUpdateScreen(updateInfo = status.info, viewModel = viewModel)
                        }
                        else -> {
                            HandlePermissions(viewModel = viewModel) {
                                val navController = rememberNavController()

                                NavHost(navController = navController, startDestination = "main") {
                                    composable("main") {
                                        MainScreen(viewModel = viewModel, navController = navController)
                                    }
                                    composable(route = EditScreenRoute.ADD_ROUTE) {
                                        EditScreen(
                                            navController = navController,
                                            viewModel = viewModel,
                                            teacherId = null
                                        )
                                    }
                                    composable(
                                        route = EditScreenRoute.EDIT_ROUTE,
                                        arguments = listOf(navArgument(EditScreenRoute.TEACHER_ID_ARG) {
                                            type = NavType.StringType
                                        })) { backStackEntry ->
                                        val rawTeacherId = backStackEntry.arguments?.getString(EditScreenRoute.TEACHER_ID_ARG)
                                        val teacherId = rawTeacherId?.let { Uri.decode(it) }
                                        EditScreen(
                                            navController = navController,
                                            viewModel = viewModel,
                                            teacherId = teacherId
                                        )
                                    }
                                    composable(
                                        route = SchoolSelectionRoute.ROUTE,
                                        arguments = listOf(navArgument(SchoolSelectionRoute.SCHOOL_TYPE_ARG) {
                                            type = NavType.StringType
                                        })
                                    ) { backStackEntry ->
                                        val schoolType = backStackEntry.arguments?.getString(SchoolSelectionRoute.SCHOOL_TYPE_ARG) ?: ""
                                        SchoolSelectionScreen(
                                            navController = navController,
                                            viewModel = viewModel,
                                            schoolType = schoolType
                                        )
                                    }
                                    composable("status") {
                                        StatusScreen(viewModel = viewModel, navController = navController)
                                    }
                                    composable(route = BulkWhatsAppRoute.ROUTE) {
                                        BulkWhatsAppScreen(viewModel = viewModel, navController = navController)
                                    }
                                    composable(route = UpdateClusterRoute.ROUTE) {
                                        UpdateClusterScreen(viewModel = viewModel, navController = navController)
                                    }
                                    composable(route = LocationRoute.ROUTE) {
                                        LocationScreen(navController = navController, viewModel = viewModel)
                                    }
                                    composable(route = ReviewInChargeHeadRoute.ROUTE) {
                                        ReviewInChargeHeadScreen(viewModel = viewModel, navController = navController)
                                    }
                                    composable(route = PrivateSchoolRoute.ROUTE) {
                                        PrivateSchoolScreen(navController = navController, viewModel = viewModel)
                                    }
                                    composable(route = AboutRoute.ROUTE) {
                                        AboutScreen(navController = navController, viewModel = viewModel)
                                    }
                                }
                            }

                            if (status is AppUpdateStatus.OptionalUpdateAvailable) {
                                OptionalUpdateDialog(
                                    updateInfo = status.info,
                                    viewModel = viewModel
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ForceUpdateScreen(
    updateInfo: AppUpdateInfo,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val isDownloading by viewModel.isDownloading.collectAsStateWithLifecycle()
    val downloadError by viewModel.downloadError.collectAsStateWithLifecycle()

    // Intercept back button completely to enforce mandatory update
    BackHandler(enabled = true) { }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Default.SystemUpdate,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = updateInfo.updateTitle,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = updateInfo.updateMessage,
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (updateInfo.releaseNotes.isNotBlank()) {
                Spacer(modifier = Modifier.height(16.dp))
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "What's New in v${updateInfo.latestVersionName}:",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = updateInfo.releaseNotes,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            if (isDownloading) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = "Downloading Update... $downloadProgress%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            } else {
                downloadError?.let { err ->
                    Text(
                        text = "Error: $err",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                }

                Button(
                    onClick = {
                        if (!AppUpdateDownloader.canInstallApks(context)) {
                            AppUpdateDownloader.openInstallPermissionSettings(context)
                        } else {
                            viewModel.startApkDownload(context, updateInfo.apkUrl)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                ) {
                    Text(
                        text = if (!AppUpdateDownloader.canInstallApks(context)) "Allow Installation & Update" else "Update Now",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun OptionalUpdateDialog(
    updateInfo: AppUpdateInfo,
    viewModel: MainViewModel
) {
    val context = LocalContext.current
    val downloadProgress by viewModel.downloadProgress.collectAsStateWithLifecycle()
    val isDownloading by viewModel.isDownloading.collectAsStateWithLifecycle()
    val downloadError by viewModel.downloadError.collectAsStateWithLifecycle()

    AlertDialog(
        onDismissRequest = {
            if (!isDownloading) viewModel.dismissOptionalUpdate()
        },
        title = { Text(text = updateInfo.updateTitle) },
        text = {
            Column {
                Text(text = updateInfo.updateMessage)
                if (updateInfo.releaseNotes.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Release Notes:\n${updateInfo.releaseNotes}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isDownloading) {
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { downloadProgress / 100f },
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Downloading... $downloadProgress%",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                downloadError?.let { err ->
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(text = "Error: $err", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!AppUpdateDownloader.canInstallApks(context)) {
                        AppUpdateDownloader.openInstallPermissionSettings(context)
                    } else {
                        viewModel.startApkDownload(context, updateInfo.apkUrl)
                    }
                },
                enabled = !isDownloading
            ) {
                Text(if (isDownloading) "Downloading..." else "Update Now")
            }
        },
        dismissButton = {
            if (!isDownloading) {
                OutlinedButton(onClick = { viewModel.dismissOptionalUpdate() }) {
                    Text("Later")
                }
            }
        }
    )
}

@Composable
fun HandlePermissions(
    viewModel: MainViewModel,
    onPermissionsGranted: @Composable () -> Unit
) {
    val context = LocalContext.current
    var hasPhoneStatePermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED)
    }
    var hasCallLogPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALL_LOG) == PackageManager.PERMISSION_GRANTED)
    }
    var hasPhoneNumbersPermission by remember {
        mutableStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED else true)
    }
    var hasOverlayPermission by remember {
        mutableStateOf(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true)
    }
    var hasNotificationPermission by remember {
        mutableStateOf(
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            } else {
                true
            }
        )
    }
    var hasContactsPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED)
    }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Settings.canDrawOverlays(context)
                } else {
                    true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { permissions ->
            hasPhoneStatePermission = permissions[Manifest.permission.READ_PHONE_STATE] ?: hasPhoneStatePermission
            hasCallLogPermission = permissions[Manifest.permission.READ_CALL_LOG] ?: hasCallLogPermission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                hasPhoneNumbersPermission = permissions[Manifest.permission.READ_PHONE_NUMBERS] ?: hasPhoneNumbersPermission
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                hasNotificationPermission = permissions[Manifest.permission.POST_NOTIFICATIONS] ?: hasNotificationPermission
            }
            hasContactsPermission = permissions[Manifest.permission.READ_CONTACTS] ?: hasContactsPermission
        }
    )

    val overlayPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { hasOverlayPermission = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) Settings.canDrawOverlays(context) else true }

    LaunchedEffect(key1 = true) {
        val permissionsToRequest = mutableListOf<String>()
        if (!hasPhoneStatePermission) permissionsToRequest.add(Manifest.permission.READ_PHONE_STATE)
        if (!hasCallLogPermission) permissionsToRequest.add(Manifest.permission.READ_CALL_LOG)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !hasPhoneNumbersPermission) {
            permissionsToRequest.add(Manifest.permission.READ_PHONE_NUMBERS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (!hasContactsPermission) permissionsToRequest.add(Manifest.permission.READ_CONTACTS)
        
        if (permissionsToRequest.isNotEmpty()) {
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    if (hasPhoneStatePermission && hasCallLogPermission && hasPhoneNumbersPermission && hasOverlayPermission && hasNotificationPermission && hasContactsPermission) {
        LaunchedEffect(Unit) {
            viewModel.initialLoad()
        }
        onPermissionsGranted()
    } else {
        Column(
            modifier = Modifier.fillMaxSize().padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Permissions Required",
                style = MaterialTheme.typography.headlineSmall,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))

            if (!hasPhoneStatePermission || !hasCallLogPermission || !hasPhoneNumbersPermission) {
                Text(
                    text = "This app needs phone and call log permissions to identify incoming callers and show their information on the screen.",
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
            }

            if (!hasOverlayPermission) {
                Text(
                    text = "The overlay permission is required to display the caller ID information on top of other apps during a call.",
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
                Button(
                    onClick = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                            val intent = Intent(
                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                Uri.parse("package:${context.packageName}")
                            )
                            overlayPermissionLauncher.launch(intent)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Grant Overlay Permission",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                Text(
                    text = "Notification permission is needed to show missed call alerts.",
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(16.dp))
            }
            
            val areOtherPermissionsMissing = !hasPhoneStatePermission || !hasCallLogPermission || !hasPhoneNumbersPermission || (!hasNotificationPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) || !hasContactsPermission
            if (areOtherPermissionsMissing) {
                Button(
                    onClick = {
                        val permissionsToRequest = mutableListOf<String>()
                        if (!hasPhoneStatePermission) permissionsToRequest.add(Manifest.permission.READ_PHONE_STATE)
                        if (!hasCallLogPermission) permissionsToRequest.add(Manifest.permission.READ_CALL_LOG)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !hasPhoneNumbersPermission) {
                            permissionsToRequest.add(Manifest.permission.READ_PHONE_NUMBERS)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                            permissionsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                        if (!hasContactsPermission) permissionsToRequest.add(Manifest.permission.READ_CONTACTS)

                        if (permissionsToRequest.isNotEmpty()) {
                            permissionLauncher.launch(permissionsToRequest.toTypedArray())
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = "Grant Required Permissions",
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
