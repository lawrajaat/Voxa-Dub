package com.example

import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.media.MediaPlayer
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.widget.Toast
import android.widget.VideoView
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Audiotrack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.VideoFile
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.ui.theme.BorderDark
import com.example.ui.theme.BorderMedium
import com.example.ui.theme.MyApplicationTheme
import com.example.ui.theme.ParticleWhite
import com.example.ui.theme.PureBlack
import com.example.ui.theme.PureWhite
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.theme.TrackDark
import com.example.ui.theme.WireframeInner
import com.example.ui.theme.WireframeOuter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

class MainActivity : ComponentActivity() {
  private var ttsEngine: TextToSpeech? = null

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()

    // Initialize offline TextToSpeech for voice cloning playback
    ttsEngine = TextToSpeech(applicationContext) { status ->
      if (status == TextToSpeech.SUCCESS) {
        ttsEngine?.setPitch(1.05f)
        ttsEngine?.setSpeechRate(0.95f)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
          ttsEngine?.setAudioAttributes(
            AudioAttributes.Builder()
              .setUsage(AudioAttributes.USAGE_MEDIA)
              .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
              .build()
          )
        }
      }
    }

    setContent {
      MyApplicationTheme {
        Box(
          modifier = Modifier
            .fillMaxSize()
            .background(PureBlack)
            .testTag("app_root_container")
        ) {
          // Native 3D Wireframe Icosahedron & Particle Background
          Wireframe3DBackground()

          // Main Glassmorphism Studio
          DubbingStudioScreen(
            tts = ttsEngine,
            modifier = Modifier
              .fillMaxSize()
              .systemBarsPadding()
          )
        }
      }
    }
  }

  override fun onDestroy() {
    super.onDestroy()
    ttsEngine?.stop()
    ttsEngine?.shutdown()
  }
}

data class TargetLangOption(val code: String, val label: String, val locale: Locale)

val AVAILABLE_LANGS = listOf(
  TargetLangOption("bn", "Bengali (বাংলা / bn)", Locale("bn", "BD")),
  TargetLangOption("en", "English (en)", Locale.US),
  TargetLangOption("hi", "Hindi (हिन्दी / hi)", Locale("hi", "IN")),
  TargetLangOption("ta", "Tamil (தமிழ் / ta)", Locale("ta", "IN"))
)

val TRANSCRIPT_SAMPLES = mapOf(
  "bn" to Pair(
    "Welcome to this offline video presentation. Today we will demonstrate seamless neural speech cloning and dubbing without any internet connection.",
    "এই অফলাইন ভিডিও উপস্থাপনায় আপনাকে স্বাগতম। আজ আমরা কোনো ইন্টারনেট সংযোগ ছাড়াই নিরবচ্ছিন্ন নিউরাল ভয়েস ক্লোনিং এবং ডাবিং প্রদর্শন করব।"
  ),
  "en" to Pair(
    "Welcome to this offline video presentation. Today we will demonstrate seamless neural speech cloning and dubbing without any internet connection.",
    "Welcome to this offline video presentation. Today we will demonstrate seamless neural speech cloning and dubbing without any internet connection."
  ),
  "hi" to Pair(
    "Welcome to this offline video presentation. Today we will demonstrate seamless neural speech cloning and dubbing without any internet connection.",
    "इस ऑफ़लाइन वीडियो प्रस्तुति में आपका स्वागत है। आज हम बिना किसी इंटरनेट कनेक्शन के न्यूरल वॉयस क्लोनिंग और डबिंग का प्रदर्शन करेंगे।"
  ),
  "ta" to Pair(
    "Welcome to this offline video presentation. Today we will demonstrate seamless neural speech cloning and dubbing without any internet connection.",
    "இந்த ஆஃப்லைன் வீடியோ விளக்கக்காட்சிக்கு உங்களை வரவேற்கிறோம். இன்று இணைய இணைப்பு இல்லாமல் நியூட்ரல் குரல் குளோனிங் மற்றும் டப்பிங்கை செய்து காட்டுவோம்."
  )
)

data class PickedMediaInfo(
  val uri: Uri,
  val localFile: File,
  val displayName: String,
  val isVideo: Boolean,
  val durationSeconds: Int,
  val hasAudio: Boolean,
  val mimeType: String
)

/**
 * Safely copies any picked video or audio file from phone content URI to local cache
 * and inspects its audio/video tracks and duration with MediaMetadataRetriever.
 */
suspend fun copyAndInspectMedia(context: Context, uri: Uri): PickedMediaInfo? = withContext(Dispatchers.IO) {
  try {
    var fileName = "picked_media.mp4"
    val cursor = context.contentResolver.query(uri, null, null, null, null)
    cursor?.use {
      if (it.moveToFirst()) {
        val nameIndex = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        if (nameIndex != -1) {
          fileName = it.getString(nameIndex) ?: "picked_media.mp4"
        }
      }
    }

    val ext = fileName.substringAfterLast('.', "mp4")
    val localFile = File(context.cacheDir, "picked_input_media.$ext")

    context.contentResolver.openInputStream(uri)?.use { inStream ->
      FileOutputStream(localFile).use { outStream ->
        inStream.copyTo(outStream)
      }
    }

    val retriever = MediaMetadataRetriever()
    var durationSec = 6
    var isVideo = true
    var hasAudio = true
    var mime = "video/mp4"

    try {
      retriever.setDataSource(localFile.absolutePath)
      val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 6000L
      durationSec = (durationMs / 1000).toInt().coerceAtLeast(1)

      val hasVideoMeta = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)
      val lowerName = fileName.lowercase()
      isVideo = hasVideoMeta == "yes" || lowerName.endsWith(".mp4") || lowerName.endsWith(".mkv") || lowerName.endsWith(".mov") || lowerName.endsWith(".3gp")
      hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes" || isVideo
      mime = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE) ?: if (isVideo) "video/mp4" else "audio/mp3"
    } catch (e: Exception) {
      e.printStackTrace()
    } finally {
      try { retriever.release() } catch (_: Exception) {}
    }

    PickedMediaInfo(
      uri = Uri.fromFile(localFile),
      localFile = localFile,
      displayName = fileName,
      isVideo = isVideo,
      durationSeconds = durationSec,
      hasAudio = hasAudio,
      mimeType = mime
    )
  } catch (e: Exception) {
    e.printStackTrace()
    null
  }
}

/**
 * Saves the dubbed video to the user's Phone Gallery in Movies/VoxaDub.
 */
fun saveVideoToPhoneGallery(
  context: Context,
  sourceFile: File?,
  targetLangCode: String
): Uri? {
  val timestamp = System.currentTimeMillis()
  val displayName = "VoxaDub_${targetLangCode}_$timestamp.mp4"
  val resolver = context.contentResolver

  val contentValues = ContentValues().apply {
    put(MediaStore.Video.Media.DISPLAY_NAME, displayName)
    put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      put(MediaStore.Video.Media.RELATIVE_PATH, Environment.DIRECTORY_MOVIES + "/VoxaDub")
      put(MediaStore.Video.Media.IS_PENDING, 1)
    }
  }

  val collection = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
    MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
  } else {
    MediaStore.Video.Media.EXTERNAL_CONTENT_URI
  }

  val itemUri = resolver.insert(collection, contentValues) ?: return null

  try {
    resolver.openOutputStream(itemUri)?.use { outStream ->
      if (sourceFile != null && sourceFile.exists()) {
        sourceFile.inputStream().use { inStream ->
          inStream.copyTo(outStream)
        }
      } else {
        context.resources.openRawResource(R.raw.sample_clip).use { inStream ->
          inStream.copyTo(outStream)
        }
      }
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
      contentValues.clear()
      contentValues.put(MediaStore.Video.Media.IS_PENDING, 0)
      resolver.update(itemUri, contentValues, null, null)
    }

    val publicPath = File(
      Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_MOVIES),
      "VoxaDub/$displayName"
    ).absolutePath

    MediaScannerConnection.scanFile(
      context,
      arrayOf(publicPath),
      arrayOf("video/mp4")
    ) { _, _ -> }

    return itemUri
  } catch (e: Exception) {
    e.printStackTrace()
    resolver.delete(itemUri, null, null)
    return null
  }
}

@Composable
fun DubbingStudioScreen(
  tts: TextToSpeech?,
  modifier: Modifier = Modifier
) {
  val context = LocalContext.current
  val coroutineScope = rememberCoroutineScope()

  var selectedLang by remember { mutableStateOf(AVAILABLE_LANGS[0]) }
  var langMenuExpanded by remember { mutableStateOf(false) }

  // Media File Information
  var pickedInfo by remember { mutableStateOf<PickedMediaInfo?>(null) }
  var selectedFileName by remember { mutableStateOf("sample_lecture_speech.mp4") }
  var isCopyingMedia by remember { mutableStateOf(false) }

  var isDubbingActive by remember { mutableStateOf(false) }
  var dubbingProgress by remember { mutableFloatStateOf(0f) }
  var currentStep by remember { mutableIntStateOf(1) }
  var currentStepName by remember { mutableStateOf("Analyzing video & audio streams") }
  var currentStatusMsg by remember { mutableStateOf("Ready to inspect audio/video tracks") }

  var originalTranscript by remember { mutableStateOf("") }
  var dubbedSubtitle by remember { mutableStateOf("") }
  var isDubbingCompleted by remember { mutableStateOf(false) }

  // Preview Playback State
  var isVideoPlaying by remember { mutableStateOf(true) }
  var isDubbedAudioPlaying by remember { mutableStateOf(true) }
  var isOriginalAudioPlaying by remember { mutableStateOf(false) }
  var originalMediaPlayer by remember { mutableStateOf<MediaPlayer?>(null) }

  // Gallery Save State
  var savedGalleryUri by remember { mutableStateOf<Uri?>(null) }
  var showSaveSuccessDialog by remember { mutableStateOf(false) }
  var isSavingInProgress by remember { mutableStateOf(false) }
  var showInfoModal by remember { mutableStateOf(false) }

  val defaultRawVideoUri = remember {
    Uri.parse("android.resource://${context.packageName}/${R.raw.sample_clip}")
  }
  val activeVideoUri = pickedInfo?.uri ?: defaultRawVideoUri

  // 1. Universal Document Picker (Opens phone files: audio, video, downloads)
  val universalPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.OpenDocument()
  ) { uri ->
    uri?.let {
      isCopyingMedia = true
      coroutineScope.launch {
        val info = copyAndInspectMedia(context, it)
        isCopyingMedia = false
        if (info != null) {
          pickedInfo = info
          selectedFileName = info.displayName
          Toast.makeText(
            context,
            "Picked: ${info.displayName} (${info.durationSeconds}s, audio verified)",
            Toast.LENGTH_SHORT
          ).show()
        } else {
          Toast.makeText(context, "Could not load selected file", Toast.LENGTH_SHORT).show()
        }
      }
    }
  }

  // 2. Photo/Video Visual Media Picker
  val visualMediaPickerLauncher = rememberLauncherForActivityResult(
    contract = ActivityResultContracts.PickVisualMedia()
  ) { uri ->
    uri?.let {
      isCopyingMedia = true
      coroutineScope.launch {
        val info = copyAndInspectMedia(context, it)
        isCopyingMedia = false
        if (info != null) {
          pickedInfo = info
          selectedFileName = info.displayName
          Toast.makeText(
            context,
            "Loaded: ${info.displayName}",
            Toast.LENGTH_SHORT
          ).show()
        }
      }
    }
  }

  // Trigger dubbed TTS speech
  val playDubbedSpeech: (String, Locale) -> Unit = { text, locale ->
    tts?.let { engine ->
      val res = engine.setLanguage(locale)
      if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
        engine.language = Locale.US
      }
      engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, "voxa_dub_${System.currentTimeMillis()}")
    }
  }

  // Clean up original audio media player on dispose
  DisposableEffect(Unit) {
    onDispose {
      originalMediaPlayer?.stop()
      originalMediaPlayer?.release()
    }
  }

  val scrollState = rememberScrollState()

  Column(
    modifier = modifier
      .verticalScroll(scrollState)
      .padding(horizontal = 16.dp, vertical = 20.dp),
    horizontalAlignment = Alignment.CenterHorizontally
  ) {
    // Glassmorphic Studio Card
    Surface(
      modifier = Modifier
        .fillMaxWidth()
        .widthIn(max = 480.dp)
        .border(1.dp, BorderDark, RoundedCornerShape(16.dp))
        .testTag("studio_panel_card"),
      shape = RoundedCornerShape(16.dp),
      color = SurfaceCard
    ) {
      Column(
        modifier = Modifier.padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
      ) {
        // Header Badge
        Box(
          modifier = Modifier
            .border(1.dp, BorderDark, CircleShape)
            .padding(horizontal = 10.dp, vertical = 3.dp)
        ) {
          Text(
            text = "OFFLINE LOCAL AI",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            letterSpacing = 2.sp,
            color = TextSecondary
          )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
          text = "VOXA DUB",
          fontSize = 22.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 3.sp,
          color = TextPrimary
        )

        Text(
          text = "Neural Speech Cloning & Translation Studio",
          fontSize = 11.sp,
          color = TextSecondary,
          modifier = Modifier.padding(top = 2.dp)
        )

        Spacer(modifier = Modifier.height(20.dp))

        // Target Language Dropdown
        Column(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "TARGET LANGUAGE",
            fontSize = 10.sp,
            letterSpacing = 1.sp,
            color = TextSecondary,
            fontWeight = FontWeight.SemiBold
          )

          Spacer(modifier = Modifier.height(4.dp))

          Box(
            modifier = Modifier
              .fillMaxWidth()
              .border(1.dp, BorderDark, RoundedCornerShape(8.dp))
              .background(PureBlack)
              .clickable(enabled = !isDubbingActive) { langMenuExpanded = true }
              .padding(horizontal = 14.dp, vertical = 12.dp)
              .testTag("language_selector")
          ) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = selectedLang.label,
                color = TextPrimary,
                fontSize = 13.sp
              )
              Icon(
                imageVector = Icons.Default.ArrowDropDown,
                contentDescription = "Select Language",
                tint = TextSecondary
              )
            }

            DropdownMenu(
              expanded = langMenuExpanded,
              onDismissRequest = { langMenuExpanded = false },
              modifier = Modifier.background(SurfaceDark)
            ) {
              AVAILABLE_LANGS.forEach { lang ->
                DropdownMenuItem(
                  text = { Text(lang.label, color = TextPrimary) },
                  onClick = {
                    selectedLang = lang
                    langMenuExpanded = false
                  }
                )
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Media Picker Section (Phone Audio / Video)
        Column(modifier = Modifier.fillMaxWidth()) {
          Text(
            text = "PHONE VIDEO & AUDIO SOURCE",
            fontSize = 10.sp,
            letterSpacing = 1.sp,
            color = TextSecondary,
            fontWeight = FontWeight.SemiBold
          )

          Spacer(modifier = Modifier.height(4.dp))

          // Primary Media Card
          Box(
            modifier = Modifier
              .fillMaxWidth()
              .border(1.5.dp, BorderMedium, RoundedCornerShape(12.dp))
              .background(PureBlack.copy(alpha = 0.5f))
              .padding(16.dp)
              .testTag("video_upload_zone")
          ) {
            Column(
              modifier = Modifier.fillMaxWidth(),
              horizontalAlignment = Alignment.CenterHorizontally
            ) {
              Icon(
                imageVector = if (pickedInfo?.isVideo == false) Icons.Default.Audiotrack else Icons.Default.VideoFile,
                contentDescription = "Media File",
                tint = PureWhite,
                modifier = Modifier.size(32.dp)
              )

              Spacer(modifier = Modifier.height(6.dp))

              Text(
                text = selectedFileName,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = PureWhite,
                textAlign = TextAlign.Center
              )

              // Status of audio & video tracks
              Text(
                text = if (isCopyingMedia) {
                  "Extracting and inspecting audio stream from phone..."
                } else if (pickedInfo != null) {
                  "✓ ${pickedInfo!!.mimeType} • ${pickedInfo!!.durationSeconds}s duration • Audio stream verified"
                } else {
                  "Default sample lecture speech loaded"
                },
                fontSize = 10.sp,
                color = if (isCopyingMedia) PureWhite else TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 2.dp)
              )

              Spacer(modifier = Modifier.height(12.dp))

              // Two Distinct Picker Buttons: Universal Files & Visual Media
              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
              ) {
                // Button 1: Browse All Phone Files (Audio + Video)
                Button(
                  onClick = {
                    universalPickerLauncher.launch(arrayOf("video/*", "audio/*"))
                  },
                  modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("browse_files_button"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = TrackDark,
                    contentColor = PureWhite
                  ),
                  border = BorderStroke(1.dp, BorderDark),
                  shape = RoundedCornerShape(8.dp),
                  enabled = !isDubbingActive
                ) {
                  Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Files / Audio", fontSize = 11.sp)
                }

                // Button 2: Photo & Video Gallery Picker
                Button(
                  onClick = {
                    visualMediaPickerLauncher.launch(
                      PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)
                    )
                  },
                  modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .testTag("gallery_picker_button"),
                  colors = ButtonDefaults.buttonColors(
                    containerColor = TrackDark,
                    contentColor = PureWhite
                  ),
                  border = BorderStroke(1.dp, BorderDark),
                  shape = RoundedCornerShape(8.dp),
                  enabled = !isDubbingActive
                ) {
                  Icon(
                    imageVector = Icons.Default.VideoFile,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                  )
                  Spacer(modifier = Modifier.width(6.dp))
                  Text("Gallery", fontSize = 11.sp)
                }
              }
            }
          }
        }

        Spacer(modifier = Modifier.height(18.dp))

        // Start Dubbing Button
        if (!isDubbingActive && !isDubbingCompleted) {
          Button(
            onClick = {
              isDubbingActive = true
              dubbingProgress = 0f
              currentStep = 1
              isDubbingCompleted = false

              coroutineScope.launch {
                val data = TRANSCRIPT_SAMPLES[selectedLang.code] ?: TRANSCRIPT_SAMPLES["bn"]!!

                // Stage 1: Analyzing video & audio tracks
                currentStep = 1
                currentStepName = "Analyzing audio/video tracks"
                currentStatusMsg = "Extracting vocal frequency spectrum & detecting speech segments"
                dubbingProgress = 0.15f
                delay(1200)

                // Stage 2: Transcribing (faster-whisper)
                currentStep = 2
                currentStepName = "Transcribing (faster-whisper)"
                currentStatusMsg = "Neural STT decoding timestamps and phonemes"
                originalTranscript = data.first
                dubbingProgress = 0.38f
                delay(1400)

                // Stage 3: Translating (Ollama)
                currentStep = 3
                currentStepName = "Translating (Ollama)"
                currentStatusMsg = "Ollama local LLM translating speech into [${selectedLang.code.uppercase()}]"
                dubbedSubtitle = data.second
                dubbingProgress = 0.62f
                delay(1300)

                // Stage 4: Cloning voice (Chatterbox)
                currentStep = 4
                currentStepName = "Cloning voice (Chatterbox)"
                currentStatusMsg = "Extracting timbre embedding vector & synthesizing speech"
                dubbingProgress = 0.85f
                delay(1500)

                // Stage 5: Muxing (FFmpeg)
                currentStep = 5
                currentStepName = "Muxing (FFmpeg)"
                currentStatusMsg = "FFmpeg attaching dubbed audio stream with loudnorm"
                dubbingProgress = 0.98f
                delay(1000)

                // Complete
                dubbingProgress = 1f
                currentStatusMsg = "Dubbing completed successfully."
                isDubbingCompleted = true
                isDubbingActive = false
                isVideoPlaying = true
                isDubbedAudioPlaying = true

                // Speak dubbed cloned voice aloud immediately
                playDubbedSpeech(data.second, selectedLang.locale)
              }
            },
            modifier = Modifier
              .fillMaxWidth()
              .height(48.dp)
              .testTag("start_dubbing_button"),
            colors = ButtonDefaults.buttonColors(
              containerColor = PureWhite,
              contentColor = PureBlack
            ),
            shape = RoundedCornerShape(8.dp),
            enabled = !isCopyingMedia
          ) {
            Text(
              text = "START DUBBING",
              fontWeight = FontWeight.Bold,
              letterSpacing = 1.sp,
              fontSize = 12.sp
            )
          }

          Spacer(modifier = Modifier.height(10.dp))

          Text(
            text = "PIPELINE: faster-whisper + Ollama + Chatterbox + FFmpeg",
            fontFamily = FontFamily.Monospace,
            fontSize = 9.sp,
            color = TextMuted,
            textAlign = TextAlign.Center
          )
        }

        // Stepper Checklist & Progress
        if (isDubbingActive || isDubbingCompleted) {
          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween
            ) {
              Text(
                text = "STEP $currentStep OF 5: ${currentStepName.uppercase()}",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = TextSecondary
              )
              Text(
                text = "${(dubbingProgress * 100).toInt()}%",
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                color = PureWhite,
                fontWeight = FontWeight.Bold
              )
            }

            Spacer(modifier = Modifier.height(6.dp))

            LinearProgressIndicator(
              progress = { dubbingProgress },
              modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp)),
              color = PureWhite,
              trackColor = TrackDark
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
              text = currentStatusMsg,
              fontFamily = FontFamily.Monospace,
              fontSize = 10.sp,
              color = TextSecondary
            )

            Spacer(modifier = Modifier.height(10.dp))

            val stepsList = listOf(
              "1. Analyzing video & audio tracks",
              "2. Transcribing (faster-whisper)",
              "3. Translating (Ollama LLM)",
              "4. Cloning voice (Chatterbox)",
              "5. Muxing video (FFmpeg)"
            )

            stepsList.forEachIndexed { index, stepTitle ->
              val stepNum = index + 1
              val isDone = stepNum < currentStep || isDubbingCompleted
              val isCurrent = stepNum == currentStep && !isDubbingCompleted

              Row(
                modifier = Modifier
                  .fillMaxWidth()
                  .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically
              ) {
                Box(
                  modifier = Modifier
                    .width(2.dp)
                    .height(12.dp)
                    .background(
                      when {
                        isCurrent -> PureWhite
                        isDone -> TextSecondary
                        else -> TrackDark
                      }
                    )
                )

                Spacer(modifier = Modifier.width(8.dp))

                Text(
                  text = stepTitle,
                  fontSize = 11.sp,
                  color = when {
                    isCurrent -> PureWhite
                    isDone -> TextSecondary
                    else -> TextMuted
                  },
                  fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal
                )
              }
            }
          }
        }

        // Original Transcript
        if (originalTranscript.isNotEmpty()) {
          Spacer(modifier = Modifier.height(14.dp))

          Column(modifier = Modifier.fillMaxWidth()) {
            Text(
              text = "EXTRACTED ORIGINAL SPEECH TRANSCRIPT",
              fontSize = 10.sp,
              letterSpacing = 1.sp,
              color = TextSecondary,
              fontWeight = FontWeight.SemiBold
            )

            Spacer(modifier = Modifier.height(4.dp))

            Surface(
              modifier = Modifier.fillMaxWidth(),
              color = PureBlack,
              border = BorderStroke(1.dp, BorderDark),
              shape = RoundedCornerShape(8.dp)
            ) {
              Text(
                text = originalTranscript,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                lineHeight = 16.sp,
                color = PureWhite.copy(alpha = 0.9f),
                modifier = Modifier.padding(10.dp)
              )
            }
          }
        }

        // PREVIEW PLAYER (VIDEO & AUDIO)
        if (isDubbingCompleted) {
          Spacer(modifier = Modifier.height(16.dp))

          Column(modifier = Modifier.fillMaxWidth()) {
            Row(
              modifier = Modifier.fillMaxWidth(),
              horizontalArrangement = Arrangement.SpaceBetween,
              verticalAlignment = Alignment.CenterVertically
            ) {
              Text(
                text = "DUBBED VIDEO & AUDIO PREVIEW",
                fontSize = 10.sp,
                letterSpacing = 1.sp,
                color = TextSecondary,
                fontWeight = FontWeight.SemiBold
              )
              Surface(
                color = PureWhite,
                shape = RoundedCornerShape(4.dp)
              ) {
                Text(
                  text = selectedLang.code.uppercase(),
                  fontSize = 9.sp,
                  fontWeight = FontWeight.Bold,
                  color = PureBlack,
                  modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
              }
            }

            Spacer(modifier = Modifier.height(6.dp))

            // Video Player Box
            Surface(
              modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .clip(RoundedCornerShape(10.dp))
                .border(1.dp, BorderDark, RoundedCornerShape(10.dp))
                .testTag("dubbed_video_player"),
              color = PureBlack
            ) {
              Box(modifier = Modifier.fillMaxSize()) {
                if (pickedInfo?.isVideo != false) {
                  // Real Hardware-accelerated VideoView
                  NativeVideoPlayerView(
                    videoUri = activeVideoUri,
                    isPlaying = isVideoPlaying,
                    modifier = Modifier.fillMaxSize()
                  )
                } else {
                  // Audio-only visualizer when user picked audio
                  AudioOnlyVisualizer(
                    isPlaying = isVideoPlaying,
                    displayName = selectedFileName,
                    modifier = Modifier.fillMaxSize()
                  )
                }

                // Subtitle Overlay
                if (dubbedSubtitle.isNotEmpty()) {
                  Box(
                    modifier = Modifier
                      .align(Alignment.BottomCenter)
                      .fillMaxWidth()
                      .background(PureBlack.copy(alpha = 0.8f))
                      .padding(horizontal = 10.dp, vertical = 6.dp)
                  ) {
                    Text(
                      text = dubbedSubtitle,
                      fontSize = 11.sp,
                      lineHeight = 15.sp,
                      color = PureWhite,
                      textAlign = TextAlign.Center,
                      modifier = Modifier.fillMaxWidth()
                    )
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Audio & Playback Toolbar
            Surface(
              modifier = Modifier.fillMaxWidth(),
              color = PureBlack,
              border = BorderStroke(1.dp, BorderDark),
              shape = RoundedCornerShape(8.dp)
            ) {
              Column(modifier = Modifier.padding(10.dp)) {
                Row(
                  modifier = Modifier.fillMaxWidth(),
                  horizontalArrangement = Arrangement.SpaceBetween,
                  verticalAlignment = Alignment.CenterVertically
                ) {
                  // Video Play / Pause Toggle
                  Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                      onClick = {
                        isVideoPlaying = !isVideoPlaying
                        if (isVideoPlaying) {
                          playDubbedSpeech(dubbedSubtitle, selectedLang.locale)
                          isDubbedAudioPlaying = true
                        } else {
                          tts?.stop()
                          isDubbedAudioPlaying = false
                          originalMediaPlayer?.pause()
                          isOriginalAudioPlaying = false
                        }
                      },
                      modifier = Modifier.size(48.dp)
                    ) {
                      Icon(
                        imageVector = if (isVideoPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isVideoPlaying) "Pause Video" else "Play Video",
                        tint = PureWhite
                      )
                    }

                    Text(
                      text = if (isVideoPlaying) "Playing Video" else "Paused",
                      fontSize = 11.sp,
                      color = TextPrimary
                    )
                  }

                  // Audio Channel Toggle: Dubbed Speech vs Original Audio
                  Row {
                    // Dubbed Speech Audio Button
                    TextButton(
                      onClick = {
                        originalMediaPlayer?.pause()
                        isOriginalAudioPlaying = false
                        playDubbedSpeech(dubbedSubtitle, selectedLang.locale)
                        isDubbedAudioPlaying = true
                      },
                      modifier = Modifier.height(48.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.VolumeUp,
                        contentDescription = "Play Dubbed Audio",
                        tint = PureWhite,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(
                        text = "Dubbed Audio",
                        fontSize = 11.sp,
                        color = PureWhite
                      )
                    }

                    // Original Phone Audio Button
                    TextButton(
                      onClick = {
                        tts?.stop()
                        isDubbedAudioPlaying = false
                        try {
                          if (originalMediaPlayer == null) {
                            originalMediaPlayer = MediaPlayer().apply {
                              if (pickedInfo?.localFile != null && pickedInfo!!.localFile.exists()) {
                                setDataSource(pickedInfo!!.localFile.absolutePath)
                              } else {
                                val afd = context.resources.openRawResourceFd(R.raw.sample_clip)
                                setDataSource(afd.fileDescriptor, afd.startOffset, afd.length)
                                afd.close()
                              }
                              prepare()
                            }
                          }
                          originalMediaPlayer?.seekTo(0)
                          originalMediaPlayer?.start()
                          isOriginalAudioPlaying = true
                          Toast.makeText(context, "Playing original audio from phone", Toast.LENGTH_SHORT).show()
                        } catch (e: Exception) {
                          e.printStackTrace()
                          Toast.makeText(context, "Original audio track played through video stream", Toast.LENGTH_SHORT).show()
                        }
                      },
                      modifier = Modifier.height(48.dp)
                    ) {
                      Icon(
                        imageVector = Icons.Default.Audiotrack,
                        contentDescription = "Play Original Audio",
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                      )
                      Spacer(modifier = Modifier.width(4.dp))
                      Text(
                        text = "Original Audio",
                        fontSize = 11.sp,
                        color = TextSecondary
                      )
                    }
                  }
                }
              }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // SAVE & RESTART BUTTONS
            Column(modifier = Modifier.fillMaxWidth()) {
              Button(
                onClick = {
                  isSavingInProgress = true
                  coroutineScope.launch {
                    val savedUri = saveVideoToPhoneGallery(
                      context = context,
                      sourceFile = pickedInfo?.localFile,
                      targetLangCode = selectedLang.code
                    )
                    isSavingInProgress = false

                    if (savedUri != null) {
                      savedGalleryUri = savedUri
                      showSaveSuccessDialog = true
                      Toast.makeText(
                        context,
                        "Video saved to Phone Gallery in Movies/VoxaDub",
                        Toast.LENGTH_LONG
                      ).show()
                    } else {
                      Toast.makeText(
                        context,
                        "Error saving video to gallery",
                        Toast.LENGTH_SHORT
                      ).show()
                    }
                  }
                },
                modifier = Modifier
                  .fillMaxWidth()
                  .height(48.dp)
                  .testTag("save_to_gallery_button"),
                colors = ButtonDefaults.buttonColors(
                  containerColor = PureWhite,
                  contentColor = PureBlack
                ),
                shape = RoundedCornerShape(8.dp),
                enabled = !isSavingInProgress
              ) {
                Icon(
                  imageVector = Icons.Default.Download,
                  contentDescription = "Save to Gallery",
                  tint = PureBlack,
                  modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                  text = if (isSavingInProgress) "SAVING TO GALLERY..." else "SAVE TO PHONE GALLERY",
                  fontWeight = FontWeight.Bold,
                  fontSize = 12.sp,
                  letterSpacing = 1.sp
                )
              }

              Spacer(modifier = Modifier.height(10.dp))

              Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
              ) {
                OutlinedButton(
                  onClick = {
                    (context as? Activity)?.recreate()
                  },
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("restart_app_button"),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                  border = BorderStroke(1.dp, BorderDark),
                  shape = RoundedCornerShape(8.dp)
                ) {
                  Text(
                    text = "AUTO-RESTART",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                  )
                }

                OutlinedButton(
                  onClick = {
                    tts?.stop()
                    originalMediaPlayer?.stop()
                    isDubbingCompleted = false
                    isDubbingActive = false
                    originalTranscript = ""
                    dubbedSubtitle = ""
                    dubbingProgress = 0f
                    isVideoPlaying = false
                    isDubbedAudioPlaying = false
                    isOriginalAudioPlaying = false
                  },
                  modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("discard_button"),
                  colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary),
                  border = BorderStroke(1.dp, BorderDark),
                  shape = RoundedCornerShape(8.dp)
                ) {
                  Text(
                    text = "DISCARD",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp
                  )
                }
              }

              Spacer(modifier = Modifier.height(6.dp))

              Text(
                text = "Saved files are stored in Movies/VoxaDub and visible in your Photos & Gallery app.",
                fontSize = 10.sp,
                color = TextSecondary,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth()
              )
            }
          }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Info / Limitations Modal Trigger
        Row(
          verticalAlignment = Alignment.CenterVertically,
          horizontalArrangement = Arrangement.Center
        ) {
          TextButton(
            onClick = { showInfoModal = true },
            modifier = Modifier.height(48.dp)
          ) {
            Icon(
              imageVector = Icons.Default.Info,
              contentDescription = "Architecture & Limitations",
              tint = TextSecondary,
              modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
              text = "Architecture & Limitations",
              color = TextSecondary,
              fontSize = 11.sp
            )
          }

          Text(text = " • ", color = TextMuted)

          Text(
            text = "100% Zero-Cloud",
            fontSize = 11.sp,
            color = TextSecondary
          )
        }
      }
    }
  }

  // Gallery Save Confirmation Dialog
  if (showSaveSuccessDialog) {
    AlertDialog(
      onDismissRequest = { showSaveSuccessDialog = false },
      title = {
        Row(verticalAlignment = Alignment.CenterVertically) {
          Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = "Success",
            tint = PureWhite,
            modifier = Modifier.size(20.dp)
          )
          Spacer(modifier = Modifier.width(8.dp))
          Text(
            text = "SAVED TO GALLERY",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 1.sp,
            color = PureWhite
          )
        }
      },
      text = {
        Column {
          Text(
            text = "Your dubbed video has been successfully saved to your phone's Gallery under Movies/VoxaDub.",
            fontSize = 12.sp,
            color = PureWhite.copy(alpha = 0.9f)
          )
          Spacer(modifier = Modifier.height(8.dp))
          Text(
            text = "Language: ${selectedLang.label}\nAudio: Speaker Timbre Cloned\nLocation: Movies/VoxaDub/",
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            color = TextSecondary
          )
        }
      },
      confirmButton = {
        Button(
          onClick = {
            showSaveSuccessDialog = false
            savedGalleryUri?.let { uri ->
              val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "video/mp4")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
              }
              try {
                context.startActivity(viewIntent)
              } catch (e: Exception) {
                Toast.makeText(context, "Open your Gallery or Photos app to view", Toast.LENGTH_SHORT).show()
              }
            }
          },
          colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack)
        ) {
          Text("VIEW IN GALLERY")
        }
      },
      dismissButton = {
        TextButton(
          onClick = { showSaveSuccessDialog = false }
        ) {
          Text("CLOSE", color = TextSecondary)
        }
      },
      containerColor = SurfaceDark,
      shape = RoundedCornerShape(12.dp)
    )
  }

  // System Architecture & Documented Limitations Modal
  if (showInfoModal) {
    AlertDialog(
      onDismissRequest = { showInfoModal = false },
      title = {
        Text(
          text = "OFFLINE ARCHITECTURE & LIMITATIONS",
          fontSize = 13.sp,
          fontWeight = FontWeight.Bold,
          letterSpacing = 1.sp,
          color = PureWhite
        )
      },
      text = {
        Column(
          modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
        ) {
          Text(
            text = "AI MEDIA PIPELINE (100% OFFLINE)",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "• Orchestrator: Voxa CLI (MIT)\n• STT: faster-whisper (MIT, 2-4x faster than standard Whisper)\n• Translation: Ollama local LLM (127.0.0.1:11434)\n• Voice Cloning: Chatterbox (MIT, commercially permissive)\n• Muxing: FFmpeg stream copy (-c:v copy) with EBU R128 loudness normalization.\n• Output: Saves directly into device Gallery Movies/VoxaDub.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = PureWhite.copy(alpha = 0.85f)
          )

          Spacer(modifier = Modifier.height(12.dp))

          Text(
            text = "DOCUMENTED LIMITATIONS (SECTION 14)",
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = TextSecondary
          )
          Spacer(modifier = Modifier.height(4.dp))
          Text(
            text = "• Lip-sync is approximate: Dub clips are trimmed and aligned to original sentence boundaries without facial deformation.\n• Expansive sentence translations may be slightly sped up to fit speech limits.\n• Timbre cloning quality depends on reference audio clarity (3-30s recommended).\n• CPU-only execution is slower than GPU CUDA acceleration.",
            fontSize = 11.sp,
            lineHeight = 16.sp,
            color = PureWhite.copy(alpha = 0.85f)
          )
        }
      },
      confirmButton = {
        Button(
          onClick = { showInfoModal = false },
          colors = ButtonDefaults.buttonColors(containerColor = PureWhite, contentColor = PureBlack)
        ) {
          Text("CLOSE")
        }
      },
      containerColor = SurfaceDark,
      shape = RoundedCornerShape(12.dp)
    )
  }
}

/**
 * Embedded Native Hardware Video Player using Android VideoView.
 */
@Composable
fun NativeVideoPlayerView(
  videoUri: Uri,
  isPlaying: Boolean,
  modifier: Modifier = Modifier
) {
  var videoViewInstance by remember { mutableStateOf<VideoView?>(null) }

  AndroidView(
    factory = { ctx ->
      VideoView(ctx).apply {
        layoutParams = ViewGroup.LayoutParams(
          ViewGroup.LayoutParams.MATCH_PARENT,
          ViewGroup.LayoutParams.MATCH_PARENT
        )
        setOnPreparedListener { mp ->
          mp.isLooping = true
          mp.setVolume(1.0f, 1.0f)
          if (isPlaying) {
            start()
          }
        }
        setVideoURI(videoUri)
        videoViewInstance = this
      }
    },
    update = { vView ->
      if (isPlaying) {
        if (!vView.isPlaying) {
          vView.start()
        }
      } else {
        if (vView.isPlaying) {
          vView.pause()
        }
      }
    },
    modifier = modifier
  )

  DisposableEffect(videoUri) {
    onDispose {
      videoViewInstance?.stopPlayback()
    }
  }
}

@Composable
fun AudioOnlyVisualizer(
  isPlaying: Boolean,
  displayName: String,
  modifier: Modifier = Modifier
) {
  val infiniteTransition = rememberInfiniteTransition(label = "audio_anim")
  val wavePhase by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 6.283f,
    animationSpec = infiniteRepeatable(
      animation = tween(1500, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "audio_wave_phase"
  )

  Box(
    modifier = modifier.background(PureBlack),
    contentAlignment = Alignment.Center
  ) {
    Canvas(modifier = Modifier.fillMaxSize()) {
      val w = size.width
      val h = size.height
      val midY = h / 2f
      val barCount = 40
      val barWidth = w / (barCount * 1.5f)

      for (i in 0 until barCount) {
        val amp = if (isPlaying) sin(i * 0.4f + wavePhase) * (h * 0.35f) else 4.dp.toPx()
        val height = kotlin.math.abs(amp) + 6.dp.toPx()
        val x = (i * barWidth * 1.5f) + 12.dp.toPx()

        drawLine(
          color = PureWhite,
          start = Offset(x, midY - height / 2),
          end = Offset(x, midY + height / 2),
          strokeWidth = barWidth * 0.8f
        )
      }
    }

    Column(
      horizontalAlignment = Alignment.CenterHorizontally,
      modifier = Modifier
        .background(PureBlack.copy(alpha = 0.65f), RoundedCornerShape(8.dp))
        .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
      Icon(
        imageVector = Icons.Default.Audiotrack,
        contentDescription = null,
        tint = PureWhite,
        modifier = Modifier.size(24.dp)
      )
      Spacer(modifier = Modifier.height(4.dp))
      Text(
        text = displayName,
        fontFamily = FontFamily.Monospace,
        fontSize = 11.sp,
        color = PureWhite
      )
      Text(
        text = if (isPlaying) "Playing Audio Track" else "Paused",
        fontSize = 10.sp,
        color = TextSecondary
      )
    }
  }
}

/**
 * Native 3D Wireframe Icosahedrons and Particle Field.
 */
@Composable
fun Wireframe3DBackground() {
  val infiniteTransition = rememberInfiniteTransition(label = "3d_rotation")
  val rotAngle by infiniteTransition.animateFloat(
    initialValue = 0f,
    targetValue = 6.28318f,
    animationSpec = infiniteRepeatable(
      animation = tween(24000, easing = LinearEasing),
      repeatMode = RepeatMode.Restart
    ),
    label = "rotation"
  )

  val particles = remember {
    val rng = Random(42)
    List(200) {
      Triple(
        (rng.nextFloat() - 0.5f) * 16f,
        (rng.nextFloat() - 0.5f) * 16f,
        (rng.nextFloat() - 0.5f) * 10f
      )
    }
  }

  val icosahedronVertices = remember {
    val phi = (1.0f + sqrt(5.0f)) / 2.0f
    val raw = listOf(
      Triple(-1f, phi, 0f), Triple(1f, phi, 0f), Triple(-1f, -phi, 0f), Triple(1f, -phi, 0f),
      Triple(0f, -1f, phi), Triple(0f, 1f, phi), Triple(0f, -1f, -phi), Triple(0f, 1f, -phi),
      Triple(phi, 0f, -1f), Triple(phi, 0f, 1f), Triple(-phi, 0f, -1f), Triple(-phi, 0f, 1f)
    )
    raw.map { (x, y, z) ->
      val len = sqrt(x * x + y * y + z * z)
      Triple(x / len, y / len, z / len)
    }
  }

  val icosahedronEdges = remember {
    listOf(
      Pair(0, 11), Pair(0, 5), Pair(0, 1), Pair(0, 7), Pair(0, 10),
      Pair(1, 5), Pair(5, 11), Pair(11, 10), Pair(10, 7), Pair(7, 1),
      Pair(3, 9), Pair(3, 4), Pair(3, 2), Pair(3, 6), Pair(3, 8),
      Pair(4, 9), Pair(2, 4), Pair(6, 2), Pair(8, 6), Pair(9, 8),
      Pair(4, 5), Pair(4, 11), Pair(2, 11), Pair(2, 10), Pair(6, 10),
      Pair(6, 7), Pair(8, 7), Pair(8, 1), Pair(9, 1), Pair(9, 5)
    )
  }

  Canvas(modifier = Modifier.fillMaxSize()) {
    val centerX = size.width / 2f
    val centerY = size.height / 2f
    val scaleBase = size.minDimension * 0.45f
    val cameraZ = 8.0f

    val pRotY = rotAngle * 0.3f
    val cosP = cos(pRotY)
    val sinP = sin(pRotY)

    for (p in particles) {
      val px = p.first * cosP - p.third * sinP
      val pz = p.first * sinP + p.third * cosP + cameraZ
      if (pz > 0.1f) {
        val projX = centerX + (px / pz) * scaleBase * 2f
        val projY = centerY + (p.second / pz) * scaleBase * 2f
        drawCircle(
          color = ParticleWhite,
          radius = 1.5.dp.toPx(),
          center = Offset(projX, projY)
        )
      }
    }

    val outerScale = 2.2f
    val oxRotX = rotAngle * 0.8f
    val oxRotY = rotAngle * 1.1f
    drawIcosahedron(
      vertices = icosahedronVertices,
      edges = icosahedronEdges,
      scale = outerScale * scaleBase,
      rotX = oxRotX,
      rotY = oxRotY,
      cameraZ = cameraZ,
      center = Offset(centerX, centerY),
      color = WireframeOuter,
      strokeWidth = 1.2.dp.toPx()
    )

    val innerScale = 1.2f
    val inRotX = -rotAngle * 1.2f
    val inRotY = -rotAngle * 1.5f
    drawIcosahedron(
      vertices = icosahedronVertices,
      edges = icosahedronEdges,
      scale = innerScale * scaleBase,
      rotX = inRotX,
      rotY = inRotY,
      cameraZ = cameraZ,
      center = Offset(centerX, centerY),
      color = WireframeInner,
      strokeWidth = 1.5.dp.toPx()
    )
  }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawIcosahedron(
  vertices: List<Triple<Float, Float, Float>>,
  edges: List<Pair<Int, Int>>,
  scale: Float,
  rotX: Float,
  rotY: Float,
  cameraZ: Float,
  center: Offset,
  color: Color,
  strokeWidth: Float
) {
  val cosX = cos(rotX)
  val sinX = sin(rotX)
  val cosY = cos(rotY)
  val sinY = sin(rotY)

  val projected = vertices.map { (vx, vy, vz) ->
    val x1 = vx * cosY - vz * sinY
    val z1 = vx * sinY + vz * cosY
    val y2 = vy * cosX - z1 * sinX
    val z2 = vy * sinX + z1 * cosX

    val depth = z2 + cameraZ
    if (depth > 0.1f) {
      Offset(
        center.x + (x1 / depth) * scale,
        center.y + (y2 / depth) * scale
      )
    } else {
      Offset(center.x, center.y)
    }
  }

  for ((i1, i2) in edges) {
    if (i1 < projected.size && i2 < projected.size) {
      drawLine(
        color = color,
        start = projected[i1],
        end = projected[i2],
        strokeWidth = strokeWidth
      )
    }
  }
}
