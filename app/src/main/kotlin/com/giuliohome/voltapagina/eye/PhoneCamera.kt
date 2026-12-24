package com.giuliohome.voltapagina.eye

import android.content.Context
import android.os.SystemClock
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.InitializationException
import androidx.camera.core.Preview
import androidx.camera.core.SurfaceRequest
import androidx.camera.core.resolutionselector.AspectRatioStrategy.RATIO_4_3_FALLBACK_AUTO_STRATEGY
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.lifecycle.awaitInstance
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.suspendCancellableCoroutine

/** La fotocamera sul retro, con CameraX. Si accende quando qualcuno comincia a guardare [frames], e poi si spegne. */
class PhoneCamera(private val context: Context) : Camera, LifecycleOwner {

    /** Per CameraX questa è una schermata: accesa quando è in primo piano, spenta quando non lo è più. */
    override val lifecycle = LifecycleRegistry(this)

    private val preview = Preview.Builder().setResolutionSelector(about(1440, 1080)).build()

    // Con meno punti le righe di due pagine affiancate non si leggerebbero, e non si saprebbe se sono già state lette.
    private val analysis = ImageAnalysis.Builder().setResolutionSelector(about(1440, 1080)).build()

    private val capture = ImageCapture.Builder()
        .setResolutionSelector(about(3264, 2448))
        .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
        .setFlashMode(ImageCapture.FLASH_MODE_OFF)
        .build()

    private var device: androidx.camera.core.Camera? = null

    private val currentView = MutableStateFlow<SurfaceRequest?>(null)

    /** Dove disegnare sullo schermo quello che vede. */
    val view: StateFlow<SurfaceRequest?> = currentView.asStateFlow()

    private val currentLamp = MutableStateFlow<Boolean?>(null)

    /** Se la luce del telefono è accesa. Null se non ce l'ha. */
    val lamp: StateFlow<Boolean?> = currentLamp.asStateFlow()

    private val works = MutableStateFlow(true)

    /** Falso se la fotocamera non c'è, o se la sta usando un'altra app. */
    val isWorking: StateFlow<Boolean> = works.asStateFlow()

    override val frames: Flow<Frame> = callbackFlow {
        works.value = open()
        var last = 0L
        analysis.setAnalyzer(Dispatchers.Default.asExecutor()) { image ->
            image.use {
                val now = SystemClock.elapsedRealtime()
                if (now - last >= PAUSE) {
                    last = now
                    trySend(it.toFrame())
                }
            }
        }
        lifecycle.currentState = Lifecycle.State.RESUMED
        light(isOn = currentLamp.value == true)
        awaitClose {
            analysis.clearAnalyzer()
            lifecycle.currentState = Lifecycle.State.CREATED
        }
    }.conflate().flowOn(Dispatchers.Main.immediate)

    override suspend fun shoot(): Frame? = suspendCancellableCoroutine { waiting ->
        capture.takePicture(Dispatchers.Default.asExecutor(), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val photo = image.use { it.jpeg() }
                waiting.resume(photoFrom(photo)?.let { Frame(it, image.imageInfo.rotationDegrees / 90) })
            }

            override fun onError(exception: ImageCaptureException) = waiting.resume(null)
        })
    }

    /** Come è girato lo schermo. */
    fun turnTo(rotation: Int) {
        preview.targetRotation = rotation
        analysis.targetRotation = rotation
        capture.targetRotation = rotation
    }

    /** Accende o spegne la luce. Resta così anche quando la fotocamera si riaccende. */
    fun light(isOn: Boolean) {
        val device = device ?: return
        if (!device.cameraInfo.hasFlashUnit()) return
        currentLamp.value = isOn
        device.cameraControl.enableTorch(isOn)
    }

    private suspend fun open(): Boolean {
        if (device != null) return true
        preview.setSurfaceProvider { currentView.value = it }
        device = try {
            val provider = ProcessCameraProvider.awaitInstance(context)
            val side = listOf(CameraSelector.DEFAULT_BACK_CAMERA, CameraSelector.DEFAULT_FRONT_CAMERA).firstOrNull(provider::hasCamera)
            side?.let { provider.bindToLifecycle(this, it, preview, analysis, capture) }
        } catch (_: InitializationException) {
            null
        }
        device?.cameraInfo?.let { info ->
            if (info.hasFlashUnit()) currentLamp.value = false
            info.cameraState.observe(this) { works.value = it.error == null }
        }
        return device != null
    }

    private companion object {
        /** Fra uno sguardo e l'altro. Di più consumerebbe batteria per niente. */
        const val PAUSE = 90L

        /** Quattro terzi è la forma del sensore: così le tre immagini inquadrano la stessa cosa. */
        fun about(width: Int, height: Int): ResolutionSelector = ResolutionSelector.Builder()
            .setAspectRatioStrategy(RATIO_4_3_FALLBACK_AUTO_STRATEGY)
            .setResolutionStrategy(ResolutionStrategy(Size(width, height), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
            .build()
    }
}

/** Solo la luce: è il primo dei tre strati dell'immagine. */
private fun ImageProxy.toFrame(): Frame {
    val plane = planes[0]
    val light = ByteArray(width * height)
    for (y in 0..<height) {
        plane.buffer.position(y * plane.rowStride)
        plane.buffer.get(light, y * width, width)
    }
    return Frame(Photo(width, height, light), imageInfo.rotationDegrees / 90)
}

private fun ImageProxy.jpeg(): ByteArray = planes[0].buffer.let { ByteArray(it.remaining()).also(it::get) }
