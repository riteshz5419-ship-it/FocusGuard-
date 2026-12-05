// ============================================================================
// 1. app/build.gradle.kts
// ============================================================================
/*
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.focusguard.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.focusguard.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildFeatures {
        compose = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")

    val cameraXVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraXVersion")
    implementation("androidx.camera:camera-camera2:$cameraXVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraXVersion")
    implementation("androidx.camera:camera-view:$cameraXVersion")

    implementation("com.google.mlkit:face-detection:16.1.7")
}
*/

// ============================================================================
// 2. app/src/main/AndroidManifest.xml
// ============================================================================
/*
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    xmlns:tools="http://schemas.android.com/tools">

    <uses-feature
        android:name="android.hardware.camera.any"
        android:required="true" />

    <uses-permission android:name="android.permission.CAMERA" />
    <uses-permission
        android:name="android.permission.QUERY_ALL_PACKAGES"
        tools:ignore="QueryAllPackagesPermission" />

    <application
        android:allowBackup="false"
        android:icon="@mipmap/ic_launcher"
        android:roundIcon="@mipmap/ic_launcher_round"
        android:label="FocusGuard AI"
        android:theme="@android:style/Theme.Material.NoActionBar">

        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>

        <activity
            android:name=".BlockOverlayActivity"
            android:exported="false"
            android:excludeFromRecents="true"
            android:launchMode="singleTop"
            android:showOnLockScreen="true" />

        <service
            android:name=".FocusAccessibilityService"
            android:exported="false"
            android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE">
            <intent-filter>
                <action android:name="android.accessibilityservice.AccessibilityService" />
            </intent-filter>
            <meta-data
                android:name="android.accessibilityservice"
                android:resource="@xml/accessibility_service_config" />
        </service>

        <receiver
            android:name=".FocusDeviceAdminReceiver"
            android:exported="true"
            android:permission="android.permission.BIND_DEVICE_ADMIN">
            <meta-data
                android:name="android.app.device_admin"
                android:resource="@xml/device_admin_receiver" />
            <intent-filter>
                <action android:name="android.app.action.DEVICE_ADMIN_ENABLED" />
            </intent-filter>
        </receiver>
    </application>
</manifest>
*/

// ============================================================================
// 3. app/src/main/res/xml/accessibility_service_config.xml
// ============================================================================
/*
<?xml version="1.0" encoding="utf-8"?>
<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:accessibilityFlags="flagDefault|flagRetrieveInteractiveWindows"
    android:canRetrieveWindowContent="true"
    android:notificationTimeout="100" />
*/

// ============================================================================
// 4. app/src/main/res/xml/device_admin_receiver.xml
// ============================================================================
/*
<?xml version="1.0" encoding="utf-8"?>
<device-admin xmlns:android="http://schemas.android.com/apk/res/android">
    <uses-policies>
        <force-lock />
    </uses-policies>
</device-admin>
*/

// ============================================================================
// 5. FocusGuardCore.kt (Theme, Logo UI, Storage, PIN & Face Matching)
// ============================================================================
package com.focusguard.app

import android.app.admin.DeviceAdminReceiver
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import kotlin.math.abs
import kotlin.math.sqrt

val DarkBg = Color(0xFF090A0F)
val CardBg = Color(0xFF12151E)
val CyanAccent = Color(0xFF00F0FF)
val CrimsonAlert = Color(0xFFFF2A5F)
val EmeraldSafe = Color(0xFF00E676)
val TextMuted = Color(0xFF8E96A8)

data class AppEntry(
    val name: String,
    val packageName: String,
    val icon: Bitmap?
)

data class FaceMetrics(
    val leftEyeRatioX: Float,
    val leftEyeRatioY: Float,
    val rightEyeRatioX: Float,
    val rightEyeRatioY: Float,
    val noseRatioX: Float,
    val noseRatioY: Float,
    val mouthRatioY: Float,
    val aspectRatio: Float
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("lex", leftEyeRatioX)
        put("ley", leftEyeRatioY)
        put("rex", rightEyeRatioX)
        put("rey", rightEyeRatioY)
        put("nx", noseRatioX)
        put("ny", noseRatioY)
        put("my", mouthRatioY)
        put("ar", aspectRatio)
    }

    companion object {
        fun fromJson(json: JSONObject?): FaceMetrics? {
            if (json == null) return null
            return try {
                FaceMetrics(
                    leftEyeRatioX = json.optDouble("lex", 0.32).toFloat(),
                    leftEyeRatioY = json.optDouble("ley", 0.38).toFloat(),
                    rightEyeRatioX = json.optDouble("rex", 0.68).toFloat(),
                    rightEyeRatioY = json.optDouble("rey", 0.38).toFloat(),
                    noseRatioX = json.optDouble("nx", 0.50).toFloat(),
                    noseRatioY = json.optDouble("ny", 0.56).toFloat(),
                    mouthRatioY = json.optDouble("my", 0.76).toFloat(),
                    aspectRatio = json.optDouble("ar", 1.0).toFloat()
                )
            } catch (_: Exception) {
                null
            }
        }
    }
}

@Composable
fun FocusGuardLogoBadge(
    modifier: Modifier = Modifier,
    size: Dp = 56.dp,
    borderColor: Color = CyanAccent.copy(alpha = 0.7f)
) {
    val context = LocalContext.current
    val launcherResId = remember {
        context.resources.getIdentifier("ic_launcher", "mipmap", context.packageName)
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(14.dp))
            .background(CardBg)
            .border(1.5.dp, borderColor, RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (launcherResId != 0) {
            Image(
                painter = painterResource(id = launcherResId),
                contentDescription = "Focus Guard Logo",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Icon(
                imageVector = Icons.Default.Security,
                contentDescription = "Focus Guard Logo",
                tint = CyanAccent,
                modifier = Modifier.size(size * 0.55f)
            )
        }
    }
}

object FocusGuardStore {
    private const val PREFS_NAME = "focusguard_strict_prefs"
    private const val KEY_PROTECTION = "protection_enabled"
    private const val KEY_BLOCKED_APPS = "blocked_packages"
    private const val KEY_FACE_ENROLLED = "face_enrolled"
    private const val KEY_FACE_METRICS = "face_metrics_json"
    private const val KEY_COOLDOWN_UNTIL = "cooldown_until_ms"
    private const val KEY_COOLDOWN_MINUTES = "cooldown_minutes"
    private const val KEY_BLOCK_COUNT = "block_count"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val FACE_FILE_NAME = "owner_face_signature.png"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isProtectionEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PROTECTION, true)

    fun setProtectionEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_PROTECTION, enabled).apply()
    }

    fun getBlockedPackages(context: Context): Set<String> =
        prefs(context).getStringSet(KEY_BLOCKED_APPS, emptySet())?.toSet() ?: emptySet()

    fun setBlockedPackage(context: Context, pkg: String, blocked: Boolean) {
        val current = getBlockedPackages(context).toMutableSet()
        if (blocked) current.add(pkg) else current.remove(pkg)
        prefs(context).edit().putStringSet(KEY_BLOCKED_APPS, current).apply()
    }

    fun isFaceEnrolled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_FACE_ENROLLED, false) && getOwnerFaceFile(context).exists()

    fun getCooldownMinutes(context: Context): Int =
        prefs(context).getInt(KEY_COOLDOWN_MINUTES, 60)

    fun setCooldownMinutes(context: Context, minutes: Int) {
        prefs(context).edit().putInt(KEY_COOLDOWN_MINUTES, minutes).apply()
    }

    fun activateCooldown(context: Context) {
        val until = System.currentTimeMillis() + getCooldownMinutes(context) * 60_000L
        val count = prefs(context).getInt(KEY_BLOCK_COUNT, 0) + 1
        prefs(context).edit()
            .putLong(KEY_COOLDOWN_UNTIL, until)
            .putInt(KEY_BLOCK_COUNT, count)
            .apply()
    }

    fun remainingCooldownMillis(context: Context): Long {
        val until = prefs(context).getLong(KEY_COOLDOWN_UNTIL, 0L)
        return (until - System.currentTimeMillis()).coerceAtLeast(0L)
    }

    fun getBlockedCount(context: Context): Int =
        prefs(context).getInt(KEY_BLOCK_COUNT, 0)

    fun hasPin(context: Context): Boolean =
        prefs(context).getString(KEY_PIN_HASH, null) != null

    fun setPin(context: Context, newPin: String) {
        prefs(context).edit().putString(KEY_PIN_HASH, sha256(newPin)).apply()
    }

    fun verifyPin(context: Context, candidatePin: String): Boolean {
        val savedHash = prefs(context).getString(KEY_PIN_HASH, null) ?: return true
        return savedHash == sha256(candidatePin)
    }

    fun getOwnerFaceFile(context: Context): File =
        File(context.filesDir, FACE_FILE_NAME)

    fun saveOwnerFace(context: Context, faceBitmap: Bitmap, metrics: FaceMetrics?): Boolean {
        return try {
            val normalized = normalizeFacePatch(faceBitmap)
            FileOutputStream(getOwnerFaceFile(context)).use { out ->
                normalized.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            val editor = prefs(context)
                .edit()
                .putBoolean(KEY_FACE_ENROLLED, true)
            if (metrics != null) {
                editor.putString(KEY_FACE_METRICS, metrics.toJson().toString())
            }
            editor.apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun isOwnerFaceMatch(context: Context, candidateFace: Bitmap, candidateMetrics: FaceMetrics?): Boolean {
        val file = getOwnerFaceFile(context)
        if (!file.exists()) return false
        val enrolledBmp = BitmapFactory.decodeFile(file.absolutePath) ?: return false

        val refPatch = normalizeFacePatch(enrolledBmp)
        val curPatch = normalizeFacePatch(candidateFace)

        val visualDistance = normalizedPatchDistance(refPatch, curPatch)

        val savedMetrics = prefs(context).getString(KEY_FACE_METRICS, null)?.let { raw ->
            try {
                FaceMetrics.fromJson(JSONObject(raw))
            } catch (_: Exception) {
                null
            }
        }

        val landmarkDistance = if (savedMetrics != null && candidateMetrics != null) {
            val d1 = abs(savedMetrics.leftEyeRatioX - candidateMetrics.leftEyeRatioX) +
                abs(savedMetrics.leftEyeRatioY - candidateMetrics.leftEyeRatioY)
            val d2 = abs(savedMetrics.rightEyeRatioX - candidateMetrics.rightEyeRatioX) +
                abs(savedMetrics.rightEyeRatioY - candidateMetrics.rightEyeRatioY)
            val d3 = abs(savedMetrics.noseRatioX - candidateMetrics.noseRatioX) +
                abs(savedMetrics.noseRatioY - candidateMetrics.noseRatioY)
            val d4 = abs(savedMetrics.mouthRatioY - candidateMetrics.mouthRatioY)
            val d5 = abs(savedMetrics.aspectRatio - candidateMetrics.aspectRatio) * 0.4f
            ((d1 + d2 + d3 + d4) / 4.0f) + d5
        } else {
            visualDistance
        }

        val combinedScore = (visualDistance * 0.65f) + (landmarkDistance * 0.35f)
        return combinedScore < 0.24f
    }

    private fun normalizeFacePatch(source: Bitmap): Bitmap {
        val size = 64
        val scaled = Bitmap.createScaledBitmap(source, size, size, true)
        val gray = FloatArray(size * size)
        var sum = 0.0
        for (i in 0 until size * size) {
            val x = i % size
            val y = i / size
            val px = scaled.getPixel(x, y)
            val lum = (0.299f * AndroidColor.red(px)) +
                (0.587f * AndroidColor.green(px)) +
                (0.114f * AndroidColor.blue(px))
            gray[i] = lum
            sum += lum
        }
        val mean = (sum / (size * size)).toFloat()
        var sqDiffSum = 0.0
        for (v in gray) {
            val diff = v - mean
            sqDiffSum += diff * diff
        }
        val std = sqrt(sqDiffSum / (size * size)).toFloat().coerceAtLeast(8f)

        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (i in 0 until size * size) {
            val x = i % size
            val y = i / size
            val normVal = (((gray[i] - mean) / std) * 32f + 128f).toInt().coerceIn(0, 255)
            out.setPixel(x, y, AndroidColor.rgb(normVal, normVal, normVal))
        }
        return out
    }

    private fun normalizedPatchDistance(a: Bitmap, b: Bitmap): Float {
        val w = minOf(a.width, b.width)
        val h = minOf(a.height, b.height)
        if (w <= 0 || h <= 0) return 1f
        var diff = 0.0
        for (y in 0 until h) {
            for (x in 0 until w) {
                val pA = AndroidColor.red(a.getPixel(x, y)) / 255.0
                val pB = AndroidColor.red(b.getPixel(x, y)) / 255.0
                diff += abs(pA - pB)
            }
        }
        return (diff / (w * h)).toFloat()
    }

    fun isAccessibilityEnabled(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expected = ComponentName(context, FocusAccessibilityService::class.java).flattenToString()
        return enabledServices.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun isDeviceAdminActive(context: Context): Boolean {
        val dpm = context.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val comp = ComponentName(context, FocusDeviceAdminReceiver::class.java)
        return dpm.isAdminActive(comp)
    }

    private fun sha256(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray())
        return bytes.joinToString("") { "%02x".format(it) }
    }
}

class FocusDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Toast.makeText(context, "FocusGuard Device Admin Enabled", Toast.LENGTH_SHORT).show()
    }
}

// ============================================================================
// 6. FocusAccessibilityService.kt
// ============================================================================
package com.focusguard.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent

class FocusAccessibilityService : AccessibilityService() {
    private var lastTriggerTime = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkgName = event.packageName?.toString() ?: return
        if (pkgName == packageName) return

        val now = System.currentTimeMillis()
        if (now - lastTriggerTime < 1200L) return

        if (FocusGuardStore.remainingCooldownMillis(this) > 0L && pkgName.contains("settings", ignoreCase = true)) {
            lastTriggerTime = now
            launchBlockScreen(reason = "Cooldown active: Settings access restricted.")
            return
        }

        if (!FocusGuardStore.isProtectionEnabled(this)) return
        val blockedSet = FocusGuardStore.getBlockedPackages(this)
        if (!blockedSet.contains(pkgName)) return

        if (FocusGuardStore.remainingCooldownMillis(this) > 0L) {
            lastTriggerTime = now
            launchBlockScreen(reason = "Cooldown active for restricted app.")
            return
        }

        lastTriggerTime = now
        val intent = Intent(this, BlockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("target_package", pkgName)
            putExtra("mode", "VERIFY_FACE")
        }
        startActivity(intent)
    }

    private fun launchBlockScreen(reason: String) {
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(homeIntent)

        val blockIntent = Intent(this, BlockOverlayActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra("mode", "APP_BLOCKED")
            putExtra("reason", reason)
        }
        startActivity(blockIntent)
    }

    override fun onInterrupt() = Unit
}

// ============================================================================
// 7. BlockOverlayActivity.kt
// ============================================================================
package com.focusguard.app

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Rect
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.annotation.OptIn
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import kotlinx.coroutines.delay
import java.util.concurrent.Executors

data class CapturedFaceResult(
    val bitmap: Bitmap,
    val metrics: FaceMetrics
)

class BlockOverlayActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val initialMode = intent.getStringExtra("mode") ?: "APP_BLOCKED"
        val initialReason = intent.getStringExtra("reason") ?: "Owner face detected. Distraction blocked."

        setContent {
            BlockOverlayScreen(
                initialMode = initialMode,
                initialReason = initialReason,
                onExitToHome = {
                    val home = Intent(Intent.ACTION_MAIN).apply {
                        addCategory(Intent.CATEGORY_HOME)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(home)
                    finish()
                }
            )
        }
    }
}

@Composable
private fun BlockOverlayScreen(
    initialMode: String,
    initialReason: String,
    onExitToHome: () -> Unit
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(initialMode) }
    var statusText by remember { mutableStateOf(initialReason) }
    var remainingMs by remember { mutableLongStateOf(FocusGuardStore.remainingCooldownMillis(context)) }

    BackHandler(enabled = true) { }

    LaunchedEffect(mode) {
        while (mode == "APP_BLOCKED") {
            remainingMs = FocusGuardStore.remainingCooldownMillis(context)
            delay(1000L)
        }
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = CrimsonAlert)) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF220510), DarkBg, Color(0xFF090A0F))
                    )
                )
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            if (mode == "VERIFY_FACE" && FocusGuardStore.isFaceEnrolled(context)) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    FocusGuardLogoBadge(size = 64.dp, borderColor = CyanAccent)
                    Text(
                        text = "SCANNING FACE...",
                        color = CyanAccent,
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "Checking if owner face matches restricted app rule.",
                        color = TextMuted,
                        textAlign = TextAlign.Center
                    )
                    CameraFaceScannerView(
                        modifier = Modifier
                            .size(240.dp)
                            .clip(CircleShape)
                            .border(2.dp, CyanAccent, CircleShape),
                        onFaceCaptured = { result ->
                            if (FocusGuardStore.isOwnerFaceMatch(context, result.bitmap, result.metrics)) {
                                FocusGuardStore.activateCooldown(context)
                                remainingMs = FocusGuardStore.remainingCooldownMillis(context)
                                statusText = "Owner face matched! App access blocked."
                                mode = "APP_BLOCKED"
                            } else {
                                statusText = "Non-owner face detected. Allowing app."
                                onExitToHome()
                            }
                        }
                    )
                }
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    FocusGuardLogoBadge(size = 76.dp, borderColor = CrimsonAlert)

                    Box(
                        modifier = Modifier
                            .size(84.dp)
                            .clip(CircleShape)
                            .background(CrimsonAlert.copy(alpha = 0.18f))
                            .border(2.dp, CrimsonAlert, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Block,
                            contentDescription = "APP BLOCK",
                            tint = CrimsonAlert,
                            modifier = Modifier.size(44.dp)
                        )
                    }

                    Text(
                        text = "APP BLOCK",
                        color = CrimsonAlert,
                        fontSize = 36.sp,
                        fontWeight = FontWeight.Black,
                        letterSpacing = 2.sp
                    )

                    Text(
                        text = statusText,
                        color = Color.White,
                        fontSize = 15.sp,
                        textAlign = TextAlign.Center
                    )

                    val totalSec = (remainingMs / 1000L).coerceAtLeast(0L)
                    val hrs = totalSec / 3600L
                    val mins = (totalSec % 3600L) / 60L
                    val secs = totalSec % 60L

                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardBg),
                        border = BorderStroke(1.dp, CrimsonAlert.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 24.dp, vertical = 14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text("LOCK COOLDOWN", color = TextMuted, fontSize = 12.sp)
                            Text(
                                text = "%02d:%02d:%02d".format(hrs, mins, secs),
                                color = Color.White,
                                fontSize = 26.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Button(
                        onClick = onExitToHome,
                        colors = ButtonDefaults.buttonColors(containerColor = CrimsonAlert),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("RETURN TO HOME", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
fun CameraFaceScannerView(
    modifier: Modifier = Modifier,
    onFaceCaptured: (CapturedFaceResult) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var handled by remember { mutableStateOf(false) }

    val detector = remember {
        val opts = FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .build()
        FaceDetection.getClient(opts)
    }

    DisposableEffect(Unit) {
        onDispose { detector.close() }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            val previewView = PreviewView(ctx)
            val cameraProviderFuture = ProcessCameraProvider.getInstance(ctx)
            val executor = Executors.newSingleThreadExecutor()

            cameraProviderFuture.addListener({
                val provider = cameraProviderFuture.get()
                val preview = Preview.Builder().build().also {
                    it.surfaceProvider = previewView.surfaceProvider
                }
                val analysis = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()

                analysis.setAnalyzer(executor) { imageProxy ->
                    if (handled) {
                        imageProxy.close()
                        return@setAnalyzer
                    }
                    processFaceProxy(imageProxy, detector) { result ->
                        if (result != null && !handled) {
                            handled = true
                            ContextCompat.getMainExecutor(context).execute {
                                onFaceCaptured(result)
                            }
                        }
                    }
                }

                try {
                    provider.unbindAll()
                    provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        preview,
                        analysis
                    )
                } catch (_: Exception) {
                }
            }, ContextCompat.getMainExecutor(ctx))

            previewView
        }
    )
}

@OptIn(ExperimentalGetImage::class)
private fun processFaceProxy(
    imageProxy: ImageProxy,
    detector: com.google.mlkit.vision.face.FaceDetector,
    onResult: (CapturedFaceResult?) -> Unit
) {
    val mediaImage = imageProxy.image ?: run {
        imageProxy.close()
        onResult(null)
        return
    }

    val inputImage = InputImage.fromMediaImage(mediaImage, imageProxy.imageInfo.rotationDegrees)
    detector.process(inputImage)
        .addOnSuccessListener { faces ->
            val face: Face? = faces.firstOrNull()
            if (face != null) {
                val frameBmp = imageProxy.toBitmap()
                val box: Rect = face.boundingBox
                val left = box.left.coerceIn(0, (frameBmp.width - 1).coerceAtLeast(0))
                val top = box.top.coerceIn(0, (frameBmp.height - 1).coerceAtLeast(0))
                val width = box.width().coerceIn(1, (frameBmp.width - left).coerceAtLeast(1))
                val height = box.height().coerceIn(1, (frameBmp.height - top).coerceAtLeast(1))
                val cropped = Bitmap.createBitmap(frameBmp, left, top, width, height)

                val lEye = face.getLandmark(FaceLandmark.LEFT_EYE)?.position
                val rEye = face.getLandmark(FaceLandmark.RIGHT_EYE)?.position
                val nose = face.getLandmark(FaceLandmark.NOSE_BASE)?.position
                val mouth = face.getLandmark(FaceLandmark.MOUTH_BOTTOM)?.position

                val safeW = box.width().coerceAtLeast(1).toFloat()
                val safeH = box.height().coerceAtLeast(1).toFloat()

                val metrics = FaceMetrics(
                    leftEyeRatioX = lEye?.let { ((it.x - box.left) / safeW).coerceIn(0f, 1f) } ?: 0.32f,
                    leftEyeRatioY = lEye?.let { ((it.y - box.top) / safeH).coerceIn(0f, 1f) } ?: 0.38f,
                    rightEyeRatioX = rEye?.let { ((it.x - box.left) / safeW).coerceIn(0f, 1f) } ?: 0.68f,
                    rightEyeRatioY = rEye?.let { ((it.y - box.top) / safeH).coerceIn(0f, 1f) } ?: 0.38f,
                    noseRatioX = nose?.let { ((it.x - box.left) / safeW).coerceIn(0f, 1f) } ?: 0.50f,
                    noseRatioY = nose?.let { ((it.y - box.top) / safeH).coerceIn(0f, 1f) } ?: 0.56f,
                    mouthRatioY = mouth?.let { ((it.y - box.top) / safeH).coerceIn(0f, 1f) } ?: 0.76f,
                    aspectRatio = (safeW / safeH).coerceIn(0.5f, 2.0f)
                )

                onResult(CapturedFaceResult(cropped, metrics))
            } else {
                onResult(null)
            }
        }
        .addOnFailureListener { onResult(null) }
        .addOnCompleteListener { imageProxy.close() }
}

// ============================================================================
// 8. MainActivity.kt
// ============================================================================
package com.focusguard.app

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FocusGuardMainApp()
        }
    }
}

@Composable
private fun FocusGuardMainApp() {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var protection by remember { mutableStateOf(FocusGuardStore.isProtectionEnabled(context)) }
    var blockedSet by remember { mutableStateOf(FocusGuardStore.getBlockedPackages(context)) }
    var faceEnrolled by remember { mutableStateOf(FocusGuardStore.isFaceEnrolled(context)) }
    var cooldownMins by remember { mutableIntStateOf(FocusGuardStore.getCooldownMinutes(context)) }
    var pinConfigured by remember { mutableStateOf(FocusGuardStore.hasPin(context)) }
    var search by remember { mutableStateOf("") }
    var enrollingNow by remember { mutableStateOf(false) }

    var showPinDialog by remember { mutableStateOf(false) }
    var oldPinInput by remember { mutableStateOf("") }
    var pinInput by remember { mutableStateOf("") }
    var pinConfirm by remember { mutableStateOf("") }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            enrollingNow = true
        } else {
            Toast.makeText(context, "Camera permission required for Face Enrollment", Toast.LENGTH_SHORT).show()
        }
    }

    val apps = remember { loadInstalledApps(context) }
    val filteredApps = remember(apps, search) {
        if (search.isBlank()) apps
        else apps.filter {
            it.name.contains(search, ignoreCase = true) ||
                it.packageName.contains(search, ignoreCase = true)
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = CyanAccent,
            background = DarkBg,
            surface = CardBg,
            onBackground = Color.White,
            onSurface = Color.White
        )
    ) {
        Scaffold(
            containerColor = DarkBg,
            bottomBar = {
                NavigationBar(containerColor = CardBg) {
                    NavigationBarItem(
                        selected = tab == 0,
                        onClick = { tab = 0 },
                        icon = { Icon(Icons.Default.Home, contentDescription = null) },
                        label = { Text("Home") }
                    )
                    NavigationBarItem(
                        selected = tab == 1,
                        onClick = { tab = 1 },
                        icon = { Icon(Icons.Default.Apps, contentDescription = null) },
                        label = { Text("Apps") }
                    )
                    NavigationBarItem(
                        selected = tab == 2,
                        onClick = { tab = 2 },
                        icon = { Icon(Icons.Default.Face, contentDescription = null) },
                        label = { Text("Face") }
                    )
                    NavigationBarItem(
                        selected = tab == 3,
                        onClick = { tab = 3 },
                        icon = { Icon(Icons.Default.Security, contentDescription = null) },
                        label = { Text("Strict") }
                    )
                }
            }
        ) { pad ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(pad)
                    .padding(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    FocusGuardLogoBadge(
                        size = 56.dp,
                        borderColor = if (protection) CyanAccent else CrimsonAlert
                    )
                    Column {
                        Text(
                            "FOCUSGUARD AI",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            "Face Match = Instant APP BLOCK",
                            fontSize = 13.sp,
                            color = CyanAccent
                        )
                    }
                }
                Spacer(Modifier.height(14.dp))

                when (tab) {
                    0 -> {
                        Card(
                            colors = CardDefaults.cardColors(containerColor = CardBg),
                            border = BorderStroke(1.dp, if (protection) CyanAccent else CrimsonAlert),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(18.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        if (protection) "PROTECTION ACTIVE" else "PROTECTION PAUSED",
                                        color = if (protection) CyanAccent else CrimsonAlert,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Blocks target app immediately when your face matches.",
                                        color = TextMuted,
                                        fontSize = 12.sp
                                    )
                                }
                                Switch(
                                    checked = protection,
                                    onCheckedChange = {
                                        protection = it
                                        FocusGuardStore.setProtectionEnabled(context, it)
                                    }
                                )
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        StatTile("Target Apps Locked", "${blockedSet.size} apps")
                        Spacer(Modifier.height(10.dp))
                        StatTile("Owner Face Status", if (faceEnrolled) "Enrolled" else "Not Enrolled")
                        Spacer(Modifier.height(10.dp))
                        StatTile("Blocks Triggered", "${FocusGuardStore.getBlockedCount(context)} times")
                    }

                    1 -> {
                        OutlinedTextField(
                            value = search,
                            onValueChange = { search = it },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            placeholder = { Text("Search Instagram, YouTube...") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Spacer(Modifier.height(10.dp))
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(filteredApps, key = { it.packageName }) { app ->
                                val isChecked = blockedSet.contains(app.packageName)
                                Card(
                                    colors = CardDefaults.cardColors(containerColor = CardBg),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp).fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (app.icon != null) {
                                            Image(
                                                bitmap = app.icon.asImageBitmap(),
                                                contentDescription = app.name,
                                                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(8.dp))
                                            )
                                            Spacer(Modifier.width(12.dp))
                                        }
                                        Column(Modifier.weight(1f)) {
                                            Text(app.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(app.packageName, color = TextMuted, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                        Switch(
                                            checked = isChecked,
                                            onCheckedChange = { checked ->
                                                FocusGuardStore.setBlockedPackage(context, app.packageName, checked)
                                                blockedSet = FocusGuardStore.getBlockedPackages(context)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                FocusGuardLogoBadge(
                                    size = 52.dp,
                                    borderColor = if (faceEnrolled) EmeraldSafe else CrimsonAlert
                                )
                                Text(
                                    text = if (faceEnrolled) "Owner Face Enrolled" else "Enroll Your Face",
                                    color = if (faceEnrolled) EmeraldSafe else CrimsonAlert,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                text = "When you open a blocked app, your face is checked. If it matches you, APP BLOCK triggers; if another person's face is seen, it won't block.",
                                color = TextMuted,
                                fontSize = 13.sp
                            )
                            Button(
                                onClick = {
                                    val hasCam = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                                    if (hasCam) enrollingNow = true
                                    else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            ) {
                                Text(if (faceEnrolled) "Re-Enroll Face" else "Start Front Camera Enrollment")
                            }

                            if (enrollingNow) {
                                CameraFaceScannerView(
                                    modifier = Modifier
                                        .size(220.dp)
                                        .clip(CircleShape)
                                        .border(2.dp, CyanAccent, CircleShape),
                                    onFaceCaptured = { result ->
                                        val ok = FocusGuardStore.saveOwnerFace(context, result.bitmap, result.metrics)
                                        faceEnrolled = FocusGuardStore.isFaceEnrolled(context)
                                        enrollingNow = false
                                        Toast.makeText(
                                            context,
                                            if (ok) "Owner face saved!" else "Failed to save face",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }
                        }
                    }

                    3 -> {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text("Cooldown Duration: $cooldownMins minutes", fontWeight = FontWeight.Bold)
                            Slider(
                                value = cooldownMins.toFloat(),
                                onValueChange = { cooldownMins = it.toInt() },
                                onValueChangeFinished = {
                                    FocusGuardStore.setCooldownMinutes(context, cooldownMins)
                                },
                                valueRange = 15f..180f
                            )

                            OutlinedButton(
                                onClick = {
                                    oldPinInput = ""
                                    pinInput = ""
                                    pinConfirm = ""
                                    showPinDialog = true
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Lock, contentDescription = null)
                                Spacer(Modifier.width(8.dp))
                                Text(if (pinConfigured) "Change Security PIN" else "Set Security PIN")
                            }

                            Button(
                                onClick = {
                                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (FocusGuardStore.isAccessibilityEnabled(context))
                                        "Accessibility Service: ENABLED"
                                    else
                                        "Enable Accessibility Service"
                                )
                            }

                            Button(
                                onClick = {
                                    val comp = ComponentName(context, FocusDeviceAdminReceiver::class.java)
                                    val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN).apply {
                                        putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, comp)
                                        putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Prevents easy removal of FocusGuard AI.")
                                    }
                                    context.startActivity(intent)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    if (FocusGuardStore.isDeviceAdminActive(context))
                                        "Device Admin: ACTIVE"
                                    else
                                        "Activate Device Admin"
                                )
                            }
                        }
                    }
                }
            }

            if (showPinDialog) {
                AlertDialog(
                    onDismissRequest = { showPinDialog = false },
                    title = { Text(if (pinConfigured) "Change Security PIN" else "Create Security PIN") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (pinConfigured) {
                                OutlinedTextField(
                                    value = oldPinInput,
                                    onValueChange = { oldPinInput = it },
                                    label = { Text("Current PIN") },
                                    singleLine = true,
                                    visualTransformation = PasswordVisualTransformation()
                                )
                            }
                            OutlinedTextField(
                                value = pinInput,
                                onValueChange = { pinInput = it },
                                label = { Text("New PIN (min 4 chars)") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                            OutlinedTextField(
                                value = pinConfirm,
                                onValueChange = { pinConfirm = it },
                                label = { Text("Confirm New PIN") },
                                singleLine = true,
                                visualTransformation = PasswordVisualTransformation()
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                if (pinConfigured && !FocusGuardStore.verifyPin(context, oldPinInput)) {
                                    Toast.makeText(context, "Current PIN is incorrect", Toast.LENGTH_SHORT).show()
                                } else if (pinInput.length < 4) {
                                    Toast.makeText(context, "PIN must be at least 4 characters", Toast.LENGTH_SHORT).show()
                                } else if (pinInput != pinConfirm) {
                                    Toast.makeText(context, "PINs do not match", Toast.LENGTH_SHORT).show()
                                } else {
                                    FocusGuardStore.setPin(context, pinInput)
                                    pinConfigured = true
                                    showPinDialog = false
                                    Toast.makeText(context, "Security PIN saved", Toast.LENGTH_SHORT).show()
                                }
                            }
                        ) {
                            Text("Save")
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = { showPinDialog = false }) {
                            Text("Cancel")
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String) {
    Card(
        colors = CardDefaults.cardColors(containerColor = CardBg),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(label, color = TextMuted)
            Text(value, fontWeight = FontWeight.Bold, color = Color.White)
        }
    }
}

private fun loadInstalledApps(context: Context): List<AppEntry> {
    val pm = context.packageManager
    val mainIntent = Intent(Intent.ACTION_MAIN).apply {
        addCategory(Intent.CATEGORY_LAUNCHER)
    }
    return pm.queryIntentActivities(mainIntent, 0)
        .map { it.activityInfo.packageName }
        .distinct()
        .filter { it != context.packageName }
        .map { pkg ->
            val label = try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
            val bmp = try {
                val d = pm.getApplicationIcon(pkg)
                val w = if (d.intrinsicWidth > 0) d.intrinsicWidth else 72
                val h = if (d.intrinsicHeight > 0) d.intrinsicHeight else 72
                val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = Canvas(b)
                d.setBounds(0, 0, c.width, c.height)
                d.draw(c)
                b
            } catch (_: Exception) {
                null
            }
            AppEntry(label, pkg, bmp)
        }
        .sortedBy { it.name.lowercase() }
}
