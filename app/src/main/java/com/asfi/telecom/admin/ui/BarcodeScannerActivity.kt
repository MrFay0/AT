package com.asfi.telecom.admin.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.hardware.Camera
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.asfi.telecom.admin.AppFonts
import com.asfi.telecom.admin.AsfiAdminApp
import com.asfi.telecom.admin.util.BarcodeDecoder
import com.asfi.telecom.admin.util.I18n
import java.util.concurrent.Executors
import kotlin.math.abs

/**
 * Full-frame, focus-fixed native camera barcode scanner for Android 4.1.2 (API 16) through API 36.
 * Fixes common camera focus issues:
 * - Never spams autoFocus() on continuous-focus cameras (prevents lens hunting/locking).
 * - Proper tap-to-focus with FocusAreas & MeteringAreas mapped through display orientation.
 * - Aspect-ratio-preserving preview layout (eliminates stretched bar widths).
 * - Macro / Auto focus mode toggle and hardware Zoom buttons for tiny battery/SIM labels.
 * - Scans ANYWHERE inside the full frame (rows + columns + diagonals).
 */
@Suppress("DEPRECATION")
class BarcodeScannerActivity : Activity(), SurfaceHolder.Callback, Camera.PreviewCallback {

    companion object {
        const val EXTRA_SCANNED_CODE = "extra_scanned_code"
        const val EXTRA_TITLE = "extra_title"
        private const val REQ_CAMERA_PERMISSION = 4102
    }

    private lateinit var previewFrame: FrameLayout
    private lateinit var surfaceView: SurfaceView
    private lateinit var overlayView: FullFrameScannerOverlay
    private lateinit var statusTv: TextView
    private lateinit var formatTv: TextView
    private lateinit var torchBtn: TextView
    private lateinit var macroBtn: TextView
    private lateinit var switchCamBtn: TextView
    private lateinit var zoomRow: LinearLayout
    private lateinit var zoomLabelTv: TextView
    private lateinit var permissionBox: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var bottomBar: LinearLayout

    private var camera: Camera? = null
    private var cameraId = 0
    private var useFrontCamera = true
    private var isFrontCamera = false
    private var cameraCount = 0
    private var displayOrientation = 90
    private var surfaceReady = false
    private var torchOn = false
    private var hasTorch = false
    private var hasMacro = false
    private var macroActive = false
    private var continuousSupported = false
    private var maxZoom = 0
    private var currentZoom = 0
    private var isFocusing = false
    private var finishedWithResult = false
    private var focusSupportedAreas = 0
    private var meteringSupportedAreas = 0

    @Volatile
    private var decoding = false
    private var lastCandidate: String? = null
    private var candidateHits = 0
    private var previewWidth = 0
    private var previewHeight = 0

    private val decodeExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lang = "en"

    private val revertContinuousRunnable = Runnable {
        if (!finishedWithResult && !macroActive && continuousSupported) {
            restoreContinuousFocus()
        }
    }

    private val legacyFocusRunnable = object : Runnable {
        override fun run() {
            val cam = camera
            if (cam != null && !finishedWithResult && !continuousSupported && !isFocusing) {
                startSafeAutoFocus(null, null, showIndicator = false)
            }
            if (cam != null && !finishedWithResult && !continuousSupported) {
                mainHandler.postDelayed(this, 3200L)
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lang = (application as? AsfiAdminApp)?.prefs?.lang ?: "en"
        val customTitle = intent?.getStringExtra(EXTRA_TITLE)
            ?: I18n.pick(lang, "Scan Anywhere", "যেকোনো জায়গায় স্ক্যান")

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        previewFrame = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        surfaceView = SurfaceView(this).apply {
            holder.addCallback(this@BarcodeScannerActivity)
            setOnTouchListener { v, ev ->
                if (ev.action == MotionEvent.ACTION_DOWN) {
                    val tx = ev.x
                    val ty = ev.y
                    overlayView.showFocusPoint(tx, ty, locked = false)
                    startSafeAutoFocus(tx / v.width.coerceAtLeast(1), ty / v.height.coerceAtLeast(1), showIndicator = true)
                    true
                } else false
            }
        }
        previewFrame.addView(
            surfaceView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.CENTER)
        )
        root.addView(
            previewFrame,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        overlayView = FullFrameScannerOverlay(this)
        root.addView(
            overlayView,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        )

        // Camera permission denied / unavailable panel
        permissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setCompatBackground(roundedBg(this@BarcodeScannerActivity, Color.parseColor("#E60B1F3A"), UiColors.GOLD, 1, 16))
            visibility = View.GONE
        }
        permissionBox.addView(
            UiKit.text(
                this,
                I18n.pick(lang, "Camera access is required to scan barcodes", "বারকোড স্ক্যান করতে ক্যামেরা অনুমতি দিন"),
                15f, UiColors.WHITE, bold = true, lang = lang
            ).apply { gravity = Gravity.CENTER }
        )
        permissionBox.addSpace(this, 12)
        permissionBox.addView(UiKit.goldBtn(this, I18n.pick(lang, "Allow Camera", "অনুমতি দিন")) {
            requestCameraPermissionIfNeeded()
        })
        permissionBox.addSpace(this, 8)
        permissionBox.addView(
            UiKit.text(
                this,
                I18n.pick(lang, "Or type the SKU manually below.", "অথবা নিচে হাতে SKU লিখুন।"),
                12f, Color.parseColor("#CBD5E1"), lang = lang
            ).apply { gravity = Gravity.CENTER }
        )
        root.addView(
            permissionBox,
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply {
                leftMargin = dp(20); rightMargin = dp(20)
            }
        )

        // Top Bar (Back + Title + Flash + Macro)
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#B8071529"))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val backBtn = TextView(this).apply {
            text = "←"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(UiColors.WHITE)
            setCompatBackground(roundedBg(this@BarcodeScannerActivity, UiColors.NAVY_SURFACE, 0, 0, 12))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(10) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Back", "পিছনে")
            setOnClickListener { finish() }
        }
        topBar.addView(backBtn)

        val titleCol = UiKit.vBox(this)
        titleCol.addView(UiKit.text(this, customTitle, 15.5f, UiColors.WHITE, bold = true, lang = lang, maxLines = 1))
        formatTv = UiKit.text(this, I18n.pick(lang, "Full Frame · Auto Focus", "ফুল ফ্রেম · অটো ফোকাস"), 10.5f, UiColors.GOLD, mono = false, lang = lang)
        titleCol.addView(formatTv)
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        macroBtn = UiKit.safeButton(this, "Macro", UiColors.NAVY_SURFACE, UiColors.WHITE, UiColors.BORDER_STRONG, minHeightDp = 48, sizeSp = 11.5f, radiusDp = 12) {
            toggleMacro()
        }.apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)).apply { leftMargin = dp(6) }
        }
        topBar.addView(macroBtn)

        torchBtn = UiKit.safeButton(this, I18n.pick(lang, "Flash", "ফ্ল্যাশ"), UiColors.GOLD, UiColors.NAVY, minHeightDp = 48, sizeSp = 11.5f, radiusDp = 12) {
            toggleTorch()
        }.apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)).apply { leftMargin = dp(6) }
        }
        topBar.addView(torchBtn)

        cameraCount = try { Camera.getNumberOfCameras() } catch (_: Exception) { 0 }
        switchCamBtn = UiKit.safeButton(this, I18n.pick(lang, "⇄ Back", "⇄ ব্যাক"), UiColors.NAVY_SURFACE, UiColors.GOLD, UiColors.GOLD, minHeightDp = 48, sizeSp = 11.5f, radiusDp = 12) {
            toggleCameraFacing()
        }.apply {
            visibility = if (cameraCount > 1) View.VISIBLE else View.GONE
            contentDescription = I18n.pick(lang, "Switch Camera", "ক্যামেরা পরিবর্তন")
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)).apply { leftMargin = dp(6) }
        }
        topBar.addView(switchCamBtn)

        root.addView(topBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        // Bottom Bar (Zoom pill + Status + Manual SKU fallback)
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#CC071529"))
            setPadding(dp(14), dp(10), dp(14), dp(14))
        }

        // Hardware Zoom Bar (helps focus on tiny barcodes from a comfortable distance)
        zoomRow = UiKit.hBox(this, Gravity.CENTER).apply {
            visibility = View.GONE
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
            }
        }
        zoomRow.addView(UiKit.safeButton(this, "−", UiColors.NAVY_SURFACE, UiColors.WHITE, 0, minHeightDp = 40, sizeSp = 16f, radiusDp = 20) {
            adjustZoom(-maxOf(1, maxZoom / 6))
        })
        zoomLabelTv = UiKit.text(this, "1.0x", 12f, UiColors.GOLD, bold = true, mono = true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(14), 0, dp(14), 0)
        }
        zoomRow.addView(zoomLabelTv)
        zoomRow.addView(UiKit.safeButton(this, "+", UiColors.NAVY_SURFACE, UiColors.WHITE, 0, minHeightDp = 40, sizeSp = 16f, radiusDp = 20) {
            adjustZoom(maxOf(1, maxZoom / 6))
        })
        zoomRow.addHSpace(this, 8)
        zoomRow.addView(UiKit.safeButton(this, "1x", UiColors.NAVY_SURFACE, Color.parseColor("#CBD5E1"), 0, minHeightDp = 40, sizeSp = 11f, radiusDp = 16) {
            setZoomLevel(0)
        })
        zoomRow.addHSpace(this, 6)
        zoomRow.addView(UiKit.safeButton(this, "2x", UiColors.NAVY_SURFACE, Color.parseColor("#CBD5E1"), 0, minHeightDp = 40, sizeSp = 11f, radiusDp = 16) {
            setZoomLevel((maxZoom * 0.45f).toInt())
        })
        bottomBar.addView(zoomRow)

        statusTv = UiKit.text(
            this,
            I18n.pick(lang, "Show barcode anywhere on screen · Tap to focus", "স্ক্রিনের যেকোনো জায়গায় বারকোড ধরুন · ফোকাসে ট্যাপ করুন"),
            12f, UiColors.WHITE, lang = lang
        ).apply { gravity = Gravity.CENTER }
        bottomBar.addView(statusTv)
        bottomBar.addSpace(this, 8)

        val manualRow = UiKit.hBox(this)
        val manualEt = UiKit.input(this, I18n.pick(lang, "Or enter SKU (AT-XXXXXX)...", "বা হাতে SKU লিখুন..."), mono = true).apply {
            setCompatBackground(roundedBg(this@BarcodeScannerActivity, UiColors.WHITE, UiColors.GOLD, 1, 12))
        }
        manualRow.addView(manualEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
        manualRow.addView(UiKit.goldBtn(this, I18n.pick(lang, "Use", "ব্যবহার")) {
            val code = manualEt.text.toString().trim()
            if (code.isNotEmpty()) returnResult(code, "MANUAL")
            else UiKit.toast(this, I18n.pick(lang, "Enter a SKU or barcode first.", "আগে SKU বা বারকোড লিখুন।"))
        })
        bottomBar.addView(manualRow)
        root.addView(bottomBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        if (Build.VERSION.SDK_INT >= 20) {
            root.setOnApplyWindowInsetsListener { _, insets ->
                val top = getTopInset(insets)
                val bottom = getBottomInset(insets)
                topBar.setPadding(dp(10), top + dp(10), dp(10), dp(10))
                bottomBar.setPadding(dp(14), dp(10), dp(14), bottom + dp(14))
                insets
            }
        }
        setContentView(root)
    }

    private fun getTopInset(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
        } else insets.systemWindowInsetTop

    private fun getBottomInset(insets: WindowInsets): Int =
        if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else insets.systemWindowInsetBottom

    override fun onResume() {
        super.onResume()
        if (hasCameraPermission()) {
            permissionBox.visibility = View.GONE
            if (surfaceReady) openCamera()
        } else {
            permissionBox.visibility = View.VISIBLE
            requestCameraPermissionIfNeeded()
        }
    }

    override fun onPause() {
        super.onPause()
        mainHandler.removeCallbacksAndMessages(null)
        releaseCamera()
    }

    override fun onDestroy() {
        super.onDestroy()
        decodeExecutor.shutdownNow()
    }

    private fun hasCameraPermission(): Boolean =
        if (Build.VERSION.SDK_INT >= 23) {
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        } else true

    private fun requestCameraPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 23 && !hasCameraPermission()) {
            requestPermissions(arrayOf(Manifest.permission.CAMERA), REQ_CAMERA_PERMISSION)
        } else if (surfaceReady) {
            permissionBox.visibility = View.GONE
            openCamera()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_CAMERA_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                permissionBox.visibility = View.GONE
                if (surfaceReady) openCamera()
            } else {
                permissionBox.visibility = View.VISIBLE
                statusTv.text = I18n.pick(lang, "Camera denied — enter SKU manually below", "ক্যামেরা অনুমতি নেই — নিচে SKU লিখুন")
            }
        }
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        surfaceReady = true
        if (hasCameraPermission()) openCamera()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (camera != null) {
            try {
                camera?.stopPreview()
                camera?.setPreviewDisplay(holder)
                camera?.setPreviewCallback(this)
                camera?.startPreview()
            } catch (_: Exception) {
            }
        }
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        surfaceReady = false
        releaseCamera()
    }

    private fun openCamera() {
        if (camera != null || !surfaceReady || finishedWithResult) return
        try {
            val preferredFacing = if (useFrontCamera) {
                Camera.CameraInfo.CAMERA_FACING_FRONT
            } else {
                Camera.CameraInfo.CAMERA_FACING_BACK
            }
            cameraId = findCameraId(preferredFacing)
            if (cameraId >= 0) {
                val info = Camera.CameraInfo()
                Camera.getCameraInfo(cameraId, info)
                isFrontCamera = (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT)
            } else {
                isFrontCamera = false
            }
            updateSwitchButtonLabel()

            val cam = if (cameraId >= 0) Camera.open(cameraId) else Camera.open()
            camera = cam

            val params = cam.parameters
            val bestSize = choosePreviewSize(params.supportedPreviewSizes, 1280, 720)
            if (bestSize != null) {
                params.setPreviewSize(bestSize.width, bestSize.height)
                previewWidth = bestSize.width
                previewHeight = bestSize.height
            } else {
                previewWidth = params.previewSize.width
                previewHeight = params.previewSize.height
            }

            // Detect capabilities cleanly
            val focusModes = params.supportedFocusModes ?: emptyList()
            continuousSupported = focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) ||
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO)
            hasMacro = focusModes.contains(Camera.Parameters.FOCUS_MODE_MACRO)
            focusSupportedAreas = params.maxNumFocusAreas
            meteringSupportedAreas = params.maxNumMeteringAreas

            when {
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
                focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_AUTO
                hasMacro ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_MACRO
            }

            // Enable auto scene mode / anti-banding if supported for cleaner barcode edges under shop LEDs
            try {
                if (params.supportedAntibanding?.contains(Camera.Parameters.ANTIBANDING_AUTO) == true) {
                    params.antibanding = Camera.Parameters.ANTIBANDING_AUTO
                }
            } catch (_: Exception) {
            }

            val flashModes = params.supportedFlashModes ?: emptyList()
            hasTorch = flashModes.contains(Camera.Parameters.FLASH_MODE_TORCH)
            torchBtn.visibility = if (hasTorch) View.VISIBLE else View.GONE
            macroBtn.visibility = if (hasMacro) View.VISIBLE else View.GONE

            // Zoom setup
            if (params.isZoomSupported && params.maxZoom > 0) {
                maxZoom = params.maxZoom
                currentZoom = 0
                zoomRow.visibility = View.VISIBLE
                updateZoomLabel(params)
            } else {
                zoomRow.visibility = View.GONE
            }

            try {
                cam.parameters = params
            } catch (_: Exception) {
                // Safe fallback if a legacy Android 4.1.2 driver rejects combined parameters
                val safeParams = cam.parameters
                previewWidth = safeParams.previewSize.width
                previewHeight = safeParams.previewSize.height
            }

            displayOrientation = computeDisplayOrientation(if (cameraId >= 0) cameraId else 0)
            cam.setDisplayOrientation(displayOrientation)
            applyAspectFitSurface()

            cam.setPreviewDisplay(surfaceView.holder)
            cam.setPreviewCallback(this)
            cam.startPreview()

            permissionBox.visibility = View.GONE
            updateFocusBadge()

            // Only run gentle periodic refocus if device lacks continuous autofocus!
            mainHandler.removeCallbacks(legacyFocusRunnable)
            if (!continuousSupported) {
                mainHandler.postDelayed(legacyFocusRunnable, 1200L)
            }
        } catch (_: Exception) {
            releaseCamera()
            permissionBox.visibility = View.VISIBLE
            statusTv.text = I18n.pick(lang, "Camera unavailable — enter SKU manually below", "ক্যামেরা পাওয়া যায়নি — নিচে SKU লিখুন")
        }
    }

    /**
     * Sizes the SurfaceView to preserve exact preview aspect ratio so 1D barcodes never stretch!
     */
    private fun applyAspectFitSurface() {
        previewFrame.post {
            val containerW = previewFrame.width
            val containerH = previewFrame.height
            if (containerW <= 0 || containerH <= 0 || previewWidth <= 0 || previewHeight <= 0) return@post
            val rotated = (displayOrientation == 90 || displayOrientation == 270)
            val srcW = if (rotated) previewHeight.toFloat() else previewWidth.toFloat()
            val srcH = if (rotated) previewWidth.toFloat() else previewHeight.toFloat()
            val scale = maxOf(containerW / srcW, containerH / srcH)
            val targetW = (srcW * scale).toInt()
            val targetH = (srcH * scale).toInt()
            surfaceView.layoutParams = FrameLayout.LayoutParams(targetW, targetH, Gravity.CENTER)
        }
    }

    private fun updateFocusBadge() {
        val side = if (isFrontCamera) I18n.pick(lang, "Front", "ফ্রন্ট") else I18n.pick(lang, "Back", "ব্যাক")
        formatTv.text = when {
            macroActive -> I18n.pick(lang, "$side · Macro Close-Up", "$side · ম্যাক্রো ফোকাস")
            continuousSupported -> I18n.pick(lang, "$side · Continuous Focus", "$side · কন্টিনিউয়াস ফোকাস")
            else -> I18n.pick(lang, "$side · Tap to Focus", "$side · ট্যাপ করে ফোকাস")
        }
    }

    private fun updateSwitchButtonLabel() {
        if (!::switchCamBtn.isInitialized) return
        switchCamBtn.text = if (isFrontCamera) {
            I18n.pick(lang, "⇄ Back", "⇄ ব্যাক")
        } else {
            I18n.pick(lang, "⇄ Front", "⇄ ফ্রন্ট")
        }
    }

    private fun toggleCameraFacing() {
        if (cameraCount < 2 || finishedWithResult) return
        useFrontCamera = !isFrontCamera
        macroActive = false
        macroBtn.setCompatBackground(roundedBg(this, UiColors.NAVY_SURFACE, UiColors.BORDER_STRONG, 1, 12))
        torchOn = false
        torchBtn.text = I18n.pick(lang, "Flash", "ফ্ল্যাশ")
        torchBtn.setCompatBackground(roundedBg(this, UiColors.GOLD, 0, 0, 12))
        torchBtn.setTextColor(UiColors.NAVY)
        mainHandler.removeCallbacks(legacyFocusRunnable)
        mainHandler.removeCallbacks(revertContinuousRunnable)
        releaseCamera()
        openCamera()
    }

    private fun startSafeAutoFocus(normX: Float?, normY: Float?, showIndicator: Boolean) {
        val cam = camera ?: return
        if (isFocusing || finishedWithResult) return
        val params = try { cam.parameters } catch (_: Exception) { return }
        val focusModes = params.supportedFocusModes ?: emptyList()
        val canManualFocus = focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO) ||
            focusModes.contains(Camera.Parameters.FOCUS_MODE_MACRO)
        if (!canManualFocus) return

        isFocusing = true
        mainHandler.removeCallbacks(revertContinuousRunnable)

        try {
            cam.cancelAutoFocus()

            // Switch temporarily to AUTO (or keep MACRO) for explicit tap-to-focus
            if (macroActive && hasMacro) {
                params.focusMode = Camera.Parameters.FOCUS_MODE_MACRO
            } else if (focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO)) {
                params.focusMode = Camera.Parameters.FOCUS_MODE_AUTO
            }

            if (normX != null && normY != null && (focusSupportedAreas > 0 || meteringSupportedAreas > 0)) {
                val rect = mapTapToCameraRect(normX, normY)
                if (focusSupportedAreas > 0) {
                    params.focusAreas = listOf(Camera.Area(rect, 1000))
                }
                if (meteringSupportedAreas > 0) {
                    params.meteringAreas = listOf(Camera.Area(rect, 900))
                }
            }
            try {
                cam.parameters = params
            } catch (_: Exception) {
            }

            cam.autoFocus { success, _ ->
                isFocusing = false
                if (showIndicator) {
                    overlayView.updateFocusLocked(success)
                }
                if (!macroActive && continuousSupported) {
                    mainHandler.postDelayed(revertContinuousRunnable, 3200L)
                }
            }
        } catch (_: Exception) {
            isFocusing = false
        }
    }

    private fun restoreContinuousFocus() {
        val cam = camera ?: return
        try {
            val params = cam.parameters
            val focusModes = params.supportedFocusModes ?: emptyList()
            when {
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
            }
            if (focusSupportedAreas > 0) params.focusAreas = null
            if (meteringSupportedAreas > 0) params.meteringAreas = null
            cam.parameters = params
            cam.cancelAutoFocus()
        } catch (_: Exception) {
        }
    }

    private fun mapTapToCameraRect(nx: Float, ny: Float): Rect {
        val rawX = nx.coerceIn(0f, 1f)
        val clampedX = if (isFrontCamera) 1f - rawX else rawX
        val clampedY = ny.coerceIn(0f, 1f)
        // Rotate normalized screen coordinates into camera sensor [-1000..1000] space
        val (sx, sy) = when (displayOrientation) {
            90 -> clampedY to (1f - clampedX)
            180 -> (1f - clampedX) to (1f - clampedY)
            270 -> (1f - clampedY) to clampedX
            else -> clampedX to clampedY
        }
        val cx = (sx * 2000f - 1000f).toInt()
        val cy = (sy * 2000f - 1000f).toInt()
        val half = 180
        return Rect(
            (cx - half).coerceIn(-1000, 1000),
            (cy - half).coerceIn(-1000, 1000),
            (cx + half).coerceIn(-1000, 1000),
            (cy + half).coerceIn(-1000, 1000)
        )
    }

    private fun toggleMacro() {
        if (!hasMacro) return
        macroActive = !macroActive
        macroBtn.setCompatBackground(roundedBg(this, if (macroActive) UiColors.EMERALD else UiColors.NAVY_SURFACE, 0, 0, 12))
        macroBtn.setTextColor(UiColors.WHITE)
        updateFocusBadge()
        if (macroActive) {
            startSafeAutoFocus(0.5f, 0.5f, showIndicator = true)
        } else {
            restoreContinuousFocus()
        }
    }

    private fun adjustZoom(delta: Int) {
        setZoomLevel((currentZoom + delta).coerceIn(0, maxZoom))
    }

    private fun setZoomLevel(level: Int) {
        val cam = camera ?: return
        if (maxZoom <= 0) return
        try {
            val clamped = level.coerceIn(0, maxZoom)
            val params = cam.parameters
            params.zoom = clamped
            cam.parameters = params
            currentZoom = clamped
            updateZoomLabel(params)
        } catch (_: Exception) {
        }
    }

    private fun updateZoomLabel(params: Camera.Parameters) {
        val ratios = params.zoomRatios
        val mult = if (!ratios.isNullOrEmpty() && currentZoom < ratios.size) {
            ratios[currentZoom] / 100f
        } else 1f
        zoomLabelTv.text = String.format(java.util.Locale.US, "%.1fx", mult)
    }

    private fun toggleTorch() {
        val cam = camera ?: return
        if (!hasTorch) return
        try {
            val params = cam.parameters
            torchOn = !torchOn
            params.flashMode = if (torchOn) Camera.Parameters.FLASH_MODE_TORCH else Camera.Parameters.FLASH_MODE_OFF
            cam.parameters = params
            torchBtn.text = if (torchOn) I18n.pick(lang, "On", "চালু") else I18n.pick(lang, "Flash", "ফ্ল্যাশ")
            torchBtn.setCompatBackground(roundedBg(this, if (torchOn) UiColors.EMERALD else UiColors.GOLD, 0, 0, 12))
            torchBtn.setTextColor(if (torchOn) UiColors.WHITE else UiColors.NAVY)
        } catch (_: Exception) {
        }
    }

    private fun releaseCamera() {
        val cam = camera ?: return
        camera = null
        isFocusing = false
        try {
            cam.setPreviewCallback(null)
            cam.cancelAutoFocus()
            cam.stopPreview()
        } catch (_: Exception) {
        }
        try {
            cam.release()
        } catch (_: Exception) {
        }
        torchOn = false
    }

    private fun findCameraId(preferredFacing: Int): Int {
        val info = Camera.CameraInfo()
        val count = try { Camera.getNumberOfCameras() } catch (_: Exception) { 0 }
        for (i in 0 until count) {
            Camera.getCameraInfo(i, info)
            if (info.facing == preferredFacing) return i
        }
        return if (count > 0) 0 else -1
    }

    private fun choosePreviewSize(sizes: List<Camera.Size>?, targetW: Int, targetH: Int): Camera.Size? {
        if (sizes.isNullOrEmpty()) return null
        var best: Camera.Size? = null
        var bestScore = Int.MAX_VALUE
        for (s in sizes) {
            if (s.width < 640 || s.height < 480 || s.width > 1920) continue
            val score = abs(s.width - targetW) + abs(s.height - targetH)
            if (score < bestScore) {
                bestScore = score
                best = s
            }
        }
        return best ?: sizes.firstOrNull()
    }

    private fun computeDisplayOrientation(camId: Int): Int {
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(camId, info)
        val rotation = if (Build.VERSION.SDK_INT >= 17) {
            (getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        } else Surface.ROTATION_0
        val degrees = when (rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
        return if (info.facing == Camera.CameraInfo.CAMERA_FACING_FRONT) {
            (360 - (info.orientation + degrees) % 360) % 360
        } else {
            (info.orientation - degrees + 360) % 360
        }
    }

    override fun onPreviewFrame(data: ByteArray?, cam: Camera?) {
        if (data == null || finishedWithResult || decoding) return
        val w = previewWidth
        val h = previewHeight
        if (w <= 0 || h <= 0 || data.size < w * h) return

        decoding = true
        val ySize = w * h
        val yCopy = ByteArray(ySize)
        System.arraycopy(data, 0, yCopy, 0, ySize)

        decodeExecutor.execute {
            try {
                val hit = BarcodeDecoder.decodeNv21(yCopy, w, h)
                if (hit != null) {
                    mainHandler.post { onBarcodeHit(hit) }
                }
            } catch (_: Exception) {
            } finally {
                decoding = false
            }
        }
    }

    private fun onBarcodeHit(hit: BarcodeDecoder.ScanResult) {
        if (finishedWithResult) return
        // Instant lock-on if verified across >=2 scanlines in the same frame, or 2 consecutive frames
        if (hit.hits >= 2) {
            finishSuccess(hit.code, hit.format)
            return
        }
        if (hit.code == lastCandidate) {
            candidateHits++
        } else {
            lastCandidate = hit.code
            candidateHits = 1
            statusTv.text = I18n.pick(lang, "Checking: ${hit.code} (${hit.format})...", "যাচাই হচ্ছে: ${hit.code}...")
        }
        if (candidateHits >= 2) {
            finishSuccess(hit.code, hit.format)
        }
    }

    private fun finishSuccess(code: String, format: String) {
        if (finishedWithResult) return
        overlayView.flashSuccess()
        statusTv.text = "✓ $code ($format)"
        statusTv.setTextColor(Color.parseColor("#6EE7B7"))
        try {
            val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 80)
            tg.startTone(ToneGenerator.TONE_PROP_BEEP, 110)
            mainHandler.postDelayed({ tg.release() }, 240L)
        } catch (_: Exception) {
        }
        mainHandler.postDelayed({ returnResult(code, format) }, 140L)
    }

    private fun returnResult(code: String, format: String) {
        if (finishedWithResult) return
        finishedWithResult = true
        mainHandler.removeCallbacksAndMessages(null)
        releaseCamera()
        val data = Intent().putExtra(EXTRA_SCANNED_CODE, code.trim()).putExtra("extra_format", format)
        setResult(RESULT_OK, data)
        finish()
    }

    /**
     * Subtle full-frame corner brackets + animated tap-to-focus ring + green success flash.
     * No restrictive dark tunnel box, signaling the user can scan ANYWHERE on screen!
     */
    private class FullFrameScannerOverlay(context: Context) : View(context) {
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = UiColors.GOLD
            style = Paint.Style.STROKE
            strokeWidth = context.dp(3).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val focusPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = UiColors.GOLD
            style = Paint.Style.STROKE
            strokeWidth = context.dp(2).toFloat()
        }
        private val sweepPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#55EAB308")
            style = Paint.Style.STROKE
            strokeWidth = context.dp(2).toFloat()
        }
        private val successPaint = Paint().apply {
            color = Color.parseColor("#4410B981")
            style = Paint.Style.FILL
        }

        private var focusX = -1f
        private var focusY = -1f
        private var focusUntilMs = 0L
        private var focusLocked = false
        private var successFlashUntilMs = 0L
        private var sweep = 0.2f
        private var sweepDir = 1f

        fun showFocusPoint(x: Float, y: Float, locked: Boolean) {
            focusX = x
            focusY = y
            focusLocked = locked
            focusUntilMs = System.currentTimeMillis() + 1800L
            invalidate()
        }

        fun updateFocusLocked(success: Boolean) {
            focusLocked = success
            focusPaint.color = if (success) UiColors.EMERALD else UiColors.ORANGE
            focusUntilMs = System.currentTimeMillis() + 900L
            invalidate()
        }

        fun flashSuccess() {
            successFlashUntilMs = System.currentTimeMillis() + 260L
            cornerPaint.color = UiColors.EMERALD
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val now = System.currentTimeMillis()
            if (now < successFlashUntilMs) {
                canvas.drawRect(0f, 0f, w, h, successPaint)
            }

            // Full-frame corner brackets (wide open area so user scans anywhere)
            val padX = context.dp(22).toFloat()
            val padTop = context.dp(96).toFloat()
            val padBot = context.dp(146).toFloat()
            val len = context.dp(28).toFloat()
            val right = w - padX
            val bottom = h - padBot

            if (bottom > padTop + len * 2) {
                canvas.drawLine(padX, padTop, padX + len, padTop, cornerPaint)
                canvas.drawLine(padX, padTop, padX, padTop + len, cornerPaint)
                canvas.drawLine(right - len, padTop, right, padTop, cornerPaint)
                canvas.drawLine(right, padTop, right, padTop + len, cornerPaint)
                canvas.drawLine(padX, bottom - len, padX, bottom, cornerPaint)
                canvas.drawLine(padX, bottom, padX + len, bottom, cornerPaint)
                canvas.drawLine(right, bottom - len, right, bottom, cornerPaint)
                canvas.drawLine(right - len, bottom, right, bottom, cornerPaint)

                // Subtle gentle full-frame sweep indicator
                val sy = padTop + (bottom - padTop) * sweep
                canvas.drawLine(padX + context.dp(18), sy, right - context.dp(18), sy, sweepPaint)
                sweep += 0.012f * sweepDir
                if (sweep >= 0.94f) { sweep = 0.94f; sweepDir = -1f }
                else if (sweep <= 0.06f) { sweep = 0.06f; sweepDir = 1f }
            }

            // Tap-to-focus ring
            if (focusX >= 0f && now < focusUntilMs) {
                focusPaint.color = if (focusLocked) UiColors.EMERALD else UiColors.GOLD
                val r = context.dp(28).toFloat()
                canvas.drawCircle(focusX, focusY, r, focusPaint)
                canvas.drawCircle(focusX, focusY, context.dp(4).toFloat(), focusPaint)
            }

            postInvalidateDelayed(36L)
        }
    }
}
