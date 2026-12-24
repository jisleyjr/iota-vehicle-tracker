package com.example

import com.example.data.csv.ServiceImport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.app.DatePickerDialog
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import kotlinx.coroutines.launch
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.data.backup.GarageBackupFiles
import com.example.data.backup.LastBackupPreferences
import com.example.data.csv.FillUpCsvFiles
import com.example.data.csv.FillUpCsvWriter
import com.example.data.csv.PaymentCsvWriter
import com.example.data.db.AppDatabase
import com.example.data.maintenance.TireSetDeleteResult
import com.example.data.maintenance.TireSetMileage
import com.example.data.maintenance.formatLastOilChangeMiles
import com.example.data.model.FillUp
import com.example.data.model.Maintenance
import com.example.data.model.Payment
import com.example.data.model.RecurringPayment
import com.example.data.model.TireSet
import com.example.data.model.Vehicle
import com.example.data.payments.OwnershipCost
import com.example.ui.AdminScreen
import com.example.ui.CostBreakdownDialog
import com.example.ui.ExportBackupSheet
import com.example.ui.HidePaymentsDialog
import com.example.ui.PendingBackupRestore
import com.example.ui.RestoreBackupPreviewDialog
import com.example.ui.MaintenanceFormDialog
import com.example.ui.MaintenanceFormResult
import com.example.data.csv.ServiceLogCsvWriter
import com.example.ui.OwnershipCostRow
import com.example.ui.PaymentFormDialog
import com.example.ui.PaymentsContent
import com.example.ui.ScheduleFormDialog
import com.example.ui.ServiceLogsContent
import com.example.ui.TireSetsDashboardSection
import com.example.ui.TireSetFormDialog
import com.example.data.repository.VehicleRepository
import com.example.ui.ExportCsvSheet
import com.example.ui.ImportCsvPreviewDialog
import com.example.ui.ImportPaymentCsvPreviewDialog
import com.example.ui.PendingCsvImport
import com.example.ui.PendingPaymentCsvImport
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.viewmodel.VehicleViewModel
import com.example.ui.viewmodel.VehicleStats
import java.math.BigDecimal
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : ComponentActivity() {
  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContent {
      MyApplicationTheme {
        Surface(
          modifier = Modifier.fillMaxSize(),
          color = MaterialTheme.colorScheme.background
        ) {
          VehicleTrackerApp()
        }
      }
    }
  }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VehicleTrackerApp(
  nowMillis: Long = System.currentTimeMillis(),
  currentTimeMillis: () -> Long = { System.currentTimeMillis() },
  initialPendingImport: PendingCsvImport? = null,
  initialPendingPaymentImport: PendingPaymentCsvImport? = null,
  initialServiceImport: Pair<String, ServiceImport>? = null,
  initialShowAdmin: Boolean = false,
  initialPendingRestore: PendingBackupRestore? = null
) {
  val context = LocalContext.current
  val db = remember { AppDatabase.getDatabase(context) }
  val repository = remember { VehicleRepository.create(db) }
  val viewModel: VehicleViewModel = viewModel(
    factory = VehicleViewModel.Factory(repository)
  )
  val lifecycleOwner = LocalLifecycleOwner.current
  DisposableEffect(lifecycleOwner, viewModel) {
    val observer = LifecycleEventObserver { _, event ->
      if (event == Lifecycle.Event.ON_RESUME) {
        viewModel.catchUpRecurringPayments(currentTimeMillis())
      }
    }
    lifecycleOwner.lifecycle.addObserver(observer)
    if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
      viewModel.catchUpRecurringPayments(currentTimeMillis())
    }
    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
  }

  val vehicles by viewModel.allVehicles.collectAsStateWithLifecycle()
  val selectedVehicle by viewModel.selectedVehicle.collectAsStateWithLifecycle()
  val fillUps by viewModel.fillUps.collectAsStateWithLifecycle()
  val maintenanceList by viewModel.maintenanceList.collectAsStateWithLifecycle()
  val stats by viewModel.selectedVehicleStats.collectAsStateWithLifecycle()
  val tireSets by viewModel.tireSets.collectAsStateWithLifecycle()
  val tireSetMileage by viewModel.tireSetMileage.collectAsStateWithLifecycle()
  val oilStatus by viewModel.oilChangeStatus.collectAsStateWithLifecycle()
  val mountedTireSetId by viewModel.mountedTireSetId.collectAsStateWithLifecycle()
  val payments by viewModel.payments.collectAsStateWithLifecycle()
  val recurringPayments by viewModel.recurringPayments.collectAsStateWithLifecycle()
  val ownershipCost by viewModel.ownershipCost.collectAsStateWithLifecycle()
  val lastOilChangeMiles = formatLastOilChangeMiles(oilStatus)
  val garageCounts by viewModel.garageCounts.collectAsStateWithLifecycle()
  val backupPrefs = remember { LastBackupPreferences(context) }
  var lastBackupAt by remember { mutableStateOf(backupPrefs.lastExportedAt()) }
  var showAdmin by rememberSaveable { mutableStateOf(initialShowAdmin || initialPendingRestore != null) }

  // Dynamic Dialog states
  var showAddVehicle by remember { mutableStateOf(false) }
  var showAddFillUp by remember { mutableStateOf(false) }
  var editingFillUp by remember { mutableStateOf<FillUp?>(null) }
  var showMaintenanceEditor by remember { mutableStateOf(false) }
  var editingMaintenance by remember { mutableStateOf<Maintenance?>(null) }
  var showTireSetEditor by remember { mutableStateOf(false) }
  var editingTireSet by remember { mutableStateOf<TireSet?>(null) }
  var tireSetDeleteMessage by remember { mutableStateOf<String?>(null) }
  var preferredTireSetId by remember { mutableStateOf<Int?>(null) }
  var showMpgChart by remember { mutableStateOf(false) }
  var showCostBreakdown by remember { mutableStateOf(false) }
  var showAddPayment by remember { mutableStateOf(false) }
  var editingPayment by remember { mutableStateOf<Payment?>(null) }
  var editingSchedule by remember { mutableStateOf<RecurringPayment?>(null) }
  var stoppingSchedule by remember { mutableStateOf<RecurringPayment?>(null) }
  var hidePaymentsPrompt by remember { mutableStateOf<HidePaymentsPrompt?>(null) }
  var pendingImport by remember { mutableStateOf(initialPendingImport) }
  var pendingPaymentImport by remember { mutableStateOf(initialPendingPaymentImport) }
  var showExportSheet by remember { mutableStateOf(false) }
  var export by remember { mutableStateOf<CsvExport?>(null) }
  var pendingRestore by remember { mutableStateOf(initialPendingRestore) }
  var restoringBackup by remember { mutableStateOf(false) }
  var backupExport by remember { mutableStateOf<BackupExport?>(null) }
  var showBackupExportSheet by remember { mutableStateOf(false) }

  var activeTab by remember { mutableStateOf(VehicleLogTab.FillUps) }
  val paymentsHidden = selectedVehicle?.paymentsHidden == true
  val displayedTab = if (paymentsHidden && activeTab == VehicleLogTab.Payments) {
    VehicleLogTab.FillUps
  } else {
    activeTab
  }
  LaunchedEffect(selectedVehicle?.id, paymentsHidden) {
    if (paymentsHidden && activeTab == VehicleLogTab.Payments) {
      activeTab = VehicleLogTab.FillUps
    }
  }

  val coroutineScope = rememberCoroutineScope()
  val contentResolver = context.contentResolver
  var serviceDestination by rememberSaveable { mutableStateOf<Int?>(null) }
  var servicePreview by remember { mutableStateOf(initialServiceImport) }
  var savingService by remember { mutableStateOf(false) }
  val servicePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
    val id = serviceDestination
    serviceDestination = null
    if (uri != null && id != null) coroutineScope.launch {
      try {
        servicePreview = withContext(Dispatchers.IO) {
          val text = requireNotNull(contentResolver.openInputStream(uri)) { "Could not open CSV" }
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
          csvDisplayName(context, uri) to viewModel.previewServiceImport(id, text)
        }
      } catch (error: Exception) {
        Toast.makeText(context, "Import failed: ${error.message}", Toast.LENGTH_LONG).show()
      }
    }
  }
  servicePreview?.let { (filename, preview) ->
    AlertDialog(
      onDismissRequest = { if (!savingService) servicePreview = null },
      title = { Text("Import Service Logs (CSV)") },
      text = {
        Column {
          Text("$filename · ${preview.vehicleLabel}")
          Text("${preview.newCount} new · ${preview.duplicates} duplicates · ${preview.skipped} skipped")
          LazyColumn {
            items(preview.rows) { row ->
              Text("${row.label}\n${row.reason}", Modifier.padding(vertical = 6.dp))
            }
          }
        }
      },
      dismissButton = { TextButton(enabled = !savingService, onClick = { servicePreview = null }) { Text("Cancel") } },
      confirmButton = {
        TextButton(enabled = !savingService && preview.newCount > 0, onClick = {
          if (!savingService) {
            savingService = true
            coroutineScope.launch {
              try {
                val count = viewModel.commitServiceImport(preview)
                val duplicates = preview.duplicates + preview.newCount - count
                Toast.makeText(context, "Imported $count service records · $duplicates duplicates · ${preview.skipped} skipped", Toast.LENGTH_LONG).show()
                servicePreview = null
              } catch (error: Exception) {
                Toast.makeText(context, "Import failed: ${error.message}", Toast.LENGTH_LONG).show()
              } finally {
                savingService = false
              }
            }
          }
        }) { Text(com.example.data.csv.importButtonLabel(preview.newCount)) }
      }
    )
  }
  val paymentCsvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    val fileName = csvDisplayName(context, uri)
    try {
      val text = contentResolver.openInputStream(uri)?.use { inputStream ->
        inputStream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
      }
      if (text == null) {
        Toast.makeText(context, "Error reading CSV file", Toast.LENGTH_SHORT).show()
        return@rememberLauncherForActivityResult
      }
      coroutineScope.launch {
        val result = viewModel.previewPaymentImport(text)
        result.fold(
          onSuccess = { ready ->
            pendingPaymentImport = PendingPaymentCsvImport(
              vehicleId = ready.vehicleId,
              vehicleLabel = ready.vehicleLabel,
              fileName = fileName,
              preview = ready.preview
            )
          },
          onFailure = { error ->
            Toast.makeText(
              context,
              "Import failed: ${error.message ?: "Could not read that CSV."}",
              Toast.LENGTH_LONG
            ).show()
          }
        )
      }
    } catch (e: Exception) {
      Toast.makeText(context, "Error reading CSV file: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
  }
  val csvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.GetContent()
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    val fileName = csvDisplayName(context, uri)
    try {
      val text = contentResolver.openInputStream(uri)?.use { inputStream ->
        inputStream.bufferedReader(Charsets.UTF_8).use { reader -> reader.readText() }
      }
      if (text == null) {
        Toast.makeText(context, "Error reading CSV file", Toast.LENGTH_SHORT).show()
        return@rememberLauncherForActivityResult
      }
      coroutineScope.launch {
        val result = viewModel.previewFillUpImport(text)
        result.fold(
          onSuccess = { ready ->
            pendingImport = PendingCsvImport(
              vehicleId = ready.vehicleId,
              vehicleLabel = ready.vehicleLabel,
              fileName = fileName,
              preview = ready.preview
            )
          },
          onFailure = { error ->
            Toast.makeText(
              context,
              "Import failed: ${error.message ?: "Could not read that CSV."}",
              Toast.LENGTH_LONG
            ).show()
          }
        )
      }
    } catch (e: Exception) {
      Toast.makeText(context, "Error reading CSV file: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
    }
  }
  val restoreBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    coroutineScope.launch {
      try {
        val text = withContext(Dispatchers.IO) { GarageBackupFiles.readFromUri(context, uri) }
        val fileName = csvDisplayName(context, uri, fallback = "backup.json")
        viewModel.previewGarageBackup(text).fold(
          onSuccess = { backup ->
            pendingRestore = PendingBackupRestore(fileName = fileName, backup = backup)
          },
          onFailure = { error ->
            Toast.makeText(
              context,
              error.message ?: "This file is not a valid backup.",
              Toast.LENGTH_LONG
            ).show()
          }
        )
      } catch (error: Exception) {
        Toast.makeText(
          context,
          "Could not read backup: ${error.localizedMessage ?: "unknown error"}",
          Toast.LENGTH_LONG
        ).show()
      }
    }
  }
  val saveBackupLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("application/json")
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    val payload = backupExport ?: return@rememberLauncherForActivityResult
    try {
      GarageBackupFiles.writeToUri(context, uri, payload.json)
      backupPrefs.markExported(payload.exportedAt)
      lastBackupAt = payload.exportedAt
      Toast.makeText(context, "Saved ${payload.fileName}", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
      Toast.makeText(
        context,
        "Could not save backup: ${e.localizedMessage ?: "unknown error"}",
        Toast.LENGTH_LONG
      ).show()
    }
  }
  val saveCsvLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.CreateDocument("text/csv")
  ) { uri ->
    if (uri == null) return@rememberLauncherForActivityResult
    val payload = export ?: return@rememberLauncherForActivityResult
    val csv = payload.csv
    val name = payload.fileName
    try {
      FillUpCsvFiles.writeToUri(context, uri, csv)
      Toast.makeText(context, "Saved $name", Toast.LENGTH_SHORT).show()
    } catch (e: Exception) {
      Toast.makeText(
        context,
        "Could not save CSV: ${e.localizedMessage ?: "unknown error"}",
        Toast.LENGTH_LONG
      ).show()
    }
  }

  if (showAdmin) {
    AdminScreen(
      counts = garageCounts,
      lastBackupAt = lastBackupAt,
      onBack = { showAdmin = false },
      onExportBackup = {
        coroutineScope.launch {
          try {
            val exportedAt = currentTimeMillis()
            val (fileName, json) = viewModel.exportGarageBackupJson(exportedAt)
            val counts = garageCounts
            backupExport = BackupExport(
              fileName = fileName,
              json = json,
              exportedAt = exportedAt,
              summary = "${counts.vehicles} vehicles · ${counts.fillUps} fill-ups · ${counts.serviceLogs} service logs · ${counts.payments} payments"
            )
            showBackupExportSheet = true
          } catch (error: Exception) {
            Toast.makeText(
              context,
              "Could not create backup: ${error.localizedMessage ?: "unknown error"}",
              Toast.LENGTH_LONG
            ).show()
          }
        }
      },
      onRestoreBackup = {
        restoreBackupLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
      }
    )
    pendingRestore?.let { pending ->
      RestoreBackupPreviewDialog(
        fileName = pending.fileName,
        backup = pending.backup,
        restoring = restoringBackup,
        onDismiss = { if (!restoringBackup) pendingRestore = null },
        onConfirm = {
          if (!restoringBackup) {
            restoringBackup = true
            coroutineScope.launch {
              val result = viewModel.restoreGarageBackup(pending.backup)
              restoringBackup = false
              withContext(Dispatchers.Main) {
                result.fold(
                  onSuccess = {
                    pendingRestore = null
                    Toast.makeText(context, "Garage restored from backup", Toast.LENGTH_LONG).show()
                  },
                  onFailure = { error ->
                    Toast.makeText(
                      context,
                      "Restore failed: ${error.message ?: "Could not replace the garage."}",
                      Toast.LENGTH_LONG
                    ).show()
                  }
                )
              }
            }
          }
        }
      )
    }
    val payload = backupExport
    if (showBackupExportSheet && payload != null) {
      ExportBackupSheet(
        fileName = payload.fileName,
        summary = payload.summary,
        onDismiss = { showBackupExportSheet = false },
        onSaveToDevice = {
          showBackupExportSheet = false
          saveBackupLauncher.launch(payload.fileName)
        },
        onShare = {
          showBackupExportSheet = false
          try {
            context.startActivity(GarageBackupFiles.shareIntent(context, payload.fileName, payload.json))
            backupPrefs.markExported(payload.exportedAt)
            lastBackupAt = payload.exportedAt
          } catch (e: Exception) {
            Toast.makeText(
              context,
              "Could not share backup: ${e.localizedMessage ?: "unknown error"}",
              Toast.LENGTH_LONG
            ).show()
          }
        }
      )
    }
    return
  }

  Scaffold(
    topBar = {
      TopAppBar(
        title = {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.DirectionsCar,
              contentDescription = "Car Icon",
              tint = MaterialTheme.colorScheme.primary,
              modifier = Modifier.size(30.dp)
            )
            Text(
              text = "Vehicle Tracker",
              fontWeight = FontWeight.Bold,
              fontSize = 22.sp,
              color = MaterialTheme.colorScheme.onBackground
            )
          }
        },
        actions = {
          IconButton(
            onClick = { showAdmin = true },
            modifier = Modifier.testTag("admin_settings_button")
          ) {
            Icon(
              imageVector = Icons.Outlined.Settings,
              contentDescription = "Admin"
            )
          }
        },
        colors = TopAppBarDefaults.topAppBarColors(
          containerColor = Color.Transparent
        )
      )
    },
    floatingActionButton = {
      if (selectedVehicle != null) {
        FloatingActionButton(
          onClick = {
            when (displayedTab) {
              VehicleLogTab.FillUps -> showAddFillUp = true
              VehicleLogTab.ServiceLogs -> {
                editingMaintenance = null
                preferredTireSetId = null
                showMaintenanceEditor = true
              }
              VehicleLogTab.Payments -> {
                editingPayment = null
                showAddPayment = true
              }
            }
          },
          containerColor = MaterialTheme.colorScheme.primary,
          contentColor = MaterialTheme.colorScheme.onPrimary,
          modifier = Modifier
            .navigationBarsPadding()
            .testTag("add_log_fab")
        ) {
          Row(
            modifier = Modifier.padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Add,
              contentDescription = "Add Icon"
            )
            Text(
              text = when (displayedTab) {
                VehicleLogTab.FillUps -> "Add Fill-Up"
                VehicleLogTab.ServiceLogs -> "Add Maintenance"
                VehicleLogTab.Payments -> "Add Payment"
              },
              fontWeight = FontWeight.SemiBold
            )
          }
        }
      }
    },
    modifier = Modifier.fillMaxSize()
  ) { innerPadding ->
    Column(
      modifier = Modifier
        .fillMaxSize()
        .padding(innerPadding)
        .padding(horizontal = 16.dp)
    ) {
      
      // Horizontal Garage / Vehicles selector card
      Text(
        text = "Your Garage",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(bottom = 8.dp)
      )

      LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier
          .fillMaxWidth()
          .padding(bottom = 16.dp)
          .testTag("vehicles_row"),
        verticalAlignment = Alignment.CenterVertically
      ) {
        items(vehicles) { vehicle ->
          val isSelected = selectedVehicle?.id == vehicle.id
          VehicleGarageCard(
            vehicle = vehicle,
            isSelected = isSelected,
            onClick = { viewModel.selectVehicle(vehicle.id) },
            onDelete = {
              viewModel.deleteVehicle(vehicle)
              Toast.makeText(context, "${vehicle.make} deleted", Toast.LENGTH_SHORT).show()
            },
            onHidePayments = {
              coroutineScope.launch {
                val activeSchedules = viewModel.hasActiveSchedules(vehicle.id)
                hidePaymentsPrompt = HidePaymentsPrompt(vehicle.id, activeSchedules)
              }
            },
            onShowPayments = { viewModel.showPayments(vehicle.id) }
          )
        }
        
        // Add Vehicle Button within Garage row
        item {
          Card(
            modifier = Modifier
              .height(84.dp)
              .width(130.dp)
              .clip(RoundedCornerShape(16.dp))
              .clickable { showAddVehicle = true }
              .testTag("add_vehicle_card"),
            colors = CardDefaults.cardColors(
              containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
            ),
            border = androidx.compose.foundation.BorderStroke(
              width = 1.dp,
              color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
            )
          ) {
            Column(
              modifier = Modifier.fillMaxSize(),
              verticalArrangement = Arrangement.Center,
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Box(
                modifier = Modifier
                  .size(36.dp)
                  .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f), CircleShape),
                contentAlignment = Alignment.Center
              ) {
                Icon(
                  imageVector = Icons.Default.Add,
                  contentDescription = "Add Vehicle Logo",
                  tint = MaterialTheme.colorScheme.primary,
                  modifier = Modifier.size(20.dp)
                )
              }
              Spacer(modifier = Modifier.height(8.dp))
              Text(
                text = "Add Vehicle",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
              )
            }
          }
        }
      }

      if (vehicles.isEmpty()) {
        // Welcome and Empty garage state
        EmptyGarageState(onAddClick = { showAddVehicle = true })
      } else {
        selectedVehicle?.let { activeVehicle ->
          VehicleDashboardStats(
            stats = stats,
            ownershipCost = ownershipCost,
            lastOilChangeMiles = lastOilChangeMiles,
            tireSetMileage = tireSetMileage,
            mountedTireSetId = mountedTireSetId,
            onStatsClick = { showMpgChart = true },
            onOpenCostBreakdown = { showCostBreakdown = true },
            onAddTireSet = {
              editingTireSet = null
              showTireSetEditor = true
            },
            onEditTireSet = { set ->
              editingTireSet = set
              showTireSetEditor = true
            }
          )

          Spacer(modifier = Modifier.height(16.dp))

          TabSegmentControl(
            tabs = if (paymentsHidden) {
              listOf(VehicleLogTab.FillUps, VehicleLogTab.ServiceLogs)
            } else {
              listOf(VehicleLogTab.FillUps, VehicleLogTab.ServiceLogs, VehicleLogTab.Payments)
            },
            selectedTab = displayedTab,
            onTabSelected = { activeTab = it }
          )

          Spacer(modifier = Modifier.height(12.dp))

          // Scrolling Log Contents
          Box(
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
          ) {
            when (displayedTab) {
              VehicleLogTab.FillUps -> {
                Column(modifier = Modifier.fillMaxSize()) {
                  // Action header bar
                  Row(
                    modifier = Modifier
                      .fillMaxWidth()
                      .padding(bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                  ) {
                    Text(
                      text = "Fuel Logs",
                      style = MaterialTheme.typography.titleSmall,
                      fontWeight = FontWeight.Bold,
                      color = MaterialTheme.colorScheme.primary
                    )
                    CsvActionsButton(
                      exportEnabled = fillUps.isNotEmpty(),
                      onImportClick = { csvLauncher.launch("*/*") },
                      onExportClick = {
                        val vehicle = selectedVehicle ?: return@CsvActionsButton
                        export = CsvExport(
                          "Export Fill-Ups (CSV)",
                          FillUpCsvWriter.suggestedFileName(vehicle.make, vehicle.model, vehicle.year),
                          FillUpCsvWriter.summaryLabel(fillUps.size),
                          FillUpCsvWriter.write(fillUps)
                        )
                        showExportSheet = true
                      }
                    )
                  }

                  if (fillUps.isEmpty()) {
                    Box(modifier = Modifier.weight(1f)) {
                      EmptyLogsState(
                        title = "No Fuel Logs",
                        subtitle = "Tap '+ Add Fill-Up' below or choose Import CSV from the CSV menu.",
                        icon = Icons.Outlined.LocalGasStation
                      )
                    }
                  } else {
                    LazyColumn(
                      verticalArrangement = Arrangement.spacedBy(8.dp),
                      contentPadding = PaddingValues(bottom = 80.dp),
                      modifier = Modifier.weight(1f).fillMaxWidth()
                    ) {
                      items(fillUps) { fillUp ->
                        FillUpLogCard(
                          fillUp = fillUp,
                          onEditClick = { editingFillUp = fillUp }
                        )
                      }
                    }
                  }
                }
              }
              VehicleLogTab.ServiceLogs -> {
                ServiceLogsContent(
                  vehicleId = activeVehicle.id,
                  onImportClick = {
                    serviceDestination = activeVehicle.id
                    servicePicker.launch("*/*")
                  },
                  maintenance = maintenanceList,
                  onExportClick = {
                    val records = maintenanceList.filter { it.vehicleId == activeVehicle.id }
                    val names = tireSetMileage.associate { it.tireSet.id to it.tireSet.name }
                    export = CsvExport(
                      "Export Service Logs (CSV)",
                      FillUpCsvWriter.suggestedFileName(activeVehicle.make, activeVehicle.model, activeVehicle.year)
                        .removeSuffix("-fillups.csv") + "-service-logs.csv",
                      "${records.size} service records for this vehicle · headers: ${ServiceLogCsvWriter.HEADER}",
                      ServiceLogCsvWriter.write(records, names)
                    )
                    showExportSheet = true
                  },
                  tireSetMileage = tireSetMileage,
                  onEditMaintenance = { record ->
                    editingMaintenance = record
                    preferredTireSetId = null
                    showMaintenanceEditor = true
                  }
                )
              }
              VehicleLogTab.Payments -> {
                PaymentsContent(
                  payments = payments,
                  schedules = recurringPayments,
                  exportEnabled = payments.isNotEmpty() || recurringPayments.isNotEmpty(),
                  onImportClick = { paymentCsvLauncher.launch("*/*") },
                  onExportClick = {
                    val vehicle = selectedVehicle ?: return@PaymentsContent
                    export = CsvExport(
                      "Export Payments (CSV)",
                      PaymentCsvWriter.suggestedFileName(vehicle.make, vehicle.model, vehicle.year),
                      PaymentCsvWriter.summaryLabel(payments.size, recurringPayments.size),
                      PaymentCsvWriter.write(payments, recurringPayments)
                    )
                    showExportSheet = true
                  },
                  onEditPayment = { editingPayment = it },
                  onEditSchedule = { editingSchedule = it },
                  onStopSchedule = { stoppingSchedule = it }
                )
              }
            }
          }
        }
      }
    }
  }

  // --- POPUP DIALOGS ---

  if (showAddVehicle) {
    AddVehicleDialog(
      onDismiss = { showAddVehicle = false },
      onSave = { make, model, year, license ->
        viewModel.addVehicle(make, model, year, license)
        showAddVehicle = false
        Toast.makeText(context, "$make $model Added to Garage!", Toast.LENGTH_SHORT).show()
      }
    )
  }

  if (showAddFillUp) {
    AddFillUpDialog(
      onDismiss = { showAddFillUp = false },
      onSave = { tripMiles, gallons, pricePerGallon, odometer, date ->
        viewModel.addFillUp(tripMiles, gallons, pricePerGallon, odometer, date)
        showAddFillUp = false
        Toast.makeText(context, "Fill-up Saved!", Toast.LENGTH_SHORT).show()
      },
      initialDateMillis = nowMillis
    )
  }

  editingFillUp?.let { fillUp ->
    AddFillUpDialog(
      existing = fillUp,
      onDismiss = { editingFillUp = null },
      onSave = { tripMiles, gallons, pricePerGallon, odometer, date ->
        viewModel.updateFillUp(fillUp, tripMiles, gallons, pricePerGallon, odometer, date)
        editingFillUp = null
        Toast.makeText(context, "Fill-up updated!", Toast.LENGTH_SHORT).show()
      },
      onDelete = {
        viewModel.deleteFillUp(fillUp)
        editingFillUp = null
        Toast.makeText(context, "Fill-up deleted", Toast.LENGTH_SHORT).show()
      },
      initialDateMillis = fillUp.date
    )
  }

  if (showMaintenanceEditor) {
    val recordBeingEdited = editingMaintenance
    MaintenanceFormDialog(
      initial = recordBeingEdited,
      tireSets = tireSets,
      mountedTireSetId = mountedTireSetId,
      selectTireSetId = preferredTireSetId,
      onDismiss = {
        showMaintenanceEditor = false
        editingMaintenance = null
        preferredTireSetId = null
      },
      onSave = { result ->
        saveMaintenance(viewModel, recordBeingEdited, selectedVehicle?.id, result)
        showMaintenanceEditor = false
        editingMaintenance = null
        preferredTireSetId = null
        Toast.makeText(
          context,
          if (recordBeingEdited != null) "Service record updated" else "Servicing logged successfully!",
          Toast.LENGTH_SHORT
        ).show()
      },
      onDelete = recordBeingEdited?.let { record ->
        {
          viewModel.deleteMaintenance(record)
          showMaintenanceEditor = false
          editingMaintenance = null
          preferredTireSetId = null
          Toast.makeText(context, "Record deleted", Toast.LENGTH_SHORT).show()
        }
      },
      onAddTireSet = {
        editingTireSet = null
        showTireSetEditor = true
      },
      initialDateMillis = recordBeingEdited?.date ?: nowMillis
    )
  }

  if (showTireSetEditor) {
    TireSetFormDialog(
      initial = editingTireSet,
      onDismiss = {
        showTireSetEditor = false
        editingTireSet = null
      },
      onSave = { result ->
        val existing = editingTireSet
        if (existing == null) {
          viewModel.addTireSet(result.name, result.brand, result.size, result.purchaseDate) { id ->
            preferredTireSetId = id
          }
        } else {
          viewModel.updateTireSet(
            existing.copy(
              name = result.name,
              brand = result.brand,
              size = result.size,
              purchaseDate = result.purchaseDate
            )
          )
        }
        showTireSetEditor = false
        editingTireSet = null
        Toast.makeText(context, "Tire set saved", Toast.LENGTH_SHORT).show()
      },
      onDelete = editingTireSet?.let { set ->
        {
          viewModel.deleteTireSet(set) { result ->
            when (result) {
              is TireSetDeleteResult.Blocked -> tireSetDeleteMessage = result.message
              TireSetDeleteResult.Deleted -> {
                showTireSetEditor = false
                editingTireSet = null
                Toast.makeText(context, "${set.name} deleted", Toast.LENGTH_SHORT).show()
              }
            }
          }
        }
      },
      initialDateMillis = nowMillis
    )
  }

  tireSetDeleteMessage?.let { message ->
    AlertDialog(
      onDismissRequest = { tireSetDeleteMessage = null },
      title = { Text("Can't delete this tire set") },
      text = { Text(message) },
      confirmButton = {
        TextButton(onClick = { tireSetDeleteMessage = null }) {
          Text("OK")
        }
      }
    )
  }

  if (showMpgChart) {
    MpgHistoryChartDialog(
      fillUps = fillUps,
      onDismiss = { showMpgChart = false }
    )
  }

  if (showCostBreakdown) {
    val vehicle = selectedVehicle
    if (vehicle != null) {
      CostBreakdownDialog(
        vehicleLabel = "${vehicle.year} ${vehicle.make} ${vehicle.model}",
        cost = ownershipCost,
        onDismiss = { showCostBreakdown = false }
      )
    }
  }

  if (showAddPayment) {
    PaymentFormDialog(
      existing = null,
      onDismiss = { showAddPayment = false },
      onSave = { draft ->
        viewModel.addPayment(draft.type, draft.amount, draft.date, draft.note)
        showAddPayment = false
        Toast.makeText(context, "Payment saved", Toast.LENGTH_SHORT).show()
      },
      onSaveSchedule = { draft ->
        viewModel.addRecurringPayment(
          type = draft.type,
          amount = draft.amount,
          frequency = draft.frequency,
          dayOfMonth = draft.dayOfMonth,
          startDate = draft.startDate,
          note = draft.note,
          todayMillis = currentTimeMillis()
        )
        showAddPayment = false
        Toast.makeText(context, "Schedule saved", Toast.LENGTH_SHORT).show()
      },
      onDelete = null,
      initialDateMillis = nowMillis
    )
  }

  editingPayment?.let { payment ->
    PaymentFormDialog(
      existing = payment,
      onDismiss = { editingPayment = null },
      onSave = { draft ->
        viewModel.updatePayment(
          payment.copy(
            type = draft.type,
            amount = draft.amount,
            date = draft.date,
            note = draft.note
          )
        )
        editingPayment = null
        Toast.makeText(context, "Payment updated", Toast.LENGTH_SHORT).show()
      },
      onSaveSchedule = {},
      onDelete = {
        viewModel.deletePayment(payment)
        editingPayment = null
        Toast.makeText(context, "Payment deleted", Toast.LENGTH_SHORT).show()
      },
      initialDateMillis = payment.date
    )
  }

  editingSchedule?.let { schedule ->
    ScheduleFormDialog(
      schedule = schedule,
      onDismiss = { editingSchedule = null },
      onSave = { draft ->
        viewModel.updateRecurringPayment(
          schedule.copy(
            type = draft.type,
            amount = draft.amount,
            frequency = draft.frequency,
            dayOfMonth = draft.dayOfMonth,
            note = draft.note
          ),
          todayMillis = currentTimeMillis()
        )
        editingSchedule = null
        Toast.makeText(context, "Schedule updated", Toast.LENGTH_SHORT).show()
      }
    )
  }

  stoppingSchedule?.let { schedule ->
    AlertDialog(
      onDismissRequest = { stoppingSchedule = null },
      title = { Text("Stop this schedule?") },
      text = { Text("Payments already logged stay, and nothing else is added.") },
      confirmButton = {
        Button(
          onClick = {
            viewModel.stopRecurringPayment(schedule.id)
            stoppingSchedule = null
            Toast.makeText(context, "Schedule stopped", Toast.LENGTH_SHORT).show()
          },
          modifier = Modifier.testTag("confirm_stop_schedule"),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) {
          Text("Stop")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { stoppingSchedule = null },
          modifier = Modifier.testTag("cancel_stop_schedule")
        ) {
          Text("Cancel")
        }
      }
    )
  }

  hidePaymentsPrompt?.let { prompt ->
    HidePaymentsDialog(
      hasActiveSchedules = prompt.hasActiveSchedules,
      onHideAndKeep = {
        viewModel.hidePayments(prompt.vehicleId, stopSchedules = false)
        hidePaymentsPrompt = null
      },
      onHideAndStop = {
        viewModel.hidePayments(prompt.vehicleId, stopSchedules = true)
        hidePaymentsPrompt = null
      },
      onDismiss = { hidePaymentsPrompt = null }
    )
  }
  pendingPaymentImport?.let { pending ->
    ImportPaymentCsvPreviewDialog(
      vehicleLabel = pending.vehicleLabel,
      fileName = pending.fileName,
      preview = pending.preview,
      onDismiss = { pendingPaymentImport = null },
      onImport = {
        val request = pending
        pendingPaymentImport = null
        coroutineScope.launch {
          val result = viewModel.commitPaymentImport(
            request.vehicleId,
            request.preview,
            currentTimeMillis()
          )
          result.fold(
            onSuccess = { summary ->
              Toast.makeText(context, summary.message(), Toast.LENGTH_LONG).show()
            },
            onFailure = { error ->
              Toast.makeText(
                context,
                "Import failed: ${error.message ?: "Could not save those payments."}",
                Toast.LENGTH_LONG
              ).show()
            }
          )
        }
      }
    )
  }

  pendingImport?.let { pending ->
    ImportCsvPreviewDialog(
      vehicleLabel = pending.vehicleLabel,
      fileName = pending.fileName,
      preview = pending.preview,
      onDismiss = { pendingImport = null },
      onImport = {
        val request = pending
        pendingImport = null
        coroutineScope.launch {
          val result = viewModel.commitFillUpImport(request.vehicleId, request.preview)
          result.fold(
            onSuccess = { summary ->
              Toast.makeText(context, summary.message(), Toast.LENGTH_LONG).show()
            },
            onFailure = { error ->
              Toast.makeText(
                context,
                "Import failed: ${error.message ?: "Could not save those fill-ups."}",
                Toast.LENGTH_LONG
              ).show()
            }
          )
        }
      }
    )
  }

  val payload = export
  if (showExportSheet && payload != null) {
    ExportCsvSheet(
      title = payload.title,
      fileName = payload.fileName,
      summary = payload.summary,
      onDismiss = { showExportSheet = false },
      onSaveToDevice = {
        val name = payload.fileName
        showExportSheet = false
        saveCsvLauncher.launch(name)
      },
      onShare = {
        val name = payload.fileName
        val csv = payload.csv
        showExportSheet = false
        try {
          context.startActivity(FillUpCsvFiles.shareIntent(context, name, csv))
        } catch (e: Exception) {
          Toast.makeText(
            context,
            "Could not share CSV: ${e.localizedMessage ?: "unknown error"}",
            Toast.LENGTH_LONG
          ).show()
        }
      }
    )
  }
}

private data class CsvExport(val title: String, val fileName: String, val summary: String, val csv: String)

private data class BackupExport(
  val fileName: String,
  val json: String,
  val exportedAt: Long,
  val summary: String
)

private data class HidePaymentsPrompt(val vehicleId: Int, val hasActiveSchedules: Boolean)

enum class VehicleLogTab {
  FillUps,
  ServiceLogs,
  Payments
}

@Composable
internal fun CsvActionsButton(
  exportEnabled: Boolean,
  onImportClick: (() -> Unit)?,
  onExportClick: () -> Unit
) {
  var expanded by remember { mutableStateOf(false) }
  Box {
    OutlinedButton(
      onClick = { expanded = true },
      shape = RoundedCornerShape(8.dp),
      contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp),
      modifier = Modifier.height(34.dp).testTag("csv_menu_button")
    ) {
      Text(
        text = "CSV",
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold
      )
      Icon(
        imageVector = Icons.Filled.ArrowDropDown,
        contentDescription = "Open CSV menu",
        modifier = Modifier.size(18.dp)
      )
    }
    DropdownMenu(
      expanded = expanded,
      onDismissRequest = { expanded = false }
    ) {
      DropdownMenuItem(
        text = { Text("Import CSV") },
        enabled = onImportClick != null,
        onClick = {
          expanded = false
          onImportClick?.invoke()
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.FileUpload,
            contentDescription = null
          )
        },
        modifier = Modifier.testTag("import_csv_menu_item")
      )
      DropdownMenuItem(
        text = { Text("Export CSV") },
        enabled = exportEnabled,
        onClick = {
          expanded = false
          onExportClick()
        },
        leadingIcon = {
          Icon(
            imageVector = Icons.Outlined.FileDownload,
            contentDescription = null
          )
        },
        modifier = Modifier.testTag("export_csv_menu_item")
      )
    }
  }
}

private fun csvDisplayName(context: Context, uri: Uri, fallback: String = "fill-ups.csv"): String {
  context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
    val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
    if (index >= 0 && cursor.moveToFirst()) {
      cursor.getString(index)?.takeIf { it.isNotBlank() }?.let { return it }
    }
  }
  return uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: fallback
}

// --- SUB-COMPONENTS ---

@Composable
fun VehicleGarageCard(
  vehicle: Vehicle,
  isSelected: Boolean,
  onClick: () -> Unit,
  onDelete: () -> Unit,
  onHidePayments: () -> Unit,
  onShowPayments: () -> Unit
) {
  var showConfirmDelete by remember { mutableStateOf(false) }
  var showOverflowMenu by remember { mutableStateOf(false) }

  Card(
    modifier = Modifier
      .height(84.dp)
      .width(185.dp)
      .clip(RoundedCornerShape(16.dp))
      .clickable(onClick = onClick)
      .testTag("vehicle_card_${vehicle.id}"),
    colors = CardDefaults.cardColors(
      containerColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer
      } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
      }
    ),
    border = if (isSelected) {
      androidx.compose.foundation.BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
      androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
    }
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Column(
        modifier = Modifier
          .fillMaxSize()
          .padding(12.dp),
        verticalArrangement = Arrangement.SpaceBetween
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Top
        ) {
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "${vehicle.year}".uppercase(),
              style = MaterialTheme.typography.labelSmall,
              fontWeight = FontWeight.Bold,
              color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            )
            Text(
              text = vehicle.make,
              style = MaterialTheme.typography.titleMedium,
              fontWeight = FontWeight.Bold,
              maxLines = 1,
              overflow = TextOverflow.Ellipsis,
              color = MaterialTheme.colorScheme.onSurface
            )
          }

          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            if (isSelected) {
              Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Active Indicator",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
              )
            }
            Box {
              IconButton(
                onClick = { showOverflowMenu = true },
                modifier = Modifier
                  .size(24.dp)
                  .testTag("vehicle_overflow_${vehicle.id}")
              ) {
                Icon(
                  imageVector = Icons.Default.MoreVert,
                  contentDescription = "Vehicle options",
                  tint = MaterialTheme.colorScheme.onSurfaceVariant,
                  modifier = Modifier.size(18.dp)
                )
              }
              DropdownMenu(
                expanded = showOverflowMenu,
                onDismissRequest = { showOverflowMenu = false },
                shape = RoundedCornerShape(16.dp),
                containerColor = MaterialTheme.colorScheme.surface
              ) {
                if (vehicle.paymentsHidden) {
                  DropdownMenuItem(
                    text = { Text("Show Payments tab", fontWeight = FontWeight.SemiBold) },
                    onClick = {
                      showOverflowMenu = false
                      onShowPayments()
                    },
                    modifier = Modifier.testTag("show_payments_menu_${vehicle.id}")
                  )
                } else {
                  DropdownMenuItem(
                    text = { Text("Hide Payments tab", fontWeight = FontWeight.SemiBold) },
                    onClick = {
                      showOverflowMenu = false
                      onHidePayments()
                    },
                    modifier = Modifier.testTag("hide_payments_menu_${vehicle.id}")
                  )
                }
                DropdownMenuItem(
                  text = {
                    Text(
                      text = "Delete vehicle",
                      color = MaterialTheme.colorScheme.error,
                      fontWeight = FontWeight.SemiBold
                    )
                  },
                  leadingIcon = {
                    Icon(
                      imageVector = Icons.Default.Delete,
                      contentDescription = null,
                      tint = MaterialTheme.colorScheme.error
                    )
                  },
                  onClick = {
                    showOverflowMenu = false
                    showConfirmDelete = true
                  },
                  modifier = Modifier.testTag("delete_vehicle_menu_${vehicle.id}")
                )
              }
            }
          }
        }

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.Bottom
        ) {
          Text(
            text = vehicle.model,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          
          if (vehicle.licensePlate.isNotBlank()) {
            Box(
              modifier = Modifier
                .background(
                  color = MaterialTheme.colorScheme.surface.copy(alpha = 0.5f),
                  shape = RoundedCornerShape(4.dp)
                )
                .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
              Text(
                text = vehicle.licensePlate.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                fontSize = 9.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
              )
            }
          }
        }
      }
    }
  }

  if (showConfirmDelete) {
    AlertDialog(
      onDismissRequest = { showConfirmDelete = false },
      modifier = Modifier.testTag("delete_vehicle_confirm"),
      title = { Text("Delete ${vehicle.year} ${vehicle.make} ${vehicle.model}?") },
      text = {
        Text("This removes all its fill-ups, service records, and tire sets. This can't be undone.")
      },
      confirmButton = {
        Button(
          onClick = {
            onDelete()
            showConfirmDelete = false
          },
          modifier = Modifier.testTag("confirm_delete_vehicle"),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showConfirmDelete = false },
          modifier = Modifier.testTag("cancel_delete_vehicle")
        ) {
          Text("Cancel")
        }
      }
    )
  }
}

@Composable
fun EmptyGarageState(onAddClick: () -> Unit) {
  Box(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 40.dp),
    contentAlignment = Alignment.Center
  ) {
    Card(
      modifier = Modifier.fillMaxWidth(),
      colors = CardDefaults.cardColors(
        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
      ),
      shape = RoundedCornerShape(24.dp)
    ) {
      Column(
        modifier = Modifier
          .fillMaxWidth()
          .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
      ) {
        Box(
          modifier = Modifier
            .size(72.dp)
            .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f), CircleShape),
          contentAlignment = Alignment.Center
        ) {
          Icon(
            imageVector = Icons.Default.DirectionsCar,
            contentDescription = "Car Silhouette",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(38.dp)
          )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
          text = "Your Garage is Empty",
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
          text = "Add your vehicle details (Make and Model) to start tracking gas mileage, fill-ups, and cost breakdown easily.",
          style = MaterialTheme.typography.bodyMedium,
          color = MaterialTheme.colorScheme.outline,
          textAlign = TextAlign.Center,
          modifier = Modifier.padding(horizontal = 16.dp)
        )
        Spacer(modifier = Modifier.height(24.dp))
        Button(
          onClick = onAddClick,
          modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag("add_first_vehicle_btn")
        ) {
          Icon(imageVector = Icons.Default.Add, contentDescription = "AddIcon")
          Spacer(modifier = Modifier.width(8.dp))
          Text("Add Your First Vehicle", fontWeight = FontWeight.Bold)
        }
      }
    }
  }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun VehicleDashboardStats(
  stats: VehicleStats,
  ownershipCost: OwnershipCost,
  lastOilChangeMiles: String,
  tireSetMileage: List<TireSetMileage>,
  mountedTireSetId: Int?,
  onStatsClick: () -> Unit,
  onOpenCostBreakdown: () -> Unit,
  onAddTireSet: () -> Unit,
  onEditTireSet: (TireSet) -> Unit
) {
  var expanded by rememberSaveable { mutableStateOf(false) }
  val chevronRotation by animateFloatAsState(
    targetValue = if (expanded) 90f else 0f,
    label = "efficiencyChevronRotation"
  )
  val toggleDescription = if (expanded) "Show fewer stats" else "Show more stats"
  val haptic = LocalHapticFeedback.current

  Card(
    modifier = Modifier
      .fillMaxWidth()
      .clip(RoundedCornerShape(28.dp))
      .testTag("dashboard_stats_card"),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceVariant
    ),
    border = androidx.compose.foundation.BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outline.copy(alpha = 0.15f)
    )
  ) {
    Column(
      modifier = Modifier
        .fillMaxWidth()
        .padding(20.dp)
    ) {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.Bottom
      ) {
        Column(
          modifier = Modifier
            .weight(1f)
            .heightIn(min = 48.dp)
            .testTag("efficiency_toggle")
            .semantics { contentDescription = toggleDescription }
            .combinedClickable(
              onClick = { expanded = !expanded },
              onLongClickLabel = "Open MPG chart",
              onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onStatsClick()
              }
            )
        ) {
          DashboardStatLabel("Efficiency")
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
          ) {
            Icon(
              imageVector = Icons.Filled.ChevronRight,
              contentDescription = null,
              tint = MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier
                .size(28.dp)
                .rotate(chevronRotation)
            )
            Text(
              text = if (stats.averageMpg > 0) String.format(Locale.getDefault(), "%.1f", stats.averageMpg) else "--",
              fontSize = 38.sp,
              fontWeight = FontWeight.Black,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              softWrap = false
            )
            DashboardStatUnit("MPG")
          }
        }

        Column(
          modifier = Modifier
            .weight(1f)
            .testTag("last_oil_change_tile")
        ) {
          DashboardStatLabel("Last Oil Change")
          FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.Bottom
          ) {
            Text(
              text = lastOilChangeMiles,
              fontSize = oilMilesFontSize(lastOilChangeMiles),
              fontWeight = FontWeight.Black,
              color = MaterialTheme.colorScheme.onSurfaceVariant,
              maxLines = 1,
              softWrap = false
            )
            if (lastOilChangeMiles != "\u2014") {
              DashboardStatUnit("Miles")
            }
          }
        }
      }

      AnimatedVisibility(visible = expanded) {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .padding(top = 16.dp),
          verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            MiniDashboardGridCard(
              title = "Fuel + service",
              value = formatCurrency(stats.overallTotalSpent),
              modifier = Modifier.weight(1f).testTag("fuel_service_tile")
            )
            MiniDashboardGridCard(
              title = "Current Mileage",
              value = if (stats.latestOdometer > 0) String.format(Locale.getDefault(), "%,.0f mi", stats.latestOdometer) else "-- mi",
              modifier = Modifier.weight(1f)
            )
          }

          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
          ) {
            MiniDashboardGridCard(
              title = "Gas Costs",
              value = formatCurrency(stats.totalFuelSpent),
              modifier = Modifier.weight(1f)
            )
            MiniDashboardGridCard(
              title = "Service Repairs",
              value = formatCurrency(stats.totalMaintenanceCost),
              modifier = Modifier.weight(1f)
            )
          }

          OwnershipCostRow(
            cost = ownershipCost,
            onTotalCostClick = onOpenCostBreakdown
          )

          TireSetsDashboardSection(
            mileage = tireSetMileage,
            mountedTireSetId = mountedTireSetId,
            onAdd = onAddTireSet,
            onEdit = onEditTireSet
          )
        }
      }
    }
  }
}

@Composable
private fun DashboardStatLabel(text: String) {
  Text(
    text = text.uppercase(),
    style = MaterialTheme.typography.labelSmall,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
    letterSpacing = 1.5.sp,
    maxLines = 2,
    overflow = TextOverflow.Ellipsis
  )
}

@Composable
private fun DashboardStatUnit(text: String) {
  Text(
    text = text.uppercase(),
    fontSize = 14.sp,
    fontWeight = FontWeight.Bold,
    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
    maxLines = 1,
    softWrap = false,
    modifier = Modifier.padding(bottom = 6.dp)
  )
}

private fun oilMilesFontSize(value: String) = when {
  value.length >= 7 -> 24.sp
  value.length >= 6 -> 28.sp
  else -> 38.sp
}

@Composable
fun MiniDashboardGridCard(
  title: String,
  value: String,
  modifier: Modifier = Modifier
) {
  Box(
    modifier = modifier
      .semantics(mergeDescendants = true) {}
      .background(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.5f),
        shape = RoundedCornerShape(16.dp)
      )
      .padding(12.dp)
  ) {
    Column(
      verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
      Text(
        text = title.uppercase(),
        fontSize = 9.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
        letterSpacing = 0.5.sp
      )
      Text(
        text = value,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground
      )
    }
  }
}

@Composable
fun TabSegmentControl(
  tabs: List<VehicleLogTab>,
  selectedTab: VehicleLogTab,
  onTabSelected: (VehicleLogTab) -> Unit
) {
  Card(
    modifier = Modifier
      .fillMaxWidth()
      .height(52.dp),
    shape = RoundedCornerShape(12.dp),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
    ),
    border = androidx.compose.foundation.BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outline.copy(alpha = 0.1f)
    )
  ) {
    Row(
      modifier = Modifier
        .fillMaxSize()
        .padding(4.dp),
      horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
      val compact = tabs.size > 2
      tabs.forEach { tab ->
        val selected = tab == selectedTab
        Box(
          modifier = Modifier
            .weight(1f)
            .fillMaxHeight()
            .clip(RoundedCornerShape(8.dp))
            .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
            .clickable { onTabSelected(tab) }
            .testTag(tab.testTag),
          contentAlignment = Alignment.Center
        ) {
          Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
          ) {
            Icon(
              imageVector = if (selected) tab.filledIcon else tab.outlinedIcon,
              contentDescription = tab.iconDescription,
              tint = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
              modifier = Modifier.size(if (compact) 16.dp else 18.dp)
            )
            Spacer(modifier = Modifier.width(if (compact) 4.dp else 6.dp))
            Text(
              text = tab.label,
              fontWeight = FontWeight.Bold,
              fontSize = if (compact) 12.sp else 14.sp,
              maxLines = 1,
              softWrap = false,
              overflow = TextOverflow.Ellipsis,
              color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
            )
          }
        }
      }
    }
  }
}

private val VehicleLogTab.label: String
  get() = when (this) {
    VehicleLogTab.FillUps -> "Gas Fill-ups"
    VehicleLogTab.ServiceLogs -> "Service Logs"
    VehicleLogTab.Payments -> "Payments"
  }

private val VehicleLogTab.testTag: String
  get() = when (this) {
    VehicleLogTab.FillUps -> "gas_tab"
    VehicleLogTab.ServiceLogs -> "maintenance_tab"
    VehicleLogTab.Payments -> "payments_tab"
  }

private val VehicleLogTab.iconDescription: String
  get() = when (this) {
    VehicleLogTab.FillUps -> "Gas Tab Icon"
    VehicleLogTab.ServiceLogs -> "Service Tab Icon"
    VehicleLogTab.Payments -> "Payments Tab Icon"
  }

private val VehicleLogTab.filledIcon: ImageVector
  get() = when (this) {
    VehicleLogTab.FillUps -> Icons.Filled.LocalGasStation
    VehicleLogTab.ServiceLogs -> Icons.Filled.Build
    VehicleLogTab.Payments -> Icons.Filled.Payments
  }

private val VehicleLogTab.outlinedIcon: ImageVector
  get() = when (this) {
    VehicleLogTab.FillUps -> Icons.Outlined.LocalGasStation
    VehicleLogTab.ServiceLogs -> Icons.Outlined.Build
    VehicleLogTab.Payments -> Icons.Outlined.Payments
  }

@Composable
fun EmptyLogsState(
  title: String,
  subtitle: String,
  icon: ImageVector
) {
  Column(
    modifier = Modifier
      .fillMaxWidth()
      .padding(vertical = 40.dp, horizontal = 16.dp),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.Center
  ) {
    Icon(
      imageVector = icon,
      contentDescription = null,
      tint = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
      modifier = Modifier.size(48.dp)
    )
    Spacer(modifier = Modifier.height(12.dp))
    Text(
      text = title,
      style = MaterialTheme.typography.titleMedium,
      fontWeight = FontWeight.Bold,
      color = MaterialTheme.colorScheme.onSurface
    )
    Spacer(modifier = Modifier.height(6.dp))
    Text(
      text = subtitle,
      style = MaterialTheme.typography.bodyMedium,
      color = MaterialTheme.colorScheme.outline,
      textAlign = TextAlign.Center
    )
  }
}

@Composable
fun FillUpLogCard(
  fillUp: FillUp,
  onEditClick: () -> Unit
) {
  val formattedDate = remember(fillUp.date) { formatDate(fillUp.date) }
  val mpg = remember(fillUp.tripMiles, fillUp.gallons) {
    if (fillUp.gallons > 0) fillUp.tripMiles / fillUp.gallons else 0.0
  }

  Card(
    modifier = Modifier.fillMaxWidth(),
    colors = CardDefaults.cardColors(
      containerColor = MaterialTheme.colorScheme.surface
    ),
    border = androidx.compose.foundation.BorderStroke(
      width = 1.dp,
      color = MaterialTheme.colorScheme.outline.copy(alpha = 0.12f)
    ),
    shape = RoundedCornerShape(12.dp)
  ) {
    Row(
      modifier = Modifier
        .fillMaxWidth()
        .padding(14.dp),
      verticalAlignment = Alignment.CenterVertically
    ) {
      // Metric Highlight (computed MPG)
      Box(
        modifier = Modifier
          .size(54.dp)
          .background(
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f),
            shape = RoundedCornerShape(10.dp)
          ),
        contentAlignment = Alignment.Center
      ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
          Text(
            text = String.format(Locale.getDefault(), "%.1f", mpg),
            fontWeight = FontWeight.Black,
            fontSize = 16.sp,
            color = MaterialTheme.colorScheme.primary
          )
          Text(
            text = "MPG",
            fontWeight = FontWeight.Bold,
            fontSize = 9.sp,
            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f)
          )
        }
      }

      Spacer(modifier = Modifier.width(14.dp))

      Column(modifier = Modifier.weight(1f)) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = formattedDate,
            fontWeight = FontWeight.Bold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurface
          )
          Spacer(modifier = Modifier.weight(1f))
          Text(
            text = "${formatCurrency(fillUp.gallons * fillUp.pricePerGallon)} Total",
            fontWeight = FontWeight.ExtraBold,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
          TextButton(
            onClick = onEditClick,
            modifier = Modifier.testTag("edit_fill_up_${fillUp.id}"),
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
          ) {
            Text(
              text = "Edit",
              fontWeight = FontWeight.Bold,
              fontSize = 13.sp
            )
          }
        }

        Spacer(modifier = Modifier.height(4.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "${fillUp.tripMiles} mi · ${fillUp.gallons} gal @ ${formatCurrency(fillUp.pricePerGallon)}/gal",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.outline,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = fillUp.odometer?.let { "Odo: ${String.format(Locale.getDefault(), "%,.0f", it)}" } ?: "Odo: --",
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.outline,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false
          )
        }
      }
    }
  }
}

@Composable
fun AddVehicleDialog(
  onDismiss: () -> Unit,
  onSave: (String, String, Int, String) -> Unit
) {
  var make by remember { mutableStateOf("") }
  var model by remember { mutableStateOf("") }
  var year by remember { mutableStateOf("") }
  var license by remember { mutableStateOf("") }

  var makeError by remember { mutableStateOf(false) }
  var modelError by remember { mutableStateOf(false) }
  var yearError by remember { mutableStateOf(false) }

  CustomDialogEnvelope(
    title = "Add Vehicle Details",
    onDismiss = onDismiss,
    onSave = {
      makeError = make.isBlank()
      modelError = model.isBlank()
      val yearVal = year.toIntOrNull()
      yearError = yearVal == null || yearVal < 1886 || yearVal > 2100

      if (!makeError && !modelError && !yearError) {
        onSave(make.trim(), model.trim(), year.toInt(), license.trim())
      }
    }
  ) {
    OutlinedTextField(
      value = make,
      onValueChange = {
        make = it
        makeError = false
      },
      label = { Text("Make (e.g., Toyota, Ford)") },
      isError = makeError,
      supportingText = if (makeError) { { Text("Make is required") } } else null,
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("vehicle_make_input")
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = model,
      onValueChange = {
        model = it
        modelError = false
      },
      label = { Text("Model (e.g., Prius, Camry)") },
      isError = modelError,
      supportingText = if (modelError) { { Text("Model is required") } } else null,
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("vehicle_model_input")
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = year,
      onValueChange = {
        year = it
        yearError = false
      },
      label = { Text("Model Year (e.g., 2022)") },
      isError = yearError,
      supportingText = if (yearError) { { Text("Enter a valid year (1886 - 2100)") } } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("vehicle_year_input")
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = license,
      onValueChange = { license = it },
      label = { Text("License Plate (Optional)") },
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("vehicle_license_input")
    )
  }
}

@Composable
fun AddFillUpDialog(
  onDismiss: () -> Unit,
  onSave: (Double, Double, Double, Double?, Long) -> Unit,
  initialDateMillis: Long = System.currentTimeMillis(),
  existing: FillUp? = null,
  onDelete: (() -> Unit)? = null
) {
  var tripMiles by remember { mutableStateOf(existing?.tripMiles?.let(::formatEditableNumber).orEmpty()) }
  var gallons by remember { mutableStateOf(existing?.gallons?.let(::formatEditableNumber).orEmpty()) }
  var pricePerGallon by remember { mutableStateOf(existing?.pricePerGallon?.let(::formatEditableNumber).orEmpty()) }
  var odometer by remember { mutableStateOf(existing?.odometer?.let(::formatEditableNumber).orEmpty()) }
  var dateTimestamp by remember {
    mutableStateOf(
      Calendar.getInstance().apply {
        timeInMillis = existing?.date ?: initialDateMillis
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
      }.timeInMillis
    )
  }
  var showDeleteConfirm by remember { mutableStateOf(false) }
  var tripError by remember { mutableStateOf(false) }
  var gallonsError by remember { mutableStateOf(false) }
  var priceError by remember { mutableStateOf(false) }
  var odoError by remember { mutableStateOf(false) }

  val context = LocalContext.current

  val editing = existing != null && onDelete != null

  if (showDeleteConfirm && onDelete != null) {
    AlertDialog(
      onDismissRequest = { showDeleteConfirm = false },
      modifier = Modifier.testTag("delete_fill_up_confirm"),
      title = { Text("Delete Fill-up?") },
      text = {
        Text("Are you sure you want to delete this fill-up? This cannot be undone.")
      },
      confirmButton = {
        Button(
          onClick = onDelete,
          modifier = Modifier.testTag("confirm_delete_fill_up"),
          colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
        ) {
          Text("Delete")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showDeleteConfirm = false },
          modifier = Modifier.testTag("cancel_delete_fill_up")
        ) {
          Text("Cancel")
        }
      }
    )
    return
  }

  CustomDialogEnvelope(
    title = if (editing) "Edit Fill-up" else "Log Gas Fill-Up",
    onDismiss = onDismiss,
    onSave = {
      val tripVal = tripMiles.toDoubleOrNull()
      val galsVal = gallons.toDoubleOrNull()
      val priceVal = pricePerGallon.toDoubleOrNull()
      val odoVal = if (odometer.isNotBlank()) odometer.toDoubleOrNull() else null

      tripError = tripVal == null || tripVal <= 0
      gallonsError = galsVal == null || galsVal <= 0
      priceError = priceVal == null || priceVal <= 0
      odoError = odometer.isNotBlank() && (odoVal == null || odoVal < 0)

      if (!tripError && !gallonsError && !priceError && !odoError) {
        onSave(tripVal!!, galsVal!!, priceVal!!, odoVal, dateTimestamp)
      }
    }
  ) {
    OutlinedTextField(
      value = tripMiles,
      onValueChange = {
        tripMiles = it
        tripError = false
      },
      label = { Text("Trip Miles") },
      isError = tripError,
      supportingText = if (tripError) { { Text("Enter a positive number") } } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("trip_miles_input")
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = gallons,
      onValueChange = {
        gallons = it
        gallonsError = false
      },
      label = { Text("Gallons Purchased") },
      isError = gallonsError,
      supportingText = if (gallonsError) { { Text("Enter a positive number") } } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("gallons_input")
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = pricePerGallon,
      onValueChange = {
        pricePerGallon = it
        priceError = false
      },
      label = { Text("Price per Gallon ($)") },
      isError = priceError,
      supportingText = if (priceError) { { Text("Enter positive dollar value") } } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("price_input")
    )

    Spacer(modifier = Modifier.height(8.dp))

    OutlinedTextField(
      value = odometer,
      onValueChange = {
        odometer = it
        odoError = false
      },
      label = { Text("Odometer Reading (Optional)") },
      isError = odoError,
      supportingText = if (odoError) { { Text("Enter a valid odometer reading") } } else null,
      keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
      singleLine = true,
      modifier = Modifier.fillMaxWidth().testTag("odo_input")
    )

    Spacer(modifier = Modifier.height(14.dp))

    Row(
      modifier = Modifier.fillMaxWidth(),
      horizontalArrangement = Arrangement.SpaceBetween,
      verticalAlignment = Alignment.CenterVertically
    ) {
      Text(
        text = "Date: ${formatDate(dateTimestamp)}",
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Bold
      )
      TextButton(
        onClick = {
          val calendar = Calendar.getInstance().apply { timeInMillis = dateTimestamp }
          DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
              val updateCalendar = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, dayOfMonth)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
              }
              dateTimestamp = updateCalendar.timeInMillis
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
          ).show()
        }
      ) {
        Icon(imageVector = Icons.Default.CalendarToday, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text("Change Date")
      }
    }

    if (editing) {
      Spacer(modifier = Modifier.height(16.dp))
      OutlinedButton(
        onClick = { showDeleteConfirm = true },
        modifier = Modifier
          .fillMaxWidth()
          .testTag("delete_fill_up_button"),
        colors = ButtonDefaults.outlinedButtonColors(
          contentColor = MaterialTheme.colorScheme.error
        ),
        border = androidx.compose.foundation.BorderStroke(
          width = 1.dp,
          color = MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
        )
      ) {
        Icon(
          imageVector = Icons.Default.DeleteOutline,
          contentDescription = null,
          modifier = Modifier.size(18.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text("Delete fill-up", fontWeight = FontWeight.SemiBold)
      }
    }
  }
}

private fun saveMaintenance(
  viewModel: VehicleViewModel,
  existing: Maintenance?,
  selectedVehicleId: Int?,
  result: MaintenanceFormResult
) {
  val vehicleId = existing?.vehicleId ?: selectedVehicleId ?: return
  val entry = Maintenance(
    id = existing?.id ?: 0,
    vehicleId = vehicleId,
    title = result.title,
    cost = result.cost,
    odometer = result.odometer,
    date = result.date,
    hours = result.hours,
    type = result.type,
    description = result.description,
    tireSetId = result.tireSetId
  )
  if (existing == null) {
    viewModel.addMaintenance(entry)
  } else {
    viewModel.updateMaintenance(entry)
  }
}

// Dialog Wrapper layout for consistent material polish and elevation
@Composable
fun CustomDialogEnvelope(
  title: String,
  onDismiss: () -> Unit,
  onSave: () -> Unit,
  saveButtonText: String = "Save details",
  saveEnabled: Boolean = true,
  saveButtonTag: String? = null,
  subtitle: String? = null,
  content: @Composable ColumnScope.() -> Unit
) {
  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth(0.92f)
        .padding(16.dp)
        .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.2f), RoundedCornerShape(24.dp)),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.background)
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxWidth()
      ) {
        Text(
          text = title,
          style = MaterialTheme.typography.titleLarge,
          fontWeight = FontWeight.Bold,
          color = MaterialTheme.colorScheme.onBackground
        )

        if (!subtitle.isNullOrBlank()) {
          Spacer(modifier = Modifier.height(2.dp))
          Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
          )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Column(
          modifier = Modifier.fillMaxWidth()
        ) {
          content()
        }

        Spacer(modifier = Modifier.height(24.dp))

        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.End,
          verticalAlignment = Alignment.CenterVertically
        ) {
          TextButton(onClick = onDismiss) {
            Text("Cancel", fontWeight = FontWeight.SemiBold)
          }
          Spacer(modifier = Modifier.width(8.dp))
          Button(
            onClick = onSave,
            enabled = saveEnabled,
            shape = RoundedCornerShape(10.dp),
            modifier = if (saveButtonTag != null) Modifier.testTag(saveButtonTag) else Modifier
          ) {
            Text(saveButtonText, fontWeight = FontWeight.Bold)
          }
        }
      }
    }
  }
}

// --- CORE UTILITY HELPERS ---

private fun formatEditableNumber(value: Double): String {
  return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
}

private fun formatDate(timestamp: Long): String {
  val sdf = SimpleDateFormat("MM/dd/yyyy", Locale.getDefault())
  return sdf.format(Date(timestamp))
}

private fun formatCurrency(amount: Double): String {
  val format = NumberFormat.getCurrencyInstance(Locale.getDefault())
  return format.format(amount)
}

@Composable
fun MpgHistoryChartDialog(
  fillUps: List<FillUp>,
  onDismiss: () -> Unit
) {
  val last30FillUps = remember(fillUps) {
    fillUps.filter { it.gallons > 0 }
      .sortedBy { it.date }
      .takeLast(30)
  }

  Dialog(
    onDismissRequest = onDismiss,
    properties = DialogProperties(usePlatformDefaultWidth = false)
  ) {
    Card(
      modifier = Modifier
        .fillMaxWidth(0.95f)
        .height(500.dp)
        .padding(16.dp),
      shape = RoundedCornerShape(24.dp),
      colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
      Column(
        modifier = Modifier
          .padding(20.dp)
          .fillMaxSize()
      ) {
        Row(
          modifier = Modifier.fillMaxWidth(),
          horizontalArrangement = Arrangement.SpaceBetween,
          verticalAlignment = Alignment.CenterVertically
        ) {
          Text(
            text = "MPG History (Last 30)",
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
          )
          IconButton(onClick = onDismiss) {
            Icon(Icons.Default.Close, contentDescription = "Close")
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        if (last30FillUps.size < 2) {
          Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Text("Add more fill-ups to view history chart", textAlign = TextAlign.Center)
          }
        } else {
          MpgLineChart(
            data = last30FillUps,
            modifier = Modifier
              .weight(1f)
              .fillMaxWidth()
          )
        }
        
        Spacer(modifier = Modifier.height(8.dp))
        
        Text(
          text = "Horizontal Axis: Date | Vertical Axis: MPG",
          style = MaterialTheme.typography.labelSmall,
          color = MaterialTheme.colorScheme.outline,
          modifier = Modifier.fillMaxWidth(),
          textAlign = TextAlign.Center
        )
      }
    }
  }
}

private fun formatShortDate(timestamp: Long): String {
  val sdf = SimpleDateFormat("MM/dd", Locale.getDefault())
  return sdf.format(Date(timestamp))
}

@Composable
fun MpgLineChart(
  data: List<FillUp>,
  modifier: Modifier = Modifier
) {
  val primaryColor = MaterialTheme.colorScheme.primary
  val secondaryColor = MaterialTheme.colorScheme.secondary
  val outline = MaterialTheme.colorScheme.outline
  val textMeasurer = rememberTextMeasurer()
  val labelStyle = MaterialTheme.typography.labelSmall.copy(
    color = MaterialTheme.colorScheme.onSurface,
    fontSize = 9.sp
  )
  
  Canvas(modifier = modifier.padding(bottom = 40.dp, start = 60.dp, end = 20.dp, top = 20.dp)) {
    val width = size.width
    val height = size.height
    
    val mpgs = data.map { it.tripMiles / it.gallons }
    val dates = data.map { it.date.toDouble() }
    
    val minMpg = mpgs.minOrNull() ?: 0.0
    val maxMpg = mpgs.maxOrNull() ?: 1.0
    val minDate = dates.minOrNull() ?: 0.0
    val maxDate = dates.maxOrNull() ?: 1.0
    
    val mpgRange = (maxMpg - minMpg).coerceAtLeast(1.0)
    val dateRange = (maxDate - minDate).coerceAtLeast(1.0)
    
    // Grid and Axes
    drawLine(
      color = outline,
      start = Offset(0f, 0f),
      end = Offset(0f, height),
      strokeWidth = 2f
    )
    drawLine(
      color = outline,
      start = Offset(0f, height),
      end = Offset(width, height),
      strokeWidth = 2f
    )
    
    // Scale points
    val points = data.map { fillUp ->
      val mpg = fillUp.tripMiles / fillUp.gallons
      // Date on X axis: older (minDate) at left (x=0), newer (maxDate) at right (x=width)
      val x = ((fillUp.date - minDate) / dateRange * width).toFloat()
      // MPG on Y axis: higher MPG at top (y=0), lower MPG at bottom (y=height)
      val y = (height - ((mpg - minMpg) / mpgRange * height)).toFloat()
      Offset(x, y)
    }
    
    // Draw connections
    val path = androidx.compose.ui.graphics.Path().apply {
      if (points.isNotEmpty()) {
        moveTo(points.first().x, points.first().y)
        for (i in 1 until points.size) {
          lineTo(points[i].x, points[i].y)
        }
      }
    }
    
    drawPath(
      path = path,
      color = primaryColor,
      style = androidx.compose.ui.graphics.drawscope.Stroke(width = 4f)
    )
    
    // Draw points and labels
    data.zip(points).forEach { (fillUp, point) ->
      drawCircle(
        color = secondaryColor,
        radius = 6f,
        center = point
      )
      
      // MPG Label on Y axis
      val mpg = fillUp.tripMiles / fillUp.gallons
      val mpgText = String.format(Locale.getDefault(), "%.1f", mpg)
      val mpgResult = textMeasurer.measure(mpgText, labelStyle)
      drawText(
        textLayoutResult = mpgResult,
        topLeft = Offset(-mpgResult.size.width - 15f, point.y - mpgResult.size.height / 2f)
      )
      
      // Date Label on X axis
      val dateText = formatShortDate(fillUp.date)
      val dateResult = textMeasurer.measure(dateText, labelStyle)
      drawText(
        textLayoutResult = dateResult,
        topLeft = Offset(point.x - dateResult.size.width / 2f, height + 8f)
      )
    }
  }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true)
@Composable
fun MpgHistoryChartDialogPreview() {
  MyApplicationTheme {
    val sampleFillUps = listOf(
      FillUp(id = 1, vehicleId = 1, tripMiles = 300.0, gallons = 10.0, pricePerGallon = 3.5, odometer = 1000.0, date = 1717142400000L), // June 1
      FillUp(id = 2, vehicleId = 1, tripMiles = 320.0, gallons = 10.5, pricePerGallon = 3.6, odometer = 1320.0, date = 1717228800000L), // June 2
      FillUp(id = 3, vehicleId = 1, tripMiles = 280.0, gallons = 9.0, pricePerGallon = 3.4, odometer = 1600.0, date = 1717315200000L),  // June 3
      FillUp(id = 4, vehicleId = 1, tripMiles = 350.0, gallons = 11.0, pricePerGallon = 3.7, odometer = 1950.0, date = 1717401600000L)  // June 4
    )
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
      MpgHistoryChartDialog(
        fillUps = sampleFillUps,
        onDismiss = {}
      )
    }
  }
}
