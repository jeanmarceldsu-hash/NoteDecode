package com.notedecode.android

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    NoteDecodeHome(
                        listScores = { scoreDirectory().listFiles()?.filter { it.isFile } ?: emptyList() },
                        importScore = { uri -> copyScoreIntoLibrary(uri) }
                    )
                }
            }
        }
    }

    private fun scoreDirectory(): File =
        File(filesDir, "scores").apply { mkdirs() }

    private fun copyScoreIntoLibrary(uri: Uri): File {
        val resolver = contentResolver
        val originalName = resolver.query(uri, null, null, null, null)?.use { cursor ->
            val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (nameIndex >= 0 && cursor.moveToFirst()) cursor.getString(nameIndex) else null
        } ?: "partition"
        val safeName = originalName.replace(Regex("[^A-Za-z0-9._-]"), "_")
        val destination = File(scoreDirectory(), "${UUID.randomUUID()}_$safeName")
        resolver.openInputStream(uri).use { input ->
            requireNotNull(input) { "Impossible de lire ce document." }
            destination.outputStream().use { output -> input.copyTo(output) }
        }
        return destination
    }
}

@Composable
private fun NoteDecodeHome(
    listScores: () -> List<File>,
    importScore: suspend (Uri) -> File
) {
    val scores = remember { mutableStateListOf<File>().apply { addAll(listScores()) } }
    val scope = rememberCoroutineScope()
    val picker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                runCatching { withContext(Dispatchers.IO) { importScore(uri) } }
                    .onSuccess { imported ->
                        scores.removeAll { it.name == imported.name }
                        scores.add(0, imported)
                    }
            }
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text("NoteDécode", style = MaterialTheme.typography.headlineLarge)
        Text(
            "Ton compagnon de déchiffrage choral",
            style = MaterialTheme.typography.bodyLarge
        )
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Bibliothèque locale", style = MaterialTheme.typography.titleLarge)
                Text("Tes partitions sont copiées dans l'espace privé de l'application.")
                Button(
                    onClick = {
                        picker.launch(arrayOf("application/pdf", "image/jpeg", "image/png"))
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Importer une partition")
                }
            }
        }
        Row(modifier = Modifier.fillMaxWidth()) {
            Text("Mes partitions", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.weight(1f))
            Text("${scores.size}")
        }
        if (scores.isEmpty()) {
            Text("Aucune partition importée pour le moment.")
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(scores, key = { it.name }) { score ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(score.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    "${"%.2f".format(score.length() / 1024.0 / 1024.0)} Mo",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            OutlinedButton(onClick = { /* Le lecteur de partition arrive au jalon suivant. */ }) {
                                Text("À traiter")
                            }
                        }
                    }
                }
            }
        }
        Text(
            "Version de fondation : l'analyse musicale et le piano seront ajoutés après validation du moteur OMR local.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
