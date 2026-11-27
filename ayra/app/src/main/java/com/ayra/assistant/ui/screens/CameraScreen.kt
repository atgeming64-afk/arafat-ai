package com.ayra.assistant.ui.screens
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.*
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.navigation.NavController
import com.ayra.assistant.ai.DirectGeminiService
import com.ayra.assistant.ai.FirebaseGeminiService
import com.ayra.assistant.core.ImageUtils
import com.ayra.assistant.core.SystemPrompt
import com.ayra.assistant.data.local.ApiKeyStore
import com.ayra.assistant.data.model.AppSettings
import com.ayra.assistant.data.model.friendlyError
import com.ayra.assistant.data.repository.AyraRepository
import com.ayra.assistant.ui.components.EmptyState
import com.ayra.assistant.ui.components.ErrorBox
import kotlinx.coroutines.launch
import java.io.File
@OptIn(ExperimentalMaterial3Api::class)
@Composable fun CameraScreen(nav: NavController, repo: AyraRepository, settings: AppSettings) {
    val context = LocalContext.current; val lifecycleOwner = LocalLifecycleOwner.current; val scope = rememberCoroutineScope()
    var hasCam by remember { mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasCam = it }
    var cameraOn by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }; var error by remember { mutableStateOf<String?>(null) }; var busy by remember { mutableStateOf(false) }
    var imageCapture: ImageCapture? by remember { mutableStateOf(null) }
    var cameraProvider: ProcessCameraProvider? by remember { mutableStateOf(null) }
    var question by remember { mutableStateOf("Describe this image and read any text in it.") }
    DisposableEffect(Unit) { onDispose { runCatching { cameraProvider?.unbindAll() } } }
    Scaffold(topBar = { TopAppBar(title = { Text("Camera & Image Analysis") }, navigationIcon = { IconButton(onClick = { nav.popBackStack() }) { Icon(Icons.Default.ArrowBack, "Back") } }) }) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(12.dp)) {
            Text("Camera turns on ONLY when you tap Start Camera. It is released when you leave this screen. A photo is sent to Gemini ONLY when you tap Analyze.", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            if (!hasCam) { Button(onClick = { permLauncher.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") } }
            else if (!cameraOn) { Button(onClick = { cameraOn = true }) { Text("Start Camera") } }
            else {
                Box(Modifier.fillMaxWidth().height(360.dp)) {
                    AndroidView(factory = { ctx ->
                        val previewView = PreviewView(ctx)
                        val providerFuture = ProcessCameraProvider.getInstance(ctx)
                        providerFuture.addListener({
                            val provider = providerFuture.get(); cameraProvider = provider
                            val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
                            val capture = ImageCapture.Builder().build(); imageCapture = capture
                            provider.unbindAll(); provider.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
                        }, ContextCompat.getMainExecutor(ctx))
                        previewView
                    }, modifier = Modifier.fillMaxSize())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        val capture = imageCapture ?: return@Button; busy = true; error = null
                        val file = File(context.cacheDir, "ayra_capture_${System.currentTimeMillis()}.jpg")
                        capture.takePicture(ImageCapture.OutputFileOptions.Builder(file).build(), ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                            override fun onImageSaved(o: ImageCapture.OutputFileResults) {
                                scope.launch {
                                    runCatching {
                                        val bmp: Bitmap = BitmapFactory.decodeFile(file.absolutePath) ?: throw IllegalStateException("Could not read the photo.")
                                        val resized = ImageUtils.resize(bmp)
                                        // v3: Direct Gemini vision when keys exist (online only);
                                        // Firebase vision as fallback. Offline cannot analyse images.
                                        val keyStore = ApiKeyStore(context)
                                        val svc = if (keyStore.hasAnyKey()) DirectGeminiService(keyStore) else FirebaseGeminiService(settings.textModel)
                                        val r = svc.generateText(question, SystemPrompt.BASE, emptyList(), listOf(resized))
                                        result = (r as? com.ayra.assistant.ai.ChatResult.Text)?.text ?: "Analysis returned a device action instead of text — open Device Center to review it."
                                    }.onFailure { error = friendlyError(it) }
                                    busy = false
                                }
                            }
                            override fun onError(e: ImageCaptureException) { error = "Capture failed: ${e.message}"; busy = false }
                        })
                    }, enabled = !busy) { Text(if (busy) "Analyzing…" else "Capture & Analyze") }
                    OutlinedButton(onClick = { runCatching { cameraProvider?.unbindAll() }; cameraOn = false }) { Text("Stop Camera") }
                }
            }
            OutlinedTextField(value = question, onValueChange = { question = it }, Modifier.fillMaxWidth(), label = { Text("Question about the photo") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                for ((mode, label) in listOf("Describe this image and read any text in it." to "বর্ণনা", "Read all text visible in this image exactly (OCR)." to "OCR", "Describe the scene, people, objects and mood in this image." to "দৃশ্য")) {
                    FilterChip(selected = question == mode, onClick = { question = mode }, label = { Text(label) })
                }
            }
            Text("ছবি বোঝার জন্য online লাগবে — offline-এ ছবি analyse করা যায় না।", style = MaterialTheme.typography.bodySmall)
            result?.let { Text(it, Modifier.padding(top = 12.dp)) }
            error?.let { ErrorBox(it) }
            if (result == null && error == null) EmptyState("What Arafat AI can read", "Objects, scenes, documents, screenshots, charts and diagrams. OCR text is extracted by Gemini from the image you explicitly send — Arafat AI does not scan your gallery on its own.")
        }
    }
}
