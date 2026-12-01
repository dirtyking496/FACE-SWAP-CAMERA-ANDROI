package com.faceswap.camera

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.RectF
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.face.Face
import com.google.mlkit.vision.face.FaceDetection
import com.google.mlkit.vision.face.FaceDetectorOptions
import com.google.mlkit.vision.face.FaceLandmark
import java.util.concurrent.Executors
import kotlin.math.max

class MainActivity : AppCompatActivity() {
    private lateinit var preview: PreviewView
    private lateinit var overlay: FaceOverlay
    private val executor = Executors.newSingleThreadExecutor()
    private val detector by lazy {
        FaceDetection.getClient(FaceDetectorOptions.Builder()
            .setPerformanceMode(FaceDetectorOptions.PERFORMANCE_MODE_FAST)
            .setContourMode(FaceDetectorOptions.CONTOUR_MODE_ALL)
            .setLandmarkMode(FaceDetectorOptions.LANDMARK_MODE_ALL)
            .setClassificationMode(FaceDetectorOptions.CLASSIFICATION_MODE_ALL)
            .enableTracking().build())
    }
    private val pickPhoto = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri?.let { contentResolver.openInputStream(it)?.use { stream ->
            overlay.faceBitmap = BitmapFactory.decodeStream(stream)
            overlay.invalidate()
        } }
    }
    private val requestCamera = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) startCamera()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        preview = PreviewView(this).apply { scaleType = PreviewView.ScaleType.FILL_CENTER }
        overlay = FaceOverlay(this)
        val root = FrameLayout(this)
        root.addView(preview, FrameLayout.LayoutParams(-1, -1))
        root.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(20, 20, 20, 28)
            setBackgroundColor(0xAA10131B.toInt())
        }
        val title = TextView(this).apply {
            text = "FACE SWAP CAMERA  •  BÊTA 0.2"
            textSize = 18f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        val choose = Button(this).apply {
            text = "Importer ma photo de visage"
            setOnClickListener { pickPhoto.launch("image/*") }
        }
        val note = TextView(this).apply {
            text = "Suivi du contour facial et détection des expressions activés. Le fondu réduit les bords visibles; l'intégration photoréaliste 3D et l'enregistrement vidéo restent à intégrer."
            textSize = 12f
            setTextColor(0xFFFFFFFF.toInt())
            gravity = Gravity.CENTER
        }
        controls.addView(title); controls.addView(choose); controls.addView(note)
        root.addView(controls, FrameLayout.LayoutParams(-1, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))
        setContentView(root)
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) startCamera()
        else requestCamera.launch(Manifest.permission.CAMERA)
    }

    private fun startCamera() {
        val future = ProcessCameraProvider.getInstance(this)
        future.addListener({
            val provider = future.get()
            val previewUseCase = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(executor) { proxy ->
                val media = proxy.image
                if (media == null) { proxy.close(); return@setAnalyzer }
                val imageWidth = proxy.width
                val imageHeight = proxy.height
                val rotation = proxy.imageInfo.rotationDegrees
                val image = InputImage.fromMediaImage(media, rotation)
                detector.process(image)
                    .addOnSuccessListener { faces ->
                        val face = faces.maxByOrNull { it.boundingBox.width() * it.boundingBox.height() }
                        if (face != null) {
                            val rotatedW = if (rotation == 90 || rotation == 270) imageHeight else imageWidth
                            val rotatedH = if (rotation == 90 || rotation == 270) imageWidth else imageHeight
                            overlay.updateFace(face, rotatedW, rotatedH)
                        } else overlay.clearFace()
                    }
                    .addOnCompleteListener { proxy.close() }
            }
            try {
                provider.unbindAll()
                provider.bindToLifecycle(this, CameraSelector.DEFAULT_FRONT_CAMERA, previewUseCase, analysis)
            } catch (_: Exception) { }
        }, ContextCompat.getMainExecutor(this))
    }

    override fun onDestroy() {
        super.onDestroy()
        detector.close()
        executor.shutdown()
    }
}

private class FaceOverlay(context: android.content.Context) : View(context) {
    var faceBitmap: Bitmap? = null
    private var faceRect: RectF? = null
    private var facePoints: List<PointF> = emptyList()
    private var sourceWidth = 1
    private var sourceHeight = 1
    private val imagePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0xFFFFFFFF.toInt()
        maskFilter = BlurMaskFilter(14f, BlurMaskFilter.Blur.NORMAL)
        xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }

    fun updateFace(face: Face, frameWidth: Int, frameHeight: Int) {
        sourceWidth = max(1, frameWidth)
        sourceHeight = max(1, frameHeight)
        faceRect = RectF(face.boundingBox)
        facePoints = face.getContour(com.google.mlkit.vision.face.FaceContour.FACE)?.points
            ?.map { PointF(it.x, it.y) } ?: emptyList()
        postInvalidate()
    }

    fun clearFace() {
        faceRect = null
        facePoints = emptyList()
        postInvalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val bitmap = faceBitmap ?: return
        val rect = faceRect ?: return

        // PreviewView uses FILL_CENTER: match the analysis frame's center-crop to the view.
        val scale = max(width.toFloat() / sourceWidth, height.toFloat() / sourceHeight)
        val offsetX = (width - sourceWidth * scale) / 2f
        val offsetY = (height - sourceHeight * scale) / 2f
        fun mapX(x: Float) = width - (x * scale + offsetX) // front-camera mirror
        fun mapY(y: Float) = y * scale + offsetY

        val target = RectF(mapX(rect.right), mapY(rect.top), mapX(rect.left), mapY(rect.bottom))
        // Slight inset prevents the reference image from spilling over the hair/background.
        target.inset(target.width() * 0.07f, target.height() * 0.04f)
        val path = Path()
        if (facePoints.size >= 12) {
            facePoints.forEachIndexed { index, point ->
                val x = mapX(point.x)
                val y = mapY(point.y)
                if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        } else {
            path.addOval(target, Path.Direction.CW)
        }

        val layer = canvas.saveLayer(target, null)
        canvas.drawBitmap(bitmap, null, target, imagePaint)
        // Apply a feathered alpha mask to soften the cut edge without drawing a white rim.
        canvas.drawPath(path, maskPaint)
        maskPaint.xfermode = null
        canvas.restoreToCount(layer)
        maskPaint.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
    }
}
