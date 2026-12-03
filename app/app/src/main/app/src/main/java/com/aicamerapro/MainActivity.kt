
package com.aicamerapro

import android.Manifest
import android.content.ContentValues
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.MediaStoreOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Locale

class MainActivity : ComponentActivity() {

    private lateinit var previewView: PreviewView
    private lateinit var status: TextView
    private lateinit var captureButton: Button
    private lateinit var flashButton: Button
    private lateinit var modeButton: Button

    private var camera: Camera? = null
    private var imageCapture: ImageCapture? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var recording: Recording? = null

    private var lensFacing = CameraSelector.LENS_FACING_BACK
    private var videoMode = false
    private var torchOn = false

    private val permissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { result ->

            if (result[Manifest.permission.CAMERA] == true) {
                startCamera()
            } else {
                showMessage("Camera permission required.")
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        buildInterface()
        requestCameraPermission()
    }

    private fun buildInterface() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.rgb(10, 8, 18))
            setPadding(16, 18, 16, 18)
        }

        val header = TextView(this).apply {
            text = "◉ AI CAMERA PRO"
            textSize = 23f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(8, 12, 8, 16)
        }

        root.addView(header)

        status = TextView(this).apply {
            text = "CAMERA STARTING"
            textSize = 12f
            setTextColor(Color.rgb(210, 185, 255))
            gravity = Gravity.CENTER
            setPadding(4, 6, 4, 10)
        }

        root.addView(status)

        previewView = PreviewView(this).apply {
            implementationMode =
                PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }

        root.addView(
            previewView,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                bottomMargin = 16
            }
        )

        val settings = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }

        flashButton = makeButton("FLASH OFF") {
            toggleTorch()
        }

        val flipButton = makeButton("FLIP") {
            switchCamera()
        }

        modeButton = makeButton("PHOTO") {
            toggleMode()
        }

        settings.addView(flashButton, weightedParams())
        settings.addView(flipButton, weightedParams())
        settings.addView(modeButton, weightedParams())

        root.addView(settings)

        captureButton = makeButton("● CAPTURE") {
            captureOrRecord()
        }.apply {
            textSize = 19f
            setBackgroundColor(Color.rgb(126, 57, 205))
        }

        root.addView(
            captureButton,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                62
            ).apply {
                topMargin = 14
                bottomMargin = 8
            }
        )

        val note = TextView(this).apply {
            text = "Photos and videos save to your gallery."
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }

        root.addView(note)
        setContentView(root)
    }

    private fun makeButton(
        label: String,
        action: () -> Unit
    ): Button {

        return Button(this).apply {
            text = label
            textSize = 12f
            isAllCaps = false
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.rgb(48, 34, 68))
            setOnClickListener { action() }
        }
    }

    private fun weightedParams() =
        LinearLayout.LayoutParams(0, 52, 1f).apply {
            marginStart = 4
            marginEnd = 4
        }

    private fun requestCameraPermission() {

        val needed = mutableListOf(Manifest.permission.CAMERA)

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            needed.add(Manifest.permission.RECORD_AUDIO)
        }

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            startCamera()
        } else {
            permissionLauncher.launch(needed.toTypedArray())
        }
    }

    private fun startCamera() {

        val providerFuture =
            ProcessCameraProvider.getInstance(this)

        providerFuture.addListener({

            try {

                val provider = providerFuture.get()

                val selector = CameraSelector.Builder()
                    .requireLensFacing(lensFacing)
                    .build()

                val preview = Preview.Builder()
                    .build()
                    .also {
                        it.setSurfaceProvider(
                            previewView.surfaceProvider
                        )
                    }

                imageCapture = ImageCapture.Builder()
                    .setCaptureMode(
                        ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                    )
                    .build()

                val recorder = Recorder.Builder()
                    .setQualitySelector(
                        QualitySelector.from(Quality.HD)
                    )
                    .build()

                videoCapture = VideoCapture.withOutput(recorder)

                provider.unbindAll()

                camera = provider.bindToLifecycle(
                    this,
                    selector,
                    preview,
                    imageCapture,
                    videoCapture
                )

                status.text = "● CAMERA CONNECTED"

                flashButton.isEnabled =
                    camera?.cameraInfo?.hasFlashUnit() == true

            } catch (e: Exception) {

                status.text = "CAMERA ERROR"
                showMessage(
                    "Unable to open camera: ${e.localizedMessage}"
                )
            }

        }, ContextCompat.getMainExecutor(this))
    }

    private fun capturePhoto() {

        val capture = imageCapture ?: run {
            showMessage("Camera is not ready.")
            return
        }

        val name = "AICamera_${timeStamp()}.jpg"

        val values = ContentValues().apply {

            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "image/jpeg")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "Pictures/AI Camera Pro"
                )
            }
        }

        val options = ImageCapture.OutputFileOptions.Builder(
            contentResolver,
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            values
        ).build()

        capture.takePicture(
            options,
            ContextCompat.getMainExecutor(this),
            object : ImageCapture.OnImageSavedCallback {

                override fun onImageSaved(
                    result: ImageCapture.OutputFileResults
                ) {
                    showMessage("Photo saved to Pictures/AI Camera Pro")
                }

                override fun onError(
                    exception: ImageCaptureException
                ) {
                    showMessage(
                        "Photo failed: ${exception.localizedMessage}"
                    )
                }
            }
        )
    }

    private fun startVideo() {

        val video = videoCapture ?: run {
            showMessage("Video camera is not ready.")
            return
        }

        val name = "AICamera_${timeStamp()}.mp4"

        val values = ContentValues().apply {

            put(MediaStore.MediaColumns.DISPLAY_NAME, name)
            put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Video.Media.RELATIVE_PATH,
                    "Movies/AI Camera Pro"
                )
            }
        }

        val output = MediaStoreOutputOptions.Builder(
            contentResolver,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        ).setContentValues(values).build()

        var pending = video.output.prepareRecording(
            this,
            output
        )

        if (
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        ) {
            pending = pending.withAudioEnabled()
        }

        recording = pending.start(
            ContextCompat.getMainExecutor(this)
        ) { event ->

            when (event) {

                is VideoRecordEvent.Start -> {
                    captureButton.text = "■ STOP RECORDING"
                    status.text = "● RECORDING"
                }

                is VideoRecordEvent.Finalize -> {

                    recording = null

                    captureButton.text = "● START RECORDING"
                    status.text = "● CAMERA CONNECTED"

                    if (!event.hasError()) {
                        showMessage("Video saved to Movies/AI Camera Pro")
                    } else {
                        showMessage("Video error: ${event.error}")
                    }
                }
            }
        }
    }

    private fun captureOrRecord() {

        if (videoMode) {

            if (recording == null) {
                startVideo()
            } else {
                recording?.stop()
            }

        } else {
            capturePhoto()
        }
    }

    private fun toggleMode() {

        if (recording != null) {
            showMessage("Stop recording before changing mode.")
            return
        }

        videoMode = !videoMode

        modeButton.text =
            if (videoMode) "VIDEO" else "PHOTO"

        captureButton.text =
            if (videoMode) "● START RECORDING" else "● CAPTURE"
    }

    private fun switchCamera() {

        if (recording != null) {
            showMessage("Stop recording before switching camera.")
            return
        }

        lensFacing =
            if (lensFacing == CameraSelector.LENS_FACING_BACK) {
                CameraSelector.LENS_FACING_FRONT
            } else {
                CameraSelector.LENS_FACING_BACK
            }

        startCamera()
    }

    private fun toggleTorch() {

        val activeCamera = camera ?: return

        if (!activeCamera.cameraInfo.hasFlashUnit()) {
            showMessage("Flash is not available.")
            return
        }

        torchOn = !torchOn

        activeCamera.cameraControl.enableTorch(torchOn)

        flashButton.text =
            if (torchOn) "FLASH ON" else "FLASH OFF"
    }

    private fun timeStamp(): String {
        return SimpleDateFormat(
            "yyyyMMdd_HHmmss",
            Locale.US
        ).format(System.currentTimeMillis())
    }

    private fun showMessage(message: String) {
        Toast.makeText(
            this,
            message,
            Toast.LENGTH_SHORT
        ).show()
    }

    override fun onDestroy() {
        recording?.stop()
        super.onDestroy()
    }
}
