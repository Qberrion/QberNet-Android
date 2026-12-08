package ru.qbernet.mobile.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.glance.Button
import androidx.glance.ButtonDefaults
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.appwidget.state.updateAppWidgetState
import androidx.glance.background
import androidx.glance.currentState
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ru.qbernet.mobile.MainActivity
import ru.qbernet.mobile.R
import ru.qbernet.mobile.vpn.VpnController
import ru.qbernet.mobile.vpn.VpnState
import ru.qbernet.mobile.vpn.VpnStatus

data class WidgetSnapshot(
    val connected: Boolean = false,
    val server: String = "VPN не выбран",
    val speed: String = "0 B/s",
    val time: String = "00:00",
)

object QberWidgetState {
    private val CONNECTED = booleanPreferencesKey("connected")
    private val SERVER = stringPreferencesKey("server")
    private val SPEED = stringPreferencesKey("speed")
    private val TIME = stringPreferencesKey("time")

    fun read(preferences: Preferences): WidgetSnapshot = WidgetSnapshot(
        connected = preferences[CONNECTED] ?: false,
        server = preferences[SERVER].orEmpty().ifBlank { "VPN не выбран" },
        speed = preferences[SPEED].orEmpty().ifBlank { "0 B/s" },
        time = preferences[TIME].orEmpty().ifBlank { "00:00" },
    )

    /**
     * Pushes the snapshot into Glance state for every widget instance and
     * re-renders them. Glance observes this DataStore, so plain SharedPreferences
     * would only be read once per session.
     */
    fun publish(context: Context, snapshot: WidgetSnapshot) {
        CoroutineScope(Dispatchers.IO).launch {
            runCatching {
                val manager = GlanceAppWidgetManager(context)
                val ids = manager.getGlanceIds(QberWidget::class.java)
                ids.forEach { glanceId ->
                    updateAppWidgetState(context, glanceId) { preferences ->
                        preferences[CONNECTED] = snapshot.connected
                        preferences[SERVER] = snapshot.server
                        preferences[SPEED] = snapshot.speed
                        preferences[TIME] = snapshot.time
                    }
                    QberWidget().update(context, glanceId)
                }
            }
        }
    }
}

class QberWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        provideContent {
            WidgetContent(QberWidgetState.read(currentState<Preferences>()))
        }
    }
}

class QberWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = QberWidget()
}

class ToggleVpnAction : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: androidx.glance.action.ActionParameters,
    ) {
        val active = VpnState.status.value == VpnStatus.Connected ||
            VpnState.status.value == VpnStatus.Starting
        if (active) {
            VpnController.stop(context)
        } else if (VpnController.hasPermission(context)) {
            VpnController.start(context)
        } else {
            context.startActivity(
                Intent(context, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

@Composable
private fun WidgetContent(snapshot: WidgetSnapshot) {
    val background = ColorProvider(Color(0xFF171024))
    val text = ColorProvider(Color(0xFFF4F1FA))
    val dim = ColorProvider(Color(0xFF9A91AD))
    val accent = ColorProvider(Color(0xFF38BDF8))
    val green = ColorProvider(Color(0xFF4ADE80))
    val red = ColorProvider(Color(0xFFFB7185))

    Column(
        modifier = GlanceModifier
            .fillMaxSize()
            .background(background)
            .cornerRadius(22.dp)
            .padding(16.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Row(
            modifier = GlanceModifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                provider = ImageProvider(R.drawable.ic_launcher),
                contentDescription = "QberNet",
                modifier = GlanceModifier.size(38.dp),
            )
            Spacer(GlanceModifier.width(10.dp))
            Column(modifier = GlanceModifier.defaultWeight()) {
                Text(
                    "QberNet",
                    style = TextStyle(
                        color = text,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(
                    if (snapshot.connected) "Подключено" else "Выключено",
                    style = TextStyle(
                        color = if (snapshot.connected) green else dim,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    ),
                )
                Text(
                    snapshot.server,
                    style = TextStyle(color = dim, fontSize = 10.sp),
                    maxLines = 1,
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    snapshot.speed,
                    style = TextStyle(
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    ),
                )
                Text(snapshot.time, style = TextStyle(color = dim, fontSize = 10.sp))
            }
        }
        Spacer(GlanceModifier.height(12.dp))
        Button(
            text = if (snapshot.connected) "Отключить" else "Подключить",
            onClick = actionRunCallback<ToggleVpnAction>(),
            modifier = GlanceModifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(
                backgroundColor = if (snapshot.connected) {
                    ColorProvider(Color(0xFF3A2458))
                } else {
                    ColorProvider(Color(0xFF8B5CF6))
                },
                contentColor = if (snapshot.connected) red else text,
            ),
        )
    }
}
