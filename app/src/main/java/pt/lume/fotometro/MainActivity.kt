package pt.lume.fotometro

import android.app.Activity
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val estado = LumeEstado(getSharedPreferences("lume", Context.MODE_PRIVATE))
        setContent {
            LumeTheme(isSystemInDarkTheme()) {
                App(estado)
            }
        }
    }
}

@Composable
fun App(estado: LumeEstado) {
    val p = LocalPaleta.current
    val ctx = LocalContext.current
    var aba by remember { mutableStateOf(0) }

    // Sensor de luz ambiente (incidente)
    DisposableEffect(Unit) {
        val sm = ctx.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val sensor = sm.getDefaultSensor(Sensor.TYPE_LIGHT)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                estado.definirLux(event.values[0])
            }
            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        if (sensor != null) sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_FASTEST)
        onDispose { sm.unregisterListener(listener) }
    }

    // Ecrã sempre ligado e brilho controlado durante a medição
    DisposableEffect(aba, estado.manterEcra, estado.brilho) {
        val act = ctx as? Activity
        val win = act?.window
        val medindo = aba == 0 && estado.manterEcra
        if (win != null) {
            if (medindo) {
                win.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                win.attributes = win.attributes.apply {
                    screenBrightness = estado.brilho
                }
            } else {
                win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                win.attributes = win.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
        onDispose {
            if (win != null) {
                win.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                win.attributes = win.attributes.apply {
                    screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                }
            }
        }
    }

    val itens: List<Pair<String, androidx.compose.ui.graphics.vector.ImageVector>> = listOf(
        "Início" to Icons.Default.Home,
        "Medições" to Icons.Default.List,
        "Calibração" to Icons.Default.Star,
        "Definições" to Icons.Default.Settings
    )

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(p.gradienteFundo))) {
    Scaffold(
        containerColor = androidx.compose.ui.graphics.Color.Transparent,
        bottomBar = {
            NavigationBar(containerColor = p.superficie2, tonalElevation = 0.dp) {
                itens.forEachIndexed { i, (rotulo, icone) ->
                    NavigationBarItem(
                        selected = aba == i,
                        onClick = { aba = i },
                        icon = { Icon(icone, contentDescription = rotulo) },
                        label = { Text(rotulo, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = p.acento2,
                            selectedTextColor = p.texto,
                            indicatorColor = p.acento2.copy(alpha = 0.16f),
                            unselectedIconColor = p.textoMudo,
                            unselectedTextColor = p.textoMudo
                        )
                    )
                }
            }
        }
    ) { inner ->
        Box(Modifier.padding(inner)) {
            when (aba) {
                0 -> EcraInicio(estado)
                1 -> EcraMedicoes(estado)
                2 -> EcraCalibracao(estado)
                else -> EcraAjustes(estado)
            }
        }
    }
    }
}
