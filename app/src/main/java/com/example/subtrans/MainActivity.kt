// language: Kotlin, file: MainActivity.kt, target: Android, Jetpack Compose
package com.example.subtrans

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

val LANGS = linkedMapOf(
    "eng_Latn" to "English",
    "pes_Arab" to "فارسی",
    "arb_Arab" to "العربية",
    "fra_Latn" to "Français",
    "deu_Latn" to "Deutsch",
    "spa_Latn" to "Español",
    "tur_Latn" to "Türkçe",
    "rus_Cyrl" to "Русский"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme()) { App() } }
    }
}

@Composable
fun App() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = remember { ctx.getSharedPreferences("subtrans", Context.MODE_PRIVATE) }

    var engineId by remember { mutableStateOf(prefs.getString("engine", null)) }
    var src by remember { mutableStateOf("eng_Latn") }
    var tgt by remember { mutableStateOf("pes_Arab") }
    var status by remember { mutableStateOf("یک موتور ترجمه انتخاب کنید.") }
    var busy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var sourceText by remember { mutableStateOf<String?>(null) }
    var outputText by remember { mutableStateOf<String?>(null) }
    var nllbReady by remember { mutableStateOf(ModelStore.isNllbInstalled(ctx)) }

    val engine = remember(engineId) { engineId?.let { createEngine(it, ctx) } }
    DisposableEffect(engine) { onDispose { engine?.close() } }

    fun choose(id: String?) {
        val edit = prefs.edit()
        if (id == null) edit.remove("engine") else edit.putString("engine", id)
        edit.apply()
        engineId = id
        status = if (id == null) "موتور را انتخاب کنید." else "موتور انتخاب شد."
    }

    fun downloadNllb() {
        scope.launch {
            busy = true
            progress = 0f
            try {
                withContext(Dispatchers.IO) {
                    ModelStore.downloadInApp(ctx) { p ->
                        scope.launch(Dispatchers.Main) {
                            progress = p
                            status = "دانلود مدل ${(p * 100).toInt()}٪"
                        }
                    }
                }
                nllbReady = ModelStore.isNllbInstalled(ctx)
                status = if (nllbReady) "مدل دانلود و نصب شد." else "مدل کامل نیست."
            } catch (e: Exception) {
                status = "خطا در دانلود: ${e.message}"
            }
            busy = false
        }
    }

    fun translate() {
        val text = sourceText ?: return
        val eng = engine ?: return
        scope.launch {
            busy = true
            progress = 0f
            outputText = null
            try {
                val cues = parseSubtitles(text)
                require(cues.isNotEmpty()) { "زیرنویسی پیدا نشد." }

                if (!eng.isInstalled(src, tgt)) {
                    eng.install(src, tgt) { msg -> scope.launch { status = msg } }
                }

                val out = withContext(Dispatchers.Default) {
                    cues.mapIndexed { i, cue ->
                        val t = eng.translate(cue.text, src, tgt)
                        withContext(Dispatchers.Main) {
                            progress = (i + 1f) / cues.size
                            status = "ترجمه ${i + 1} از ${cues.size}"
                        }
                        cue.copy(text = t)
                    }
                }
                outputText = buildSrt(out)
                status = "ترجمه کامل شد. حالا ذخیره کنید."
            } catch (e: Exception) {
                status = "خطا: ${e.message}"
            }
            busy = false
        }
    }

    val openSub = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                sourceText = withContext(Dispatchers.IO) {
                    ctx.contentResolver.openInputStream(uri)
                        ?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                }
                outputText = null
                status = if (sourceText == null) "خواندن فایل ناموفق بود." else "فایل آماده ترجمه است."
            }
        }
    }

    val saveSub = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/x-subrip")
    ) { uri ->
        val out = outputText
        if (uri != null && out != null) {
            scope.launch {
                withContext(Dispatchers.IO) {
                    ctx.contentResolver.openOutputStream(uri)?.use { it.write(out.toByteArray(Charsets.UTF_8)) }
                }
                status = "فایل ذخیره شد."
            }
        }
    }

    val exportModel = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) {
                        ctx.contentResolver.openOutputStream(uri)?.use { ModelStore.exportTo(ctx, it) }
                    }
                    status = "مدل اکسپورت شد. فایل zip را ذخیره یا ارسال کنید."
                } catch (e: Exception) {
                    status = "خطا در اکسپورت: ${e.message}"
                }
                busy = false
            }
        }
    }

    val importModel = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                busy = true
                try {
                    withContext(Dispatchers.IO) {
                        ctx.contentResolver.openInputStream(uri)?.use { ModelStore.importFrom(ctx, it) }
                    }
                    nllbReady = ModelStore.isNllbInstalled(ctx)
                    status = if (nllbReady) "مدل ایمپورت شد." else "فایل zip معتبر نیست."
                } catch (e: Exception) {
                    status = "خطا در ایمپورت: ${e.message}"
                }
                busy = false
            }
        }
    }

    if (engineId == null) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("موتور ترجمه را انتخاب کنید") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("ML Kit: سریع و سبک، کیفیت فارسی متوسط. مدل توسط گوگل نگه‌داری می‌شود و قابل اکسپورت نیست.")
                    Text("NLLB-600M: بهترین کیفیت فارسی، رایگان و آفلاین. حدود ۷۰۰ مگابایت، قابل ایمپورت و اکسپورت.")
                    Button(onClick = { choose("mlkit") }, modifier = Modifier.fillMaxWidth()) { Text("ML Kit") }
                    Button(onClick = { choose("nllb") }, modifier = Modifier.fillMaxWidth()) { Text("NLLB-600M") }
                }
            },
            confirmButton = {}
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("مترجم آفلاین زیرنویس", style = MaterialTheme.typography.headlineSmall)
        Text("موتور: ${engine?.title ?: "انتخاب نشده"}")

        OutlinedButton(onClick = { choose(null) }, enabled = !busy) { Text("تغییر موتور") }

        if (engineId == "nllb") {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (nllbReady) "مدل NLLB روی گوشی نصب است." else "مدل NLLB نصب نشده است.")
                    if (!nllbReady) {
                        Button(
                            onClick = { downloadNllb() },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("دانلود مدل در برنامه") }

                        OutlinedButton(
                            onClick = { importModel.launch(arrayOf("application/zip", "*/*")) },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("ایمپورت فایل zip مدل") }
                    } else {
                        OutlinedButton(
                            onClick = { exportModel.launch("subtrans-nllb-int8.zip") },
                            enabled = !busy,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("اکسپورت مدل (zip)") }
                    }
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LangPicker("از", src) { src = it }
            LangPicker("به", tgt) { tgt = it }
        }

        Button(
            onClick = { openSub.launch(arrayOf("*/*")) },
            enabled = !busy,
            modifier = Modifier.fillMaxWidth()
        ) { Text("انتخاب فایل زیرنویس") }

        Text(status)
        if (busy) {
            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        }

        Button(
            onClick = { translate() },
            enabled = !busy && sourceText != null && src != tgt &&
                    engine != null && (engineId == "mlkit" || nllbReady),
            modifier = Modifier.fillMaxWidth()
        ) { Text("ترجمه") }

        if (outputText != null && !busy) {
            Button(
                onClick = { saveSub.launch("translated.srt") },
                modifier = Modifier.fillMaxWidth()
            ) { Text("ذخیره فایل ترجمه") }
        }
    }
}

@Composable
fun LangPicker(label: String, selected: String, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }) { Text("$label: ${LANGS[selected]}") }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            LANGS.forEach { (code, name) ->
                DropdownMenuItem(
                    text = { Text(name) },
                    onClick = { onSelect(code); expanded = false }
                )
            }
        }
    }
}
