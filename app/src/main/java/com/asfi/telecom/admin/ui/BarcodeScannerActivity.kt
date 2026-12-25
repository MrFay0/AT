package com.asfi.telecom.admin.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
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
 * Full-screen live camera barcode scanner built with android.hardware.Camera so it runs
 * natively on Android 4.1.2 (API 16) through modern Android (API 36) with zero extra SDKs.
 * Supports Code 128 (Asfi Telecom AT-XXXXXX stickers), EAN-13, and Code 39.
 */
@Suppress("DEPRECATION")
class BarcodeScannerActivity : Activity(), SurfaceHolder.Callback, Camera.PreviewCallback {

    companion object {
        const val EXTRA_SCANNED_CODE = "extra_scanned_code"
        const val EXTRA_TITLE = "extra_title"
        private const val REQ_CAMERA_PERMISSION = 4102
    }

    private lateinit var surfaceView: SurfaceView
    private lateinit var overlayView: ScannerOverlayView
    private lateinit var statusTv: TextView
    private lateinit var torchBtn: TextView
    private lateinit var permissionBox: LinearLayout
    private lateinit var topBar: LinearLayout
    private lateinit var bottomBar: LinearLayout

    private var camera: Camera? = null
    private var surfaceReady = false
    private var torchOn = false
    private var hasTorch = false
    private var finishedWithResult = false

    @Volatile
    private var decoding = false
    private var lastCandidate: String? = null
    private var candidateHits = 0
    private var previewWidth = 0
    private var previewHeight = 0

    private val decodeExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private var lang = "en"

    private val autoFocusRunnable = object : Runnable {
        override fun run() {
            triggerAutoFocus()
            if (camera != null && !finishedWithResult) {
                mainHandler.postDelayed(this, 2400L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lang = (application as? AsfiAdminApp)?.prefs?.lang ?: "en"
        val customTitle = intent?.getStringExtra(EXTRA_TITLE)
            ?: I18n.pick(lang, "Scan Barcode", "বারকোড স্ক্যান")

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        // Camera preview surface
        surfaceView = SurfaceView(this).apply {
            holder.addCallback(this@BarcodeScannerActivity)
            if (Build.VERSION.SDK_INT < 11) {
                holder.setType(SurfaceHolder.SURFACE_TYPE_PUSH_BUFFERS)
            }
            setOnClickListener { triggerAutoFocus() }
        }
        root.addView(surfaceView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Navy/Gold viewfinder reticle overlay
        overlayView = ScannerOverlayView(this)
        root.addView(overlayView, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))

        // Camera permission denied / unavailable panel
        permissionBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(28), dp(24), dp(28), dp(24))
            setBackgroundColor(Color.parseColor("#E60B1F3A"))
            visibility = View.GONE
        }
        permissionBox.addView(
            UiKit.text(
                this,
                I18n.pick(lang, "Camera access is needed to scan barcodes", "বারকোড স্ক্যান করতে ক্যামেরার অনুমতি প্রয়োজন"),
                15f, UiColors.WHITE, bold = true, lang = lang
            ).apply { gravity = Gravity.CENTER }
        )
        permissionBox.addSpace(this, 12)
        permissionBox.addView(UiKit.goldBtn(this, I18n.pick(lang, "Grant Camera Permission", "ক্যামেরা অনুমতি দিন")) {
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
            FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER)
        )

        // Top Bar (Back + Title + Torch)
        topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#CC0B1F3A"))
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        val backBtn = TextView(this).apply {
            text = "←"
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 20f)
            setTextColor(UiColors.WHITE)
            setCompatBackground(roundedBg(this@BarcodeScannerActivity, UiColors.NAVY_SURFACE, 0, 0, 8))
            layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)).apply { rightMargin = dp(10) }
            isClickable = true
            contentDescription = I18n.pick(lang, "Back", "পিছনে")
            setOnClickListener { finish() }
        }
        topBar.addView(backBtn)

        val titleCol = UiKit.vBox(this)
        titleCol.addView(UiKit.text(this, customTitle, 16f, UiColors.WHITE, bold = true, lang = lang))
        titleCol.addView(UiKit.text(this, "Code 128 · EAN-13 · Code 39", 11f, UiColors.GOLD, mono = true))
        topBar.addView(titleCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

        torchBtn = TextView(this).apply {
            text = I18n.pick(lang, "Flash", "ফ্ল্যাশ")
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(UiColors.NAVY)
            typeface = AppFonts.display
            paint.isFakeBoldText = true
            setCompatBackground(roundedBg(this@BarcodeScannerActivity, UiColors.GOLD, 0, 0, 8))
            layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, dp(48)).apply { leftMargin = dp(8) }
            setPadding(dp(14), 0, dp(14), 0)
            isClickable = true
            visibility = View.GONE
            setOnClickListener { toggleTorch() }
        }
        topBar.addView(torchBtn)
        root.addView(topBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP))

        // Bottom Bar (Live status + Manual SKU fallback)
        bottomBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#E60B1F3A"))
            setPadding(dp(14), dp(12), dp(14), dp(14))
        }
        statusTv = UiKit.text(
            this,
            I18n.pick(lang, "Align barcode inside the box · Tap screen to focus", "বক্সের ভেতরে বারকোড রাখুন · ফোকাস করতে ট্যাপ করুন"),
            12f, UiColors.GOLD, lang = lang
        ).apply { gravity = Gravity.CENTER }
        bottomBar.addView(statusTv)
        bottomBar.addSpace(this, 8)

        val manualRow = UiKit.hBox(this)
        val manualEt = UiKit.input(this, I18n.pick(lang, "Or enter SKU (AT-XXXXXX)...", "বা SKU লিখুন..."), mono = true).apply {
            setBackgroundColor(UiColors.WHITE)
            setCompatBackground(roundedBg(this@BarcodeScannerActivity, UiColors.WHITE, UiColors.GOLD, 1, 8))
        }
        manualRow.addView(manualEt, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { rightMargin = dp(8) })
        manualRow.addView(UiKit.goldBtn(this, I18n.pick(lang, "Use", "ব্যবহার")) {
            val code = manualEt.text.toString().trim()
            if (code.isNotEmpty()) {
                returnResult(code)
            } else {
                UiKit.toast(this, I18n.pick(lang, "Enter a SKU or barcode first.", "আগে SKU বা বারকোড লিখুন।"))
            }
        })
        bottomBar.addView(manualRow)
        root.addView(bottomBar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        // Handle edge-to-edge insets safely on Android 5.0+ while preserving Android 4.1.2 compatibility
        if (Build.VERSION.SDK_INT >= 20) {
            root.setOnApplyWindowInsetsListener { _, insets ->
                val top = getTopInset(insets)
                val bottom = getBottomInset(insets)
                topBar.setPadding(dp(10), top + dp(10), dp(10), dp(10))
                bottomBar.setPadding(dp(14), dp(12), dp(14), bottom + dp(14))
                insets
            }
        }

        setContentView(root)
    }

    private fun getTopInset(insets: WindowInsets): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.statusBars() or WindowInsets.Type.displayCutout()).top
        } else {
            insets.systemWindowInsetTop
        }
    }

    private fun getBottomInset(insets: WindowInsets): Int {
        return if (Build.VERSION.SDK_INT >= 30) {
            insets.getInsets(WindowInsets.Type.navigationBars()).bottom
        } else {
            insets.systemWindowInsetBottom
        }
    }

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
        mainHandler.removeCallbacks(autoFocusRunnable)
        releaseCamera()
    }

    override fun onDestroy() {
        super.onDestroy()
        decodeExecutor.shutdownNow()
    }

    private fun hasCameraPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= 23) {
            checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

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
        if (hasCameraPermission()) {
            openCamera()
        }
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
            val camId = findBackCameraId()
            val cam = if (camId >= 0) Camera.open(camId) else Camera.open()
            camera = cam

            val params = cam.parameters
            val bestSize = choosePreviewSize(params.supportedPreviewSizes, 1280, 720)
            if (bestSize != null) {
                params.setPreviewSize(bestSize.width, bestSize.height)
                previewWidth = bestSize.width
                previewHeight = bestSize.height
            }

            // Pick best focus mode supported on this device (including older Android 4.1.2 phones)
            val focusModes = params.supportedFocusModes ?: emptyList()
            when {
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE
                focusModes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
                focusModes.contains(Camera.Parameters.FOCUS_MODE_AUTO) ->
                    params.focusMode = Camera.Parameters.FOCUS_MODE_AUTO
            }

            // Detect flash/torch availability
            val flashModes = params.supportedFlashModes ?: emptyList()
            hasTorch = flashModes.contains(Camera.Parameters.FLASH_MODE_TORCH)
            torchBtn.visibility = if (hasTorch) View.VISIBLE else View.GONE

            try {
                cam.parameters = params
            } catch (_: Exception) {
                // Some legacy Jelly Bean ROMs reject combined params; fall back to defaults safely
                val fallback = cam.parameters
                previewWidth = fallback.previewSize.width
                previewHeight = fallback.previewSize.height
            }

            cam.setDisplayOrientation(computeDisplayOrientation(if (camId >= 0) camId else 0))
            cam.setPreviewDisplay(surfaceView.holder)
            cam.setPreviewCallback(this)
            cam.startPreview()

            permissionBox.visibility = View.GONE
            statusTv.text = I18n.pick(lang, "Align barcode inside the box · Tap screen to focus", "বক্সের ভেতরে বারকোড রাখুন · ফোকাস করতে ট্যাপ করুন")
            mainHandler.removeCallbacks(autoFocusRunnable)
            mainHandler.postDelayed(autoFocusRunnable, 1200L)
        } catch (e: Exception) {
            releaseCamera()
            permissionBox.visibility = View.VISIBLE
            statusTv.text = I18n.pick(lang, "Camera unavailable — enter SKU manually below", "ক্যামেরা পাওয়া যায়নি — নিচে SKU লিখুন")
        }
    }

    private fun releaseCamera() {
        val cam = camera ?: return
        camera = null
        try {
            cam.setPreviewCallback(null)
            cam.stopPreview()
        } catch (_: Exception) {
        }
        try {
            cam.release()
        } catch (_: Exception) {
        }
        torchOn = false
    }

    private fun findBackCameraId(): Int {
        val info = Camera.CameraInfo()
        val count = Camera.getNumberOfCameras()
        for (i in 0 until count) {
            Camera.getCameraInfo(i, info)
            if (info.facing == Camera.CameraInfo.CAMERA_FACING_BACK) return i
        }
        return if (count > 0) 0 else -1
    }

    private fun choosePreviewSize(sizes: List<Camera.Size>?, targetW: Int, targetH: Int): Camera.Size? {
        if (sizes.isNullOrEmpty()) return null
        var best: Camera.Size? = null
        var bestScore = Int.MAX_VALUE
        for (s in sizes) {
            // Keep preview between 480p and 1280p for crisp bar resolution + low RAM on Android 4.1.2
            if (s.width < 480 || s.height < 320 || s.width > 1600) continue
            val score = abs(s.width - targetW) + abs(s.height - targetH)
            if (score < bestScore) {
                bestScore = score
                best = s
            }
        }
        return best ?: sizes.firstOrNull()
    }

    private fun computeDisplayOrientation(cameraId: Int): Int {
        val info = Camera.CameraInfo()
        Camera.getCameraInfo(cameraId, info)
        val rotation = if (Build.VERSION.SDK_INT >= 17) {
            (getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)
                ?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        } else {
            Surface.ROTATION_0
        }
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

    private fun triggerAutoFocus() {
        val cam = camera ?: return
        try {
            val mode = cam.parameters.focusMode
            if (mode == Camera.Parameters.FOCUS_MODE_AUTO ||
                mode == Camera.Parameters.FOCUS_MODE_MACRO ||
                mode == Camera.Parameters.FOCUS_MODE_CONTINUOUS_PICTURE ||
                mode == Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO
            ) {
                cam.autoFocus { _, _ -> }
            }
        } catch (_: Exception) {
        }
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
            torchBtn.setCompatBackground(roundedBg(this, if (torchOn) UiColors.EMERALD else UiColors.GOLD, 0, 0, 8))
            torchBtn.setTextColor(if (torchOn) UiColors.WHITE else UiColors.NAVY)
        } catch (_: Exception) {
        }
    }

    override fun onPreviewFrame(data: ByteArray?, cam: Camera?) {
        if (data == null || finishedWithResult || decoding) return
        val w = previewWidth
        val h = previewHeight
        if (w <= 0 || h <= 0 || data.size < w * h) return

        // Copy only the luminance (Y) plane quickly to avoid holding the camera buffer
        decoding = true
        val ySize = w * h
        val yCopy = ByteArray(ySize)
        System.arraycopy(data, 0, yCopy, 0, ySize)

        decodeExecutor.execute {
            try {
                val decoded = BarcodeDecoder.decodeNv21(yCopy, w, h)
                if (!decoded.isNullOrBlank()) {
                    mainHandler.post { onBarcodeCandidate(decoded) }
                }
            } catch (_: Exception) {
            } finally {
                decoding = false
            }
        }
    }

    private fun onBarcodeCandidate(code: String) {
        if (finishedWithResult) return
        // Require 2 matching hits to eliminate stray misreads on busy shelves
        if (code == lastCandidate) {
            candidateHits++
        } else {
            lastCandidate = code
            candidateHits = 1
            statusTv.text = I18n.pick(lang, "Reading: $code...", "পড়া হচ্ছে: $code...")
        }
        if (candidateHits >= 2) {
            try {
                val tg = ToneGenerator(AudioManager.STREAM_NOTIFICATION, 75)
                tg.startTone(ToneGenerator.TONE_PROP_BEEP, 120)
                mainHandler.postDelayed({ tg.release() }, 250L)
            } catch (_: Exception) {
            }
            returnResult(code)
        }
    }

    private fun returnResult(code: String) {
        if (finishedWithResult) return
        finishedWithResult = true
        mainHandler.removeCallbacks(autoFocusRunnable)
        releaseCamera()
        val data = Intent().putExtra(EXTRA_SCANNED_CODE, code.trim())
        setResult(RESULT_OK, data)
        finish()
    }

    /**
     * Lightweight Canvas viewfinder mask with Navy dim, Gold corner brackets, and animated scan line.
     */
    private class ScannerOverlayView(context: Context) : View(context) {
        private val dimPaint = Paint().apply {
            color = Color.parseColor("#88000000")
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#66FFFFFF")
            style = Paint.Style.STROKE
            strokeWidth = context.dp(1).toFloat()
        }
        private val cornerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = UiColors.GOLD
            style = Paint.Style.STROKE
            strokeWidth = context.dp(4).toFloat()
            strokeCap = Paint.Cap.ROUND
        }
        private val laserPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFEAB308")
            style = Paint.Style.STROKE
            strokeWidth = context.dp(2).toFloat()
        }
        private val frame = RectF()
        private var laserProgress = 0f
        private var laserDir = 1f

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val boxW = (w * 0.78f).coerceAtMost(context.dp(340).toFloat())
            val boxH = (boxW * 0.56f).coerceAtMost(h * 0.42f)
            val left = (w - boxW) / 2f
            val top = (h - boxH) / 2f
            val right = left + boxW
            val bottom = top + boxH
            frame.set(left, top, right, bottom)

            // Outer dim mask
            canvas.drawRect(0f, 0f, w, top, dimPaint)
            canvas.drawRect(0f, bottom, w, h, dimPaint)
            canvas.drawRect(0f, top, left, bottom, dimPaint)
            canvas.drawRect(right, top, w, bottom, dimPaint)

            // Thin reticle outline
            canvas.drawRect(frame, borderPaint)

            // Crisp gold corners
            val len = context.dp(26).toFloat()
            canvas.drawLine(left, top, left + len, top, cornerPaint)
            canvas.drawLine(left, top, left, top + len, cornerPaint)
            canvas.drawLine(right - len, top, right, top, cornerPaint)
            canvas.drawLine(right, top, right, top + len, cornerPaint)
            canvas.drawLine(left, bottom - len, left, bottom, cornerPaint)
            canvas.drawLine(left, bottom, left + len, bottom, cornerPaint)
            canvas.drawLine(right, bottom - len, right, bottom, cornerPaint)
            canvas.drawLine(right - len, bottom, right, bottom, cornerPaint)

            // Animated horizontal scan laser line
            val ly = top + context.dp(10) + (boxH - context.dp(20)) * laserProgress
            canvas.drawLine(left + context.dp(12), ly, right - context.dp(12), ly, laserPaint)

            laserProgress += 0.025f * laserDir
            if (laserProgress >= 1f) {
                laserProgress = 1f
                laserDir = -1f
            } else if (laserProgress <= 0f) {
                laserProgress = 0f
                laserDir = 1f
            }
            postInvalidateDelayed(32L)
        }
    }
}
