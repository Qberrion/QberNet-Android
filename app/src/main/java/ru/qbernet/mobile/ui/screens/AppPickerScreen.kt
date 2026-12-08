package ru.qbernet.mobile.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.AppEntry
import ru.qbernet.mobile.data.SplitMode
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun AppPickerScreen(
    mode: SplitMode,
    selected: Set<String>,
    apps: List<AppEntry>,
    loading: Boolean,
    onLoad: (Boolean) -> Unit,
    onApply: (Set<String>) -> Unit,
    onBack: () -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var showSystem by rememberSaveable { mutableStateOf(false) }
    var draft by remember(selected) { mutableStateOf(selected) }

    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) { onLoad(false) }

    val filtered = remember(apps, query, showSystem) {
        apps.filter { app ->
            (showSystem || !app.system) &&
                (
                    query.isBlank() ||
                        app.label.contains(query, ignoreCase = true) ||
                        app.packageName.contains(query, ignoreCase = true)
                    )
        }
    }
    val allVisibleSelected = filtered.isNotEmpty() &&
        filtered.all { it.packageName in draft }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Назад", tint = QberDim)
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "РАЗДЕЛЬНОЕ ТУННЕЛИРОВАНИЕ",
                    color = QberSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = "Приложения",
                    color = QberText,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Bold,
                )
            }
            IconButton(onClick = { onLoad(true) }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Обновить", tint = QberDim)
            }
        }
        Text(
            text = when (mode) {
                SplitMode.Include -> "Отметьте приложения, которые должны идти через VPN."
                SplitMode.Exclude -> "Отметьте приложения, которые должны идти напрямую, мимо VPN."
                SplitMode.Off -> "Split tunneling выключен."
            },
            color = QberDim,
            fontSize = 10.sp,
            lineHeight = 14.sp,
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Поиск по названию или пакету", fontSize = 12.sp) },
            leadingIcon = { Icon(Icons.Rounded.Search, null, tint = QberDim) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = QberSecondary,
                unfocusedBorderColor = QberSurfaceHigh,
                focusedTextColor = QberText,
                unfocusedTextColor = QberText,
                cursorColor = QberSecondary,
            ),
        )

        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "Показывать служебные",
                color = QberDim,
                fontSize = 10.sp,
                modifier = Modifier.weight(1f),
            )
            Switch(
                checked = showSystem,
                onCheckedChange = { showSystem = it },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color.White,
                    checkedTrackColor = QberPrimary,
                    uncheckedThumbColor = QberDim,
                    uncheckedTrackColor = QberSurfaceHigh,
                ),
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    val names = filtered.map { it.packageName }.toSet()
                    draft = if (allVisibleSelected) draft - names else draft + names
                },
                enabled = filtered.isNotEmpty(),
            ) {
                Text(
                    text = if (allVisibleSelected) "Снять видимые" else "Выбрать видимые",
                    fontSize = 10.sp,
                )
            }
            TextButton(onClick = { draft = emptySet() }, enabled = draft.isNotEmpty()) {
                Text("Сбросить всё", fontSize = 10.sp)
            }
        }

        when {
            loading -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(color = QberSecondary, strokeWidth = 2.dp)
            }

            filtered.isEmpty() -> Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (apps.isEmpty()) {
                        "Список приложений недоступен"
                    } else {
                        "Ничего не найдено"
                    },
                    color = QberDim,
                    fontSize = 12.sp,
                )
            }

            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 8.dp),
            ) {
                items(filtered, key = { it.packageName }) { app ->
                    AppRow(
                        app = app,
                        checked = app.packageName in draft,
                        onToggle = {
                            draft = if (app.packageName in draft) {
                                draft - app.packageName
                            } else {
                                draft + app.packageName
                            }
                        },
                    )
                }
            }
        }

        Button(
            onClick = { onApply(draft) },
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = QberPrimary,
                contentColor = Color.White,
            ),
        ) {
            Text(
                text = "Применить (${draft.size})",
                fontWeight = FontWeight.SemiBold,
            )
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun AppRow(
    app: AppEntry,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(13.dp))
            .background(
                if (checked) {
                    QberPrimary.copy(alpha = 0.14f)
                } else {
                    QberSurfaceHigh.copy(alpha = 0.45f)
                },
            )
            .clickable(onClick = onToggle)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(
                    if (checked) {
                        QberPrimary.copy(alpha = 0.32f)
                    } else {
                        QberSurfaceHigh
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = app.label.firstOrNull()?.uppercase() ?: "?",
                color = if (checked) QberSecondary else QberText,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = app.label,
                color = QberText,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
            Text(
                text = if (app.system) {
                    "${app.packageName} · служебное"
                } else {
                    app.packageName
                },
                color = QberDim,
                fontSize = 8.5.sp,
                maxLines = 1,
            )
        }
        Checkbox(
            checked = checked,
            onCheckedChange = { onToggle() },
            colors = CheckboxDefaults.colors(
                checkedColor = QberPrimary,
                checkmarkColor = Color.White,
                uncheckedColor = QberDim,
            ),
        )
    }
}
