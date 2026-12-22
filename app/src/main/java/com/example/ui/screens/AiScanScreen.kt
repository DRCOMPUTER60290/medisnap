package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Description
import com.example.data.api.GeminiModelOption
import com.example.data.api.GeminiScannerService
import com.example.data.api.PrescriptionScanResult
import com.example.data.api.PrescriptionScannerService
import com.example.data.api.ScannedMedicationResult
import com.example.data.model.Medication
import com.example.data.repository.PrescriptionAction
import com.example.data.repository.PrescriptionApplySummary
import com.example.data.repository.PrescriptionProposal
import com.example.data.repository.PrescriptionReconciler
import com.example.ui.theme.PremiumBlueGradient
import com.example.ui.theme.PremiumTealGradient
import com.example.vigilance.matching.MedicationIdentifier
import com.example.vigilance.model.MatchLevel
import com.example.vigilance.model.VigilanceAlertEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ScanMode(val labelFr: String) {
    MEDICATION_BOX("Boîte / Lot"),
    PRESCRIPTION("Ordonnance")
}

data class SampleScanPreset(
    val title: String,
    val subtitle: String,
    val iconEmoji: String,
    val hint: String
)

val SAMPLE_SCAN_PRESETS = listOf(
    SampleScanPreset("Doliprane 1g", "Boîte 8 comprimés", "💊", "Doliprane 1000 mg comprimé effervescent"),
    SampleScanPreset("Amoxicilline", "Antibiotique 500mg", "🦠", "Amoxicilline 500 mg gélules"),
    SampleScanPreset("Spasfon 80mg", "Antispasmodique", "⚡", "Spasfon 80 mg comprimé enrobé"),
    SampleScanPreset("Augmentin 1g", "Ordonnance Pédiatrique", "📄", "Augmentin 1g/125mg sachet pour suspension buvable")
)

private fun createScanPhotoUri(context: Context): Uri {
    val scanDir = File(context.cacheDir, "scans").apply { mkdirs() }
    val photoFile = File(scanDir, "med_scan_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(
        context,
        "${context.packageName}.fileprovider",
        photoFile
    )
}

private fun decodeSampledBitmap(context: Context, uri: Uri, maxDim: Int = 1280): Bitmap? {
    val resolver = context.contentResolver
    val boundsOptions = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, boundsOptions)
    }

    val width = boundsOptions.outWidth
    val height = boundsOptions.outHeight
    var sampleSize = 1
    if (width > 0 && height > 0 && (width > maxDim || height > maxDim)) {
        val halfW = width / 2
        val halfH = height / 2
        while (halfW / sampleSize >= maxDim && halfH / sampleSize >= maxDim) {
            sampleSize *= 2
        }
    }

    val decodeOptions = BitmapFactory.Options().apply { inSampleSize = sampleSize }
    val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
    } ?: return null

    val rotationDegrees = try {
        resolver.openInputStream(uri)?.use { exifStream ->
            val exif = ExifInterface(exifStream)
            when (exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) {
                ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                else -> 0f
            }
        } ?: 0f
    } catch (_: Exception) {
        0f
    }

    if (rotationDegrees == 0f) return rawBitmap
    val matrix = Matrix().apply { postRotate(rotationDegrees) }
    return Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiScanScreen(
    onAddMedication: (name: String, dosage: String, form: String, colorHex: String, instructions: String, times: String, stock: Int) -> Unit,
    onExternalPickerLaunched: () -> Unit = {},
    onEvaluatePreviewVigilance: suspend (Medication) -> List<Pair<VigilanceAlertEntity, MatchLevel>> = { emptyList() },
    onOpenVigilanceAlert: (String) -> Unit = {},
    onAddMedicationDetailed: ((name: String, dosage: String, form: String, colorHex: String, instructions: String, times: String, stock: Int, cisCode: String, cip13Code: String, activeIngredient: String, administrationRoute: String, batchNumber: String, expiryDate: String) -> Unit)? = null,
    existingMedications: List<Medication> = emptyList(),
    onApplyPrescriptionPlan: (suspend (additions: List<Medication>, updates: List<Medication>, archiveIds: List<Int>) -> PrescriptionApplySummary)? = null,
    onNavigateToDashboard: () -> Unit = {},
    onNavigateToMedications: () -> Unit = {}
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var scanMode by rememberSaveable { mutableStateOf(ScanMode.MEDICATION_BOX) }
    var selectedBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var pendingPhotoUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var lastCapturedUriStr by rememberSaveable { mutableStateOf<String?>(null) }
    var hintText by rememberSaveable { mutableStateOf("") }
    var isAnalyzing by remember { mutableStateOf(false) }
    var scanResult by remember { mutableStateOf<ScannedMedicationResult?>(null) }
    var showSuccessBanner by rememberSaveable { mutableStateOf(false) }
    var selectedModel by rememberSaveable { mutableStateOf(GeminiModelOption.FAST_LITE) }

    // Prescription scan state
    var prescriptionResult by remember { mutableStateOf<PrescriptionScanResult?>(null) }
    var prescriptionProposals by remember { mutableStateOf<List<PrescriptionProposal>>(emptyList()) }
    var prescriptionAlertsMap by remember { mutableStateOf<Map<String, List<Pair<VigilanceAlertEntity, MatchLevel>>>>(emptyMap()) }
    var rxApplySummary by remember { mutableStateOf<PrescriptionApplySummary?>(null) }
    var isApplyingPrescription by remember { mutableStateOf(false) }
    var showRxConfirmDialog by remember { mutableStateOf(false) }

    // Editable form state after scan
    var medName by rememberSaveable { mutableStateOf("") }
    var medActiveIngredient by rememberSaveable { mutableStateOf("") }
    var medDosage by rememberSaveable { mutableStateOf("") }
    var medForm by rememberSaveable { mutableStateOf("Comprimé") }
    var medInstructions by rememberSaveable { mutableStateOf("") }
    var medTimes by rememberSaveable { mutableStateOf("08:00,20:00") }
    var medStock by rememberSaveable { mutableStateOf("30") }
    var medColorHex by rememberSaveable { mutableStateOf("#0F62FE") }
    var medCisCode by rememberSaveable { mutableStateOf("") }
    var medCip13Code by rememberSaveable { mutableStateOf("") }
    var medAdministrationRoute by rememberSaveable { mutableStateOf("") }
    var medBatchNumber by rememberSaveable { mutableStateOf("") }
    var medExpiryDate by rememberSaveable { mutableStateOf("") }
    var gs1RawInput by rememberSaveable { mutableStateOf("") }
    var previewAlerts by remember { mutableStateOf<List<Pair<VigilanceAlertEntity, MatchLevel>>>(emptyList()) }

    // Reload captured bitmap if activity recreated
    LaunchedEffect(lastCapturedUriStr) {
        val uriStr = lastCapturedUriStr
        if (selectedBitmap == null && uriStr != null) {
            val restored = withContext(Dispatchers.IO) {
                runCatching { decodeSampledBitmap(context, Uri.parse(uriStr)) }.getOrNull()
            }
            if (restored != null) {
                selectedBitmap = restored
            }
        }
    }

    // Immediate non-blocking Vigilance verification whenever scanned fields update
    LaunchedEffect(
        scanResult,
        medName,
        medActiveIngredient,
        medDosage,
        medForm,
        medCisCode,
        medCip13Code,
        medAdministrationRoute,
        medBatchNumber
    ) {
        if (medName.isBlank() && medCisCode.isBlank() && medCip13Code.isBlank() && medActiveIngredient.isBlank()) {
            previewAlerts = emptyList()
        } else {
            val draft = Medication(
                name = medName.trim(),
                dosage = medDosage.trim(),
                form = medForm.trim(),
                cisCode = medCisCode.trim(),
                cip13Code = medCip13Code.trim(),
                activeIngredient = medActiveIngredient.trim(),
                administrationRoute = medAdministrationRoute.trim(),
                batchNumber = medBatchNumber.trim(),
                expiryDate = medExpiryDate.trim()
            )
            previewAlerts = runCatching { onEvaluatePreviewVigilance(draft) }.getOrDefault(emptyList())
        }
    }

    // Automatically bring the medication details card directly into view when analysis runs or completes
    LaunchedEffect(isAnalyzing, scanResult) {
        if (scanResult != null) {
            listState.animateScrollToItem(index = 2)
        } else if (isAnalyzing) {
            listState.animateScrollToItem(index = 1, scrollOffset = 220)
        }
    }

    fun startScan(
        bitmapOverride: Bitmap? = selectedBitmap,
        promptHint: String,
        allowDemoPreset: Boolean = false
    ) {
        isAnalyzing = true
        scanResult = null
        showSuccessBanner = false

        coroutineScope.launch {
            val result = GeminiScannerService.analyzeMedicationImage(
                bitmap = bitmapOverride,
                promptHint = promptHint,
                allowDemoPreset = allowDemoPreset,
                modelOption = selectedModel
            )
            isAnalyzing = false
            scanResult = result

            medName = result.name
            medActiveIngredient = result.activeIngredient
            medDosage = result.dosage
            medForm = result.form
            medInstructions = result.instructions
            medTimes = result.timesOfDay
            medStock = result.stockQuantity.toString()
            medColorHex = result.colorHex
            medCisCode = result.cisCode
            medCip13Code = result.cip13Code
            medAdministrationRoute = result.administrationRoute
            medBatchNumber = result.batchNumber
            medExpiryDate = result.expiryDate
        }
    }

    // Evaluate Vigilance alerts for every extracted prescription line
    LaunchedEffect(prescriptionProposals) {
        if (prescriptionProposals.isEmpty()) {
            prescriptionAlertsMap = emptyMap()
        } else {
            val map = mutableMapOf<String, List<Pair<VigilanceAlertEntity, MatchLevel>>>()
            prescriptionProposals.forEach { proposal ->
                if (proposal.action != PrescriptionAction.SUGGEST_ARCHIVE) {
                    val item = proposal.item
                    val draft = Medication(
                        name = item.name.trim(),
                        dosage = item.dosage.trim(),
                        form = item.form.trim(),
                        cisCode = item.cisCode.trim(),
                        cip13Code = item.cip13Code.trim(),
                        activeIngredient = item.activeIngredient.trim(),
                        administrationRoute = item.administrationRoute.trim()
                    )
                    val found = runCatching { onEvaluatePreviewVigilance(draft) }.getOrDefault(emptyList())
                    if (found.isNotEmpty()) {
                        map[proposal.id] = found
                    }
                }
            }
            prescriptionAlertsMap = map
        }
    }

    fun startPrescriptionScan(
        bitmapOverride: Bitmap? = selectedBitmap,
        promptHint: String = "",
        allowDemoPreset: Boolean = false
    ) {
        isAnalyzing = true
        prescriptionResult = null
        prescriptionProposals = emptyList()
        rxApplySummary = null
        coroutineScope.launch {
            val result = PrescriptionScannerService.analyzePrescriptionImage(
                bitmap = bitmapOverride,
                promptHint = promptHint,
                allowDemoPreset = allowDemoPreset
            )
            isAnalyzing = false
            prescriptionResult = result
            prescriptionProposals = if (result.errorMessage == null) {
                PrescriptionReconciler.buildProposals(result.items, existingMedications)
            } else {
                emptyList()
            }
            listState.animateScrollToItem(index = 1, scrollOffset = 300)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uriStr = pendingPhotoUriStr
        pendingPhotoUriStr = null
        if (success && uriStr != null) {
            lastCapturedUriStr = uriStr
            coroutineScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(context, Uri.parse(uriStr))
                }
                if (bitmap != null) {
                    selectedBitmap = bitmap
                    if (scanMode == ScanMode.PRESCRIPTION) {
                        startPrescriptionScan(bitmapOverride = bitmap, promptHint = "Photo d'ordonnance médicale")
                    } else {
                        val captureHint = "Photo boîte ou ordonnance de médicament"
                        hintText = captureHint
                        startScan(bitmapOverride = bitmap, promptHint = captureHint)
                    }
                } else {
                    Toast.makeText(context, "Impossible de charger la photo prise.", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    fun launchSystemCamera() {
        try {
            val photoUri = createScanPhotoUri(context)
            pendingPhotoUriStr = photoUri.toString()
            onExternalPickerLaunched()
            takePictureLauncher.launch(photoUri)
        } catch (e: Exception) {
            pendingPhotoUriStr = null
            Toast.makeText(
                context,
                "Appareil photo indisponible sur cet appareil : ${e.localizedMessage}",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchSystemCamera()
        } else {
            Toast.makeText(
                context,
                "Autorisez l’accès à la caméra pour photographier un médicament.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun onCameraClick() {
        val permissionStatus = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA)
        if (permissionStatus == PackageManager.PERMISSION_GRANTED) {
            launchSystemCamera()
        } else {
            onExternalPickerLaunched()
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            lastCapturedUriStr = uri.toString()
            coroutineScope.launch {
                val bitmap = withContext(Dispatchers.IO) {
                    decodeSampledBitmap(context, uri)
                }
                if (bitmap != null) {
                    selectedBitmap = bitmap
                    if (scanMode == ScanMode.PRESCRIPTION) {
                        startPrescriptionScan(bitmapOverride = bitmap, promptHint = "Ordonnance importée depuis la galerie")
                    } else {
                        val galleryHint = "Photo importée d'une boîte de médicament ou ordonnance"
                        hintText = galleryHint
                        startScan(bitmapOverride = bitmap, promptHint = galleryHint)
                    }
                } else {
                    Toast.makeText(context, "Erreur chargement image", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("scan_list"),
        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "header") {
            Column {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Scan IA Médical",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.border(
                            1.dp,
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                            RoundedCornerShape(20.dp)
                        )
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Gemini Vision",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = if (scanMode == ScanMode.PRESCRIPTION) {
                        "Scannez une ordonnance complète pour ajouter les nouveaux médicaments et mettre à jour vos prises automatiquement."
                    } else {
                        "Prenez une photo de votre boîte ou basculez en mode Ordonnance pour mettre à jour tout votre traitement."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScanMode.entries.forEach { mode ->
                        val selected = scanMode == mode
                        FilterChip(
                            selected = selected,
                            onClick = {
                                if (!isAnalyzing && !isApplyingPrescription) {
                                    scanMode = mode
                                }
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = if (mode == ScanMode.PRESCRIPTION) {
                                        Icons.Default.Description
                                    } else {
                                        Icons.Default.Medication
                                    },
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            label = { Text(mode.labelFr, fontWeight = FontWeight.SemiBold) },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("scan_mode_${mode.name.lowercase()}")
                        )
                    }
                }
            }
        }

        if (scanMode == ScanMode.PRESCRIPTION) {
            prescriptionScanItems(
                selectedBitmap = selectedBitmap,
                isAnalyzing = isAnalyzing,
                prescriptionResult = prescriptionResult,
                proposals = prescriptionProposals,
                previewAlertsByProposalId = prescriptionAlertsMap,
                applySummary = rxApplySummary,
                isApplying = isApplyingPrescription,
                onCameraClick = { onCameraClick() },
                onGalleryClick = {
                    onExternalPickerLaunched()
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onAnalyzeClick = {
                    startPrescriptionScan(
                        bitmapOverride = selectedBitmap,
                        promptHint = hintText.ifBlank { "Ordonnance médicale" }
                    )
                },
                onLoadDemoPrescription = {
                    selectedBitmap = null
                    startPrescriptionScan(bitmapOverride = null, promptHint = "demo", allowDemoPreset = true)
                },
                onResetResult = {
                    prescriptionResult = null
                    prescriptionProposals = emptyList()
                    rxApplySummary = null
                },
                onUpdateProposal = { updated ->
                    prescriptionProposals = prescriptionProposals.map {
                        if (it.id == updated.id) updated else it
                    }
                },
                onOpenVigilanceAlert = onOpenVigilanceAlert,
                onRequestApplyConfirmation = { showRxConfirmDialog = true },
                onNavigateToDashboard = onNavigateToDashboard,
                onNavigateToMedications = onNavigateToMedications
            )
        } else {
        item(key = "scan_card") {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(24.dp))
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(190.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable(enabled = !isAnalyzing) { onCameraClick() }
                            .testTag("scan_camera_preview_box"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (selectedBitmap != null) {
                            Image(
                                bitmap = selectedBitmap!!.asImageBitmap(),
                                contentDescription = "Photo du médicament capturée",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(60.dp)
                                        .clip(CircleShape)
                                        .background(PremiumBlueGradient),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        Icons.Default.CameraAlt,
                                        contentDescription = "Prendre une photo",
                                        modifier = Modifier.size(30.dp),
                                        tint = Color.White
                                    )
                                }
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "Appuyez pour photographier la boîte",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "L’IA détectera le nom, le dosage et la forme",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (isAnalyzing) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = 0.7f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    CircularProgressIndicator(
                                        color = MaterialTheme.colorScheme.primary,
                                        strokeWidth = 3.dp
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = "Analyse multimodale Gemini en cours...",
                                        color = Color.White,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = { onCameraClick() },
                            modifier = Modifier
                                .weight(1.1f)
                                .height(48.dp)
                                .testTag("scan_take_photo_button"),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !isAnalyzing
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Prendre photo")
                        }

                        OutlinedButton(
                            onClick = {
                                onExternalPickerLaunched()
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(0.9f)
                                .height(48.dp)
                                .testTag("scan_import_image_button"),
                            shape = RoundedCornerShape(16.dp),
                            enabled = !isAnalyzing
                        ) {
                            Icon(Icons.Default.Image, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Galerie")
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        GeminiModelOption.entries.forEach { option ->
                            FilterChip(
                                selected = selectedModel == option,
                                onClick = { if (!isAnalyzing) selectedModel = option },
                                label = {
                                    Text(
                                        text = option.displayLabel,
                                        style = MaterialTheme.typography.labelSmall,
                                        maxLines = 1
                                    )
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_model_${option.name.lowercase()}"),
                                enabled = !isAnalyzing
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    FilledTonalButton(
                        onClick = {
                            startScan(
                                bitmapOverride = selectedBitmap,
                                promptHint = hintText.ifBlank { "Analyse boîte médicament" }
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("scan_analyze_button"),
                        shape = RoundedCornerShape(16.dp),
                        enabled = !isAnalyzing
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (selectedBitmap != null) {
                                "Relancer l’analyse IA sur cette photo"
                            } else {
                                "Analyser IA"
                            },
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }

        // Immediate loading feedback directly below the photo card
        if (isAnalyzing) {
            item(key = "analyzing_card") {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("scan_analyzing_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = "Extraction des renseignements du médicament...",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        // Medication information card placed IMMEDIATELY below the photo/scan card
        if (scanResult != null) {
            item(key = "result_card") {
                val currentResult = scanResult!!
                Card(
                    shape = RoundedCornerShape(24.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(
                            1.5.dp,
                            if (currentResult.errorMessage != null) {
                                MaterialTheme.colorScheme.error.copy(alpha = 0.5f)
                            } else {
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
                            },
                            RoundedCornerShape(24.dp)
                        )
                        .testTag("scan_results_card")
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (selectedBitmap != null) {
                                    Image(
                                        bitmap = selectedBitmap!!.asImageBitmap(),
                                        contentDescription = "Miniature du médicament analysé",
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .border(
                                                1.dp,
                                                MaterialTheme.colorScheme.outline,
                                                RoundedCornerShape(10.dp)
                                            ),
                                        contentScale = ContentScale.Crop
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                } else {
                                    Icon(
                                        Icons.Default.Lightbulb,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Column {
                                    Text(
                                        text = "Renseignements du médicament",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = when {
                                            currentResult.isAiVerified -> "Identifié par Gemini Vision"
                                            currentResult.isDemoMode -> "Fiche de démonstration"
                                            else -> "Saisie manuelle ou vérification requise"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            IconButton(
                                onClick = { scanResult = null },
                                modifier = Modifier.testTag("scan_reset_result_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = "Réinitialiser")
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Analysis status banner (API verified, demo, or error/missing key)
                        val bannerContainerColor = when {
                            currentResult.errorMessage != null -> MaterialTheme.colorScheme.errorContainer
                            currentResult.isAiVerified -> MaterialTheme.colorScheme.primaryContainer
                            else -> MaterialTheme.colorScheme.secondaryContainer
                        }
                        val bannerContentColor = when {
                            currentResult.errorMessage != null -> MaterialTheme.colorScheme.onErrorContainer
                            currentResult.isAiVerified -> MaterialTheme.colorScheme.onPrimaryContainer
                            else -> MaterialTheme.colorScheme.onSecondaryContainer
                        }

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = bannerContainerColor,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_status_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = when {
                                        currentResult.errorMessage != null -> Icons.Default.Warning
                                        currentResult.isAiVerified -> Icons.Default.CheckCircle
                                        else -> Icons.Default.Info
                                    },
                                    contentDescription = null,
                                    tint = bannerContentColor,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = currentResult.rawAiAnalysis,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = bannerContentColor,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Highlighted Medication Summary Sheet when a medication was extracted
                        if (medName.isNotBlank() || medDosage.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scan_medication_summary_box")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            Icons.Default.Medication,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = listOf(medName, medDosage)
                                                .filter { it.isNotBlank() }
                                                .joinToString(" • "),
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                    if (medActiveIngredient.isNotBlank()) {
                                        Text(
                                            text = "Principe actif : $medActiveIngredient",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Text(
                                        text = "Forme : ${medForm.ifBlank { "Comprimé" }} • Stock estimé : ${medStock.ifBlank { "30" }}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (medTimes.isNotBlank()) {
                                        Text(
                                            text = "Horaires conseillés : $medTimes",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    if (medInstructions.isNotBlank()) {
                                        Text(
                                            text = "Posologie : $medInstructions",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Text(
                            text = "Vérifier ou modifier avant ajout :",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = medName,
                            onValueChange = { medName = it },
                            label = { Text("Nom du médicament") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_med_name_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = medDosage,
                                onValueChange = { medDosage = it },
                                label = { Text("Dosage") },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_med_dosage_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )

                            OutlinedTextField(
                                value = medStock,
                                onValueChange = { medStock = it },
                                label = { Text("Quantité Stock") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_med_stock_input"),
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = medForm,
                            onValueChange = { medForm = it },
                            label = { Text("Forme galénique") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_med_form_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = medTimes,
                            onValueChange = { medTimes = it },
                            label = { Text("Heures de prise") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_med_times_input"),
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = medInstructions,
                            onValueChange = { medInstructions = it },
                            label = { Text("Consignes de prise") },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_med_instructions_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        OutlinedTextField(
                            value = gs1RawInput,
                            onValueChange = { raw ->
                                gs1RawInput = raw
                                val parsed = MedicationIdentifier.parsePharmaceuticalBarcode(raw)
                                if (parsed.isValid) {
                                    if (parsed.cip13.isNotBlank()) medCip13Code = parsed.cip13
                                    if (parsed.cisCandidate.isNotBlank()) medCisCode = parsed.cisCandidate
                                    if (parsed.batchNumber.isNotBlank()) medBatchNumber = parsed.batchNumber
                                    if (parsed.expiryDateIso.isNotBlank()) medExpiryDate = parsed.expiryDateIso
                                }
                            },
                            label = { Text("DataMatrix GS1 / CIP13 (optionnel)") },
                            placeholder = { Text("Ex: (01)03400935955838(17)271231(10)LOT2026A") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scan_med_gs1_input"),
                            shape = RoundedCornerShape(14.dp)
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = medCip13Code,
                                onValueChange = { medCip13Code = it },
                                label = { Text("CIP13") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_med_cip13_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = medCisCode,
                                onValueChange = { medCisCode = it },
                                label = { Text("CIS") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(0.8f)
                                    .testTag("scan_med_cis_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = medBatchNumber,
                                onValueChange = { medBatchNumber = it },
                                label = { Text("Numéro de lot") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_med_batch_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                            OutlinedTextField(
                                value = medAdministrationRoute,
                                onValueChange = { medAdministrationRoute = it },
                                label = { Text("Voie") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("scan_med_route_input"),
                                shape = RoundedCornerShape(14.dp)
                            )
                        }

                        if (previewAlerts.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("scan_vigilance_alerts_box")
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Shield,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(
                                            text = "Vérification MediSnap Vigilance (${previewAlerts.size})",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer
                                        )
                                    }
                                    previewAlerts.take(3).forEach { (alert, level) ->
                                        TextButton(
                                            onClick = { onOpenVigilanceAlert(alert.alertId) },
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                                        ) {
                                            Text(
                                                text = "• [${alert.priorityEnum.labelFr}] ${alert.title} (${level.labelFr})",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onTertiaryContainer
                                            )
                                        }
                                    }
                                    Text(
                                        text = "Information non bloquante — ne modifiez aucun traitement sans avis médical.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        if (showSuccessBanner) {
                            Surface(
                                shape = RoundedCornerShape(16.dp),
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                        RoundedCornerShape(16.dp)
                                    )
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(PremiumTealGradient),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            Icons.Default.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Text(
                                        text = "Médicament $medName ajouté avec succès à votre traitement !",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer
                                    )
                                }
                            }
                        }

                        Button(
                            onClick = {
                                if (medName.isNotBlank()) {
                                    val cleanName = medName.trim()
                                    val cleanDosage = medDosage.trim()
                                    val cleanForm = medForm.trim().ifBlank { "Comprimé" }
                                    val cleanInstructions = medInstructions.trim()
                                    val cleanTimes = medTimes.trim().ifBlank { "08:00" }
                                    val cleanStock = medStock.toIntOrNull() ?: 30
                                    if (onAddMedicationDetailed != null) {
                                        onAddMedicationDetailed(
                                            cleanName,
                                            cleanDosage,
                                            cleanForm,
                                            medColorHex,
                                            cleanInstructions,
                                            cleanTimes,
                                            cleanStock,
                                            medCisCode.trim(),
                                            medCip13Code.trim(),
                                            medActiveIngredient.trim(),
                                            medAdministrationRoute.trim(),
                                            medBatchNumber.trim(),
                                            medExpiryDate.trim()
                                        )
                                    } else {
                                        onAddMedication(
                                            cleanName,
                                            cleanDosage,
                                            cleanForm,
                                            medColorHex,
                                            cleanInstructions,
                                            cleanTimes,
                                            cleanStock
                                        )
                                    }
                                    showSuccessBanner = true
                                    Toast.makeText(
                                        context,
                                        "$medName ajouté au traitement !",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("scan_save_medication_button"),
                            shape = RoundedCornerShape(16.dp),
                            enabled = medName.isNotBlank()
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Ajouter au Traitement", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // Quick demo presets placed below the extracted medication details
        item(key = "demos") {
            Column {
                Text(
                    text = "Démonstrations Rapides :",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(SAMPLE_SCAN_PRESETS) { preset ->
                        Surface(
                            onClick = {
                                hintText = preset.hint
                                startScan(
                                    bitmapOverride = null,
                                    promptHint = preset.hint,
                                    allowDemoPreset = true
                                )
                            },
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier
                                .border(
                                    1.dp,
                                    MaterialTheme.colorScheme.outline,
                                    RoundedCornerShape(16.dp)
                                )
                                .testTag("scan_demo_preset_${preset.title.lowercase().replace(" ", "_")}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(preset.iconEmoji, style = MaterialTheme.typography.titleMedium)
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        preset.title,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        preset.subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        } // end else (ScanMode.MEDICATION_BOX)
    }

    if (showRxConfirmDialog) {
        val toAdd = prescriptionProposals.filter { it.selected && it.action == PrescriptionAction.ADD_NEW }
        val toUpdate = prescriptionProposals.filter {
            it.selected && (it.action == PrescriptionAction.UPDATE_EXISTING || it.action == PrescriptionAction.UNCHANGED)
        }
        val toArchive = prescriptionProposals.filter { it.selected && it.action == PrescriptionAction.SUGGEST_ARCHIVE }

        PrescriptionApplyConfirmDialog(
            addCount = toAdd.size,
            updateCount = toUpdate.size,
            archiveCount = toArchive.size,
            onDismiss = { showRxConfirmDialog = false },
            onConfirm = {
                showRxConfirmDialog = false
                isApplyingPrescription = true
                coroutineScope.launch {
                    val additions = toAdd.map { prop ->
                        val item = prop.item
                        Medication(
                            name = item.name.trim(),
                            dosage = item.dosage.trim(),
                            form = item.form.trim().ifBlank { "Comprimé" },
                            colorHex = item.colorHex.ifBlank { "#0F62FE" },
                            instructions = item.instructions.trim(),
                            timesOfDay = PrescriptionScannerService.normalizeTimesOfDay(item.timesOfDay),
                            stockQuantity = item.stockQuantity.coerceAtLeast(1),
                            cisCode = item.cisCode.trim(),
                            cip13Code = item.cip13Code.trim(),
                            activeIngredient = item.activeIngredient.trim(),
                            administrationRoute = item.administrationRoute.trim()
                        )
                    }
                    val updates = toUpdate.mapNotNull { prop ->
                        val existing = prop.matchedMedication ?: return@mapNotNull null
                        val item = prop.item
                        val nextStock = if (prop.addStockToExisting) {
                            existing.stockQuantity + item.stockQuantity.coerceAtLeast(0)
                        } else {
                            existing.stockQuantity
                        }
                        existing.copy(
                            name = item.name.trim().ifBlank { existing.name },
                            dosage = item.dosage.trim().ifBlank { existing.dosage },
                            form = item.form.trim().ifBlank { existing.form },
                            instructions = item.instructions.trim().ifBlank { existing.instructions },
                            timesOfDay = PrescriptionScannerService.normalizeTimesOfDay(item.timesOfDay),
                            stockQuantity = nextStock,
                            cisCode = item.cisCode.trim().ifBlank { existing.cisCode },
                            cip13Code = item.cip13Code.trim().ifBlank { existing.cip13Code },
                            activeIngredient = item.activeIngredient.trim().ifBlank { existing.activeIngredient },
                            administrationRoute = item.administrationRoute.trim().ifBlank { existing.administrationRoute }
                        )
                    }
                    val archiveIds = toArchive.mapNotNull { it.matchedMedication?.id }

                    val summary = if (onApplyPrescriptionPlan != null) {
                        onApplyPrescriptionPlan(additions, updates, archiveIds)
                    } else {
                        additions.forEach { med ->
                            onAddMedication(
                                med.name,
                                med.dosage,
                                med.form,
                                med.colorHex,
                                med.instructions,
                                med.timesOfDay,
                                med.stockQuantity
                            )
                        }
                        PrescriptionApplySummary(additions.size, 0, 0)
                    }

                    isApplyingPrescription = false
                    rxApplySummary = summary
                    prescriptionResult = null
                    prescriptionProposals = emptyList()
                    Toast.makeText(
                        context,
                        "Ordonnance appliquée : ${summary.addedCount} ajout(s), ${summary.updatedCount} maj, ${summary.archivedCount} archivé(s).",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        )
    }
}
