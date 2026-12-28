package com.notedecode.android

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.notedecode.android.omr.StaffLineDetector
import com.notedecode.android.omr.OnnxStaffRecognizer
import com.notedecode.android.omr.KernEventParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

private val Ink = Color(0xFF111827)
private val Paper = Color(0xFFF5F6FA)
private val Teal = Color(0xFF0F9D91)
private val Muted = Color(0xFF667085)
private val CardWhite = Color(0xFFFFFFFF)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(
                    primary = Teal,
                    onPrimary = Color.White,
                    background = Paper,
                    surface = CardWhite,
                    onSurface = Ink,
                    onBackground = Ink
                ),
                typography = Typography(
                    headlineLarge = Typography().headlineLarge.copy(fontWeight = FontWeight.Bold, fontSize = 30.sp),
                    titleLarge = Typography().titleLarge.copy(fontWeight = FontWeight.Bold),
                    titleMedium = Typography().titleMedium.copy(fontWeight = FontWeight.SemiBold)
                )
            ) {
                Surface(Modifier.fillMaxSize(), color = Paper) {
                    NoteDecodeHome(
                        listScores = { scoreDirectory().listFiles()?.filter { it.isFile }?.sortedByDescending { it.lastModified() } ?: emptyList() },
                        importScore = { uri -> copyScoreIntoLibrary(uri) }
                    )
                }
            }
        }
    }

    private fun scoreDirectory(): File = File(filesDir, "scores").apply { mkdirs() }

    private fun copyScoreIntoLibrary(uri: Uri): File {
        val originalName = contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) cursor.getString(index) else null
        } ?: "partition"
        val safeName = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destination = File(scoreDirectory(), "${UUID.randomUUID()}_$safeName")
        contentResolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Impossible de lire ce document." }
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        return destination
    }
}

private data class OpenedScore(val bitmap: Bitmap, val pageCount: Int)

private fun renderScore(file: File, page: Int = 0): OpenedScore {
    val isPdf = file.extension.equals("pdf", ignoreCase = true)
    if (!isPdf) {
        val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            ?: error("Cette image ne peut pas être affichée.")
        return OpenedScore(bitmap, 1)
    }
    val descriptor = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    descriptor.use { pfd ->
        PdfRenderer(pfd).use { renderer ->
            require(renderer.pageCount > 0) { "Ce PDF ne contient aucune page." }
            val safePage = page.coerceIn(0, renderer.pageCount - 1)
            renderer.openPage(safePage).use { pdfPage ->
                val targetWidth = 1800
                val targetHeight = (targetWidth.toFloat() * pdfPage.height / pdfPage.width).toInt().coerceAtLeast(1)
                val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(android.graphics.Color.WHITE)
                pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                return OpenedScore(bitmap, renderer.pageCount)
            }
        }
    }
}

@Composable
private fun NoteDecodeHome(listScores: () -> List<File>, importScore: suspend (Uri) -> File) {
    val scores = remember { mutableStateListOf<File>().apply { addAll(listScores()) } }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<File?>(null) }
    var page by remember { mutableIntStateOf(0) }
    var pageCount by remember { mutableIntStateOf(1) }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var loading by remember { mutableStateOf(false) }
    var analyzingStaff by remember { mutableStateOf(false) }
    var staffAnalysis by remember { mutableStateOf<StaffLineDetector.Detection?>(null) }
    var recognizingNotes by remember { mutableStateOf(false) }
    var recognizedLines by remember { mutableStateOf<List<OnnxStaffRecognizer.Result>?>(null) }

    fun openScore(file: File, requestedPage: Int = 0) {
        selected = file
        page = requestedPage
        loading = true
        error = null
        staffAnalysis = null
        recognizedLines = null
        scope.launch {
            runCatching { withContext(Dispatchers.IO) { renderScore(file, requestedPage) } }
                .onSuccess { result -> bitmap = result.bitmap; pageCount = result.pageCount }
                .onFailure { error = it.message ?: "Impossible d’ouvrir ce fichier."; bitmap = null }
            loading = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            error = null
            runCatching { withContext(Dispatchers.IO) { importScore(uri) } }
                .onSuccess { file -> scores.add(0, file); openScore(file) }
                .onFailure { error = it.message ?: "Échec de l’importation." }
        }
    }

    if (selected != null) {
        Column(Modifier.fillMaxSize().background(Paper)) {
            Row(
                Modifier.fillMaxWidth().background(Ink).padding(horizontal = 18.dp, vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("‹", color = Color.White, fontSize = 30.sp, modifier = Modifier.clickable {
                    selected = null; bitmap = null
                }.padding(end = 14.dp))
                Column(Modifier.weight(1f)) {
                    Text("LECTEUR DE PARTITION", color = Color(0xFF9CA3AF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                    Text(selected?.name?.substringAfterLast("_") ?: "Partition", color = Color.White, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
            if (loading) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = Teal) }
            } else if (bitmap != null) {
                Column(Modifier.fillMaxSize().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (pageCount > 1) "Page ${page + 1} sur $pageCount" else "Aperçu", color = Muted, fontWeight = FontWeight.SemiBold)
                        Text(if (selected?.extension.equals("pdf", true)) "PDF · hors ligne" else "IMAGE · hors ligne", color = Teal, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(10.dp))
                    Box(Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color.White).verticalScroll(rememberScrollState()), contentAlignment = Alignment.TopCenter) {
                        Image(bitmap!!.asImageBitmap(), contentDescription = "Page de partition", modifier = Modifier.fillMaxWidth(), contentScale = ContentScale.FillWidth)
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = {
                            val pageBitmap = bitmap
                            if (pageBitmap != null && !analyzingStaff) {
                                analyzingStaff = true
                                scope.launch {
                                    staffAnalysis = runCatching {
                                        withContext(Dispatchers.Default) { StaffLineDetector.detect(pageBitmap) }
                                    }.getOrElse { failure ->
                                        error = failure.message ?: "L'analyse des portées a échoué."
                                        null
                                    }
                                    analyzingStaff = false
                                }
                            }
                        },
                        enabled = !analyzingStaff,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (analyzingStaff) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(Modifier.width(8.dp))
                            Text("Analyse des portées…")
                        } else {
                            Text("Analyser les portées")
                        }
                    }
                    staffAnalysis?.let { result ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color(0xFFE3F5F2))
                        ) {
                            Column(Modifier.fillMaxWidth().padding(12.dp)) {
                                Text(
                                    "${result.systems.size} portée(s) détectée(s)",
                                    color = Ink,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(result.message, color = Muted, fontSize = 12.sp)
                                result.systems.forEachIndexed { index, system ->
                                    Text(
                                        "${system.voiceLabel} · système ${system.systemIndex + 1} · confiance structurelle ${(system.confidence * 100).toInt()} %",
                                        color = Teal,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                        if (result.systems.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    val pageBitmap = bitmap
                                    val staves = result.systems
                                    if (pageBitmap != null && !recognizingNotes) {
                                        recognizingNotes = true
                                        recognizedLines = null
                                        scope.launch {
                                            val outcome = runCatching {
                                                withContext(Dispatchers.Default) {
                                                    staves.map { OnnxStaffRecognizer.recognize(context, pageBitmap, it) }
                                                }
                                            }
                                            outcome.onSuccess { recognizedLines = it }
                                                .onFailure { error = it.message ?: "La reconnaissance des notes a échoué." }
                                            recognizingNotes = false
                                        }
                                    }
                                },
                                enabled = !recognizingNotes,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                if (recognizingNotes) {
                                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Lecture des notes…")
                                } else {
                                    Text("Reconnaître les notes")
                                }
                            }
                        }
                    }
                    recognizedLines?.let { lines ->
                        // A separate, paper-like reading sheet: intentionally textual for this MVP.
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(8.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(Modifier.fillMaxWidth().padding(18.dp)) {
                                Text(
                                    "NOTE DÉCODE",
                                    color = Teal,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = 1.6.sp
                                )
                                Spacer(Modifier.height(3.dp))
                                Text("Feuille de lecture", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    selected?.name?.substringAfterLast("_") ?: "Partition importée",
                                    color = Muted,
                                    fontSize = 11.sp,
                                    maxLines = 2
                                )
                                Spacer(Modifier.height(14.dp))
                                HorizontalDivider(color = Color(0xFFE5E7EB))
                                lines.forEachIndexed { index, line ->
                                    val events = KernEventParser.parse(line.tokens)
                                    val staffInfo = staffAnalysis?.systems?.getOrNull(index)
                                    Spacer(Modifier.height(14.dp))
                                    Text(
                                        staffInfo?.let { "${it.voiceLabel} · système ${it.systemIndex + 1}" } ?: "Portée ${index + 1}",
                                        color = Teal,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp
                                    )
                                    if (events.isEmpty()) {
                                        Text("Aucun événement musical interprétable détecté.", color = Muted, fontSize = 12.sp)
                                    } else {
                                        events.take(32).chunked(4).forEach { group ->
                                            Row(
                                                Modifier.fillMaxWidth().padding(top = 8.dp),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                group.forEach { event ->
                                                    Column(
                                                        Modifier.weight(1f)
                                                            .clip(RoundedCornerShape(7.dp))
                                                            .background(Color(0xFFF7F8FA))
                                                            .padding(horizontal = 5.dp, vertical = 8.dp),
                                                        horizontalAlignment = Alignment.CenterHorizontally
                                                    ) {
                                                        Text(
                                                            if (event.isRest) "𝄽" else event.noteName,
                                                            color = Ink,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 12.sp,
                                                            maxLines = 2
                                                        )
                                                        event.octave?.let {
                                                            Text("Oct. $it", color = Muted, fontSize = 9.sp)
                                                        }
                                                        Text(event.durationName, color = Muted, fontSize = 8.sp, maxLines = 2)
                                                        if (event.confidence < 0.70f) {
                                                            Text("À vérifier", color = MaterialTheme.colorScheme.error, fontSize = 8.sp)
                                                        }
                                                    }
                                                }
                                                repeat(4 - group.size) { Spacer(Modifier.weight(1f)) }
                                            }
                                        }
                                        if (events.size > 32) {
                                            Text("${events.size - 32} autres événements non affichés dans cet aperçu.", color = Muted, fontSize = 10.sp)
                                        }
                                    }
                                    Text(
                                        "${events.size} événement(s) extraits · calcul en ${line.elapsedMillis} ms",
                                        color = Muted,
                                        fontSize = 10.sp
                                    )
                                }
                                Spacer(Modifier.height(12.dp))
                                HorizontalDivider(color = Color(0xFFE5E7EB))
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Brouillon de reconnaissance : les notes affichées doivent être vérifiées. Les mesures, altérations et l'attribution des voix ne sont pas encore validées.",
                                    color = MaterialTheme.colorScheme.error,
                                    fontSize = 10.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                    if (pageCount > 1) {
                        Spacer(Modifier.height(12.dp))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedButton(onClick = { if (page > 0) openScore(selected!!, page - 1) }, enabled = page > 0, modifier = Modifier.weight(1f)) { Text("Précédente") }
                            Button(onClick = { if (page < pageCount - 1) openScore(selected!!, page + 1) }, enabled = page < pageCount - 1, modifier = Modifier.weight(1f)) { Text("Suivante") }
                        }
                    }
                }
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(error ?: "Aucun aperçu disponible.", color = MaterialTheme.colorScheme.error) }
            }
        }
        return
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Teal), contentAlignment = Alignment.Center) {
                Text("𝄞", color = Color.White, fontSize = 29.sp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("NOTE DÉCODE", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp)
                Text("ATELIER MUSICAL · HORS LIGNE", color = Muted, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
            Spacer(Modifier.weight(1f))
            Box(Modifier.clip(RoundedCornerShape(50.dp)).background(Color(0xFFE3F5F2)).padding(horizontal = 11.dp, vertical = 7.dp)) {
                Text("BÊTA", color = Teal, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
        }
        Spacer(Modifier.height(28.dp))
        Text("La musique,\nplus lisible.", color = Ink, fontSize = 34.sp, lineHeight = 39.sp, fontWeight = FontWeight.ExtraBold)
        Spacer(Modifier.height(8.dp))
        Text("Importe ta partition. Ouvre-la ici, puis prépare-toi au déchiffrage.", color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
        Spacer(Modifier.height(22.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Ink)
        ) {
            Column(Modifier.fillMaxWidth().padding(20.dp)) {
                Text("TON ESPACE DE TRAVAIL", color = Color(0xFF9CA3AF), fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.4.sp)
                Spacer(Modifier.height(12.dp))
                Text("Une partition à\nexplorer ?", color = Color.White, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                Text("PDF ou photo · stockage local · aucune connexion requise", color = Color(0xFFD1D5DB), fontSize = 12.sp, lineHeight = 18.sp)
                Spacer(Modifier.height(18.dp))
                Button(
                    onClick = { picker.launch(arrayOf("application/pdf", "image/*")) },
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Teal, contentColor = Color.White)
                ) { Text("＋  Importer une partition", fontWeight = FontWeight.Bold) }
            }
        }
        error?.let { Spacer(Modifier.height(10.dp)); Text(it, color = MaterialTheme.colorScheme.error, fontSize = 12.sp) }
        Spacer(Modifier.height(26.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ma bibliothèque", color = Ink, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.weight(1f))
            Text("${scores.size} fichier(s)", color = Muted, fontSize = 12.sp)
        }
        Spacer(Modifier.height(12.dp))
        if (scores.isEmpty()) {
            Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = CardWhite)) {
                Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("♫", color = Teal, fontSize = 32.sp)
                    Spacer(Modifier.height(6.dp))
                    Text("Ta bibliothèque est vide", color = Ink, fontWeight = FontWeight.SemiBold)
                    Text("Les partitions importées apparaîtront ici.", color = Muted, fontSize = 12.sp)
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 340.dp),
                verticalArrangement = Arrangement.spacedBy(9.dp)
            ) {
                items(scores, key = { it.name }) { file ->
                    Card(
                        modifier = Modifier.fillMaxWidth().clickable { openScore(file) },
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = CardWhite)
                    ) {
                        Row(Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(42.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE3F5F2)), contentAlignment = Alignment.Center) {
                                Text(if (file.extension.equals("pdf", true)) "PDF" else "IMG", color = Teal, fontSize = 11.sp, fontWeight = FontWeight.ExtraBold)
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(file.name.substringAfterLast("_"), color = Ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
                                Text(String.format("%.1f Mo", file.length() / 1024.0 / 1024.0), color = Muted, fontSize = 11.sp)
                            }
                            Text("Ouvrir  ›", color = Teal, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(22.dp))
        Text("PROCHAINE ÉTAPE", color = Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.3.sp)
        Spacer(Modifier.height(5.dp))
        Text("Lecture et mise au propre de la partition", color = Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        Text("Objectif : transformer les notes reconnues en une feuille claire, puis permettre leur vérification et leur correction.", color = Muted, fontSize = 11.sp, lineHeight = 17.sp)
        Spacer(Modifier.height(20.dp))
    }
}
