package com.example.engelyok

import android.os.Bundle
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.common.InputImage

import android.speech.tts.TextToSpeech
import java.util.Locale
import androidx.camera.core.ImageAnalysis
import android.util.Log

import androidx.camera.view.PreviewView
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.core.content.ContextCompat

import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat

class MainActivity : AppCompatActivity() {
    private lateinit var objectDetector: com.google.mlkit.vision.objects.ObjectDetector
    private lateinit var tts: TextToSpeech

    private var lastSpoken = ""
    private lateinit var previewView: PreviewView

    private var cameraStarted = false
    private var isProcessing = false
    private var ttsReady = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        tts = TextToSpeech(this) { status ->

            Log.d("TTS", "status = $status")

            if (status == TextToSpeech.SUCCESS) {

                tts.language = Locale.forLanguageTag("tr-TR")
                tts.setSpeechRate(1.0f)
                tts.setPitch(1.0f)

                ttsReady = true

                Log.d("TTS", "READY")
            }

        }

// ML başlat
        val options = ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableClassification()
            .build()

        objectDetector = ObjectDetection.getClient(options)

        previewView = findViewById(R.id.previewView)
        if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA)
            != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {

            requestPermissions(arrayOf(android.Manifest.permission.CAMERA), 100)

        } else {
            startCamera()
        }



        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }


    }

    private fun startCamera() {

        if (cameraStarted) return
        cameraStarted = true

        val cameraProviderFuture = ProcessCameraProvider.getInstance(this)

        cameraProviderFuture.addListener({

            val cameraProvider = cameraProviderFuture.get()

            val preview = Preview.Builder().build()
            preview.setSurfaceProvider(previewView.surfaceProvider)

            val imageAnalysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()

            @androidx.camera.core.ExperimentalGetImage
            imageAnalysis.setAnalyzer(ContextCompat.getMainExecutor(this)) { imageProxy ->

                if (isProcessing) {
                    imageProxy.close()
                    return@setAnalyzer
                }

                isProcessing = true
                val mediaImage = imageProxy.image
                if (mediaImage == null) {
                    imageProxy.close()
                    return@setAnalyzer
                }

                val image = InputImage.fromMediaImage(mediaImage, 0)

                objectDetector.process(image)

                    .addOnSuccessListener { objects ->

                        val obj = objects.firstOrNull()
                        if (obj != null) {

                            val label = obj.labels.firstOrNull()?.text ?: "nesne"

                            val turkce = when(label) {
                                "person" -> "insan"
                                "cat" -> "kedi"
                                "chair" -> "sandalye"
                                "dog" -> "köpek"
                                else -> label
                            }

                            val centerX = obj.boundingBox.centerX()
                            val screenWidth = imageProxy.width

                            val position = when {
                                centerX < screenWidth / 3 -> "solunuzda"
                                centerX > screenWidth * 2 / 3 -> "sağınızda"
                                else -> "önünüzde"
                            }

                            val text = "$position $turkce var"

                            Log.d("SONUC", text)

                            if (ttsReady && !tts.isSpeaking && text != lastSpoken) {
                                tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "id1")
                                lastSpoken = text
                            }
                        }

                        isProcessing = false
                        imageProxy.close()
                    }
                    .addOnFailureListener {
                        Log.e("HATA", "Algılama başarısız", it)

                        isProcessing = false
                        imageProxy.close()
                    }


            }

            val cameraSelector = CameraSelector.DEFAULT_BACK_CAMERA

            cameraProvider.unbindAll()

            cameraProvider.bindToLifecycle(
                this,
                cameraSelector,
                preview,
                imageAnalysis
            )

        }, ContextCompat.getMainExecutor(this))

    }


    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)

        if (requestCode == 100 && grantResults.isNotEmpty() &&
            grantResults[0] == android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {

            if (!cameraStarted) {
                startCamera()
            }
        }
    }






}