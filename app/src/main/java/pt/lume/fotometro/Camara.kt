package pt.lume.fotometro

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.BitmapShader
import android.graphics.RectF
import android.os.Handler
import android.os.Looper
import android.util.Size
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.camera2.interop.Camera2Interop
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import java.util.concurrent.Executors

/** Dados de exposição da pré-visualização, lidos do pedido/captura da câmara. */
class ExposicaoInfo {
    @Volatile var iso: Int = 100
    @Volatile var tempo: Double = 1.0 / 60
    @Volatile var abertura: Double = 2.0
}

private class Analisador(
    private val info: ExposicaoInfo,
    private val aoAnalisar: (AnaliseCamara) -> Unit,
    private val quentesOn: () -> Boolean,
    private val escurasOn: () -> Boolean,
    private val limiarQ: () -> Float,
    private val limiarE: () -> Float
) : ImageAnalysis.Analyzer {
    private val principal = Handler(Looper.getMainLooper())
    private var ultimo = 0L

    override fun analyze(image: ImageProxy) {
        try {
            val agora = System.currentTimeMillis()
            if (agora - ultimo < 100) return // ~10 análises/s chegam
            ultimo = agora
            val w = image.width
            val h = image.height
            val yPlane = image.planes[0]
            val uPlane = image.planes[1]
            val vPlane = image.planes[2]
            val yBuf = yPlane.buffer
            val uBuf = uPlane.buffer
            val vBuf = vPlane.buffer
            val gw = 32
            val gh = 24
            val grade = FloatArray(gw * gh)
            val quentes = BooleanArray(gw * gh)
            val escuras = BooleanArray(gw * gh)
            val hist = IntArray(32)
            var somaY = 0.0
            var somaR = 0.0
            var somaG = 0.0
            var somaB = 0.0
            var n = 0
            val passoY = maxOf(1, (h / gh) / 3)
            val passoX = maxOf(1, (w / gw) / 3)
            for (gy in 0 until gh) {
                for (gx in 0 until gw) {
                    var cSum = 0.0
                    var cN = 0
                    var py = (gy * h / gh)
                    val pyFim = ((gy + 1) * h / gh)
                    while (py < pyFim) {
                        var px = gx * w / gw
                        val pxFim = (gx + 1) * w / gw
                        while (px < pxFim) {
                            val yi = py * yPlane.rowStride + px * yPlane.pixelStride
                            if (yi < yBuf.limit()) {
                                val yRaw = yBuf.get(yi).toInt() and 0xFF
                                val yn = yRaw / 255f
                                cSum += yn
                                cN++
                                somaY += yn
                                val histIdx = (yRaw * 32 / 256).coerceIn(0, 31)
                                hist[histIdx]++
                                val uvIdx = (py / 2) * uPlane.rowStride + (px / 2) * uPlane.pixelStride
                                val vi = (py / 2) * vPlane.rowStride + (px / 2) * vPlane.pixelStride
                                if (uvIdx < uBuf.limit() && vi < vBuf.limit() && n < 4000) {
                                    val u = (uBuf.get(uvIdx).toInt() and 0xFF) - 128
                                    val v = (vBuf.get(vi).toInt() and 0xFF) - 128
                                    val yv = (yRaw - 16) / 219.0
                                    somaR += (yv + 1.402 * v / 224.0).coerceIn(0.0, 1.0)
                                    somaG += (yv - 0.344136 * u / 224.0 - 0.714136 * v / 224.0).coerceIn(0.0, 1.0)
                                    somaB += (yv + 1.772 * u / 224.0).coerceIn(0.0, 1.0)
                                }
                                n++
                            }
                            px += passoX
                        }
                        py += passoY
                    }
                    val luma = if (cN > 0) (cSum / cN).toFloat() else 0f
                    val idx = gy * gw + gx
                    grade[idx] = luma
                    if (quentesOn() && luma >= limiarQ()) quentes[idx] = true
                    if (escurasOn() && luma <= limiarE()) escuras[idx] = true
                }
            }
            val lumaMedia = if (n > 0) (somaY / n) else 0.18
            // Y do Android já vem em escala plena; normalizar 16..235
            val yNorm = (((lumaMedia * 255.0) - 16.0) / 219.0).coerceIn(0.01, 1.0)
            // ponytail: EV refletido = ajustes da pré-visualização + luma média (K=12,5); trocar por RAW/luminância real se existir.
            val ev = Exposicao.evRefletidaPreview(info.abertura, info.tempo, info.iso, yNorm)
            val kelvin = if (n > 0) Exposicao.kelvinEstimado(somaR / n * 255.0, somaB / n * 255.0) else 5500
            val res = AnaliseCamara(ev, yNorm.toFloat(), hist, kelvin, grade, gw, gh, quentes, escuras)
            principal.post { aoAnalisar(res) }
        } catch (_: Exception) {
            // um frame falhado não pode parar a análise
        } finally {
            image.close()
        }
    }
}

@Composable
fun CamaraPrevia(
    fonte: Fonte,
    estado: LumeEstado,
    modifier: Modifier = Modifier,
    mostrarZebras: Boolean = true
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val zebraOverlay = remember { ZebraOverlay(context) }

    DisposableEffect(fonte, lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val info = ExposicaoInfo()
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            runCatching {
                val provider = providerFuture.get()
                val preview = Preview.Builder().build()
                preview.setSurfaceProvider(previewView.surfaceProvider)
                val builder = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .setTargetResolution(Size(640, 480))
                Camera2Interop.Extender(builder).setSessionCaptureCallback(
                    object : android.hardware.camera2.CameraCaptureSession.CaptureCallback() {
                        override fun onCaptureCompleted(
                            session: android.hardware.camera2.CameraCaptureSession,
                            request: android.hardware.camera2.CaptureRequest,
                            result: android.hardware.camera2.TotalCaptureResult
                        ) {
                            result.get(android.hardware.camera2.CaptureResult.SENSOR_SENSITIVITY)?.let { info.iso = it }
                            result.get(android.hardware.camera2.CaptureResult.SENSOR_EXPOSURE_TIME)?.let {
                                if (it > 0) info.tempo = it / 1e9
                            }
                            request.get(android.hardware.camera2.CaptureRequest.LENS_APERTURE)?.let { info.abertura = it.toDouble() }
                        }
                    }
                )
                val analysis = builder.build()
                analysis.setAnalyzer(executor, Analisador(
                    info,
                    { estado.definirAnalise(it) },
                    { estado.zebraQuentes },
                    { estado.zebraEscuras },
                    { estado.limiarQuente },
                    { estado.limiarEscura }
                ))
                val seletor = if (fonte == Fonte.FRONTAL) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                provider.unbindAll()
                provider.bindToLifecycle(lifecycleOwner, seletor, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            runCatching { if (providerFuture.isDone) providerFuture.get().unbindAll() }
            runCatching { executor.shutdown() }
        }
    }

    Box(modifier) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (mostrarZebras) {
            val a = estado.analise
            Canvas(Modifier.fillMaxSize()) {
                if (a == null) return@Canvas
                drawIntoCanvas { canvas ->
                    zebraOverlay.desenhar(
                        canvas.nativeCanvas, size.width.toFloat(), size.height.toFloat(),
                        a, estado.zebraQuentes, estado.zebraEscuras
                    )
                }
            }
        }
    }
}

/** Listras diagonais de zebra sobre as zonas queimadas (vermelho) e fechadas (azul). */
class ZebraOverlay(context: Context) {
    private val quente: Paint
    private val escura: Paint

    init {
        quente = paintListras(Color0(0xE5, 0x48, 0x4D))
        escura = paintListras(Color0(0x1D, 0x99, 0xF3))
    }

    private fun Color0(r: Int, g: Int, b: Int) = android.graphics.Color.argb(255, r, g, b)

    private fun paintListras(cor: Int): Paint {
        val bmp = Bitmap.createBitmap(12, 12, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint().apply { color = cor; alpha = 150; strokeWidth = 4f }
        c.drawColor(0x00000000)
        for (i in -12..12 step 8) {
            c.drawLine(i.toFloat(), 0f, i + 12f, 12f, p)
        }
        val shader = BitmapShader(bmp, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
        return Paint().apply { this.shader = shader; alpha = 170 }
    }

    fun desenhar(canvas: Canvas, w: Float, h: Float, a: AnaliseCamara, quentesOn: Boolean, escurasOn: Boolean) {
        if (!quentesOn && !escurasOn) return
        val rw = w / a.gw
        val rh = h / a.gh
        val rect = RectF()
        if (quentesOn) {
            val path = Path()
            for (i in a.quentes.indices) if (a.quentes[i]) {
                val gx = i % a.gw; val gy = i / a.gw
                rect.set(gx * rw, gy * rh, (gx + 1) * rw, (gy + 1) * rh)
                path.addRect(rect, Path.Direction.CW)
            }
            canvas.drawPath(path, quente)
        }
        if (escurasOn) {
            val path = Path()
            for (i in a.escuras.indices) if (a.escuras[i]) {
                val gx = i % a.gw; val gy = i / a.gw
                rect.set(gx * rw, gy * rh, (gx + 1) * rw, (gy + 1) * rh)
                path.addRect(rect, Path.Direction.CW)
            }
            canvas.drawPath(path, escura)
        }
    }
}
