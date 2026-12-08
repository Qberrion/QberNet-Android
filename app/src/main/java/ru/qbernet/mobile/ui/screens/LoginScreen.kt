package ru.qbernet.mobile.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MailOutline
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import ru.qbernet.mobile.ui.components.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ru.qbernet.mobile.data.DEFAULT_SERVER_URL
import ru.qbernet.mobile.data.UiState
import ru.qbernet.mobile.ui.components.LogoBadge
import ru.qbernet.mobile.ui.theme.QberBackground
import ru.qbernet.mobile.ui.theme.QberDim
import ru.qbernet.mobile.ui.theme.QberPrimary
import ru.qbernet.mobile.ui.theme.QberRed
import ru.qbernet.mobile.ui.theme.QberSecondary
import ru.qbernet.mobile.ui.theme.QberSurface
import ru.qbernet.mobile.ui.theme.QberSurfaceHigh
import ru.qbernet.mobile.ui.theme.QberText

@Composable
fun LoginScreen(
    state: UiState,
    onLogin: (server: String, email: String, password: String) -> Unit,
) {
    var server by rememberSaveable {
        mutableStateOf(state.settings.serverUrl.ifBlank { DEFAULT_SERVER_URL })
    }
    var email by rememberSaveable { mutableStateOf(state.email) }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        Color(0xFF1B0B33),
                        QberBackground,
                        QberBackground,
                    ),
                ),
            )
            .imePadding(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            LogoBadge(size = 74)
            Spacer(Modifier.height(22.dp))
            Text(
                text = "QberNet",
                color = QberText,
                fontSize = 34.sp,
                fontWeight = FontWeight.Black,
            )
            Text(
                text = "PRIVATE NETWORK",
                color = QberSecondary,
                fontSize = 10.sp,
                letterSpacing = 3.sp,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(34.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(QberSurface, RoundedCornerShape(26.dp))
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "Вход в аккаунт",
                    color = QberText,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Тот же аккаунт, что в кабинете QberNet. VPN и подписка синхронизируются автоматически.",
                    color = QberDim,
                    fontSize = 11.sp,
                    lineHeight = 16.sp,
                )

                QField(
                    value = server,
                    onValueChange = { server = it },
                    label = "Сервер API",
                    keyboardType = KeyboardType.Uri,
                    imeAction = ImeAction.Next,
                )
                QField(
                    value = email,
                    onValueChange = { email = it },
                    label = "Email",
                    leading = { Icon(Icons.Outlined.MailOutline, null, tint = QberDim) },
                    keyboardType = KeyboardType.Email,
                    imeAction = ImeAction.Next,
                )
                QField(
                    value = password,
                    onValueChange = { password = it },
                    label = "Пароль",
                    leading = { Icon(Icons.Outlined.Lock, null, tint = QberDim) },
                    keyboardType = KeyboardType.Password,
                    imeAction = ImeAction.Done,
                    visualTransformation = if (passwordVisible) {
                        VisualTransformation.None
                    } else {
                        PasswordVisualTransformation()
                    },
                    trailing = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) {
                                    Icons.Outlined.VisibilityOff
                                } else {
                                    Icons.Outlined.Visibility
                                },
                                contentDescription = null,
                                tint = QberDim,
                            )
                        }
                    },
                    keyboardActions = KeyboardActions(
                        onDone = { onLogin(server, email, password) },
                    ),
                )

                if (!state.loginError.isNullOrBlank()) {
                    Text(
                        text = state.loginError,
                        color = QberRed,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }

                Button(
                    onClick = { onLogin(server, email, password) },
                    enabled = !state.loginBusy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = QberPrimary,
                        contentColor = Color.White,
                    ),
                ) {
                    if (state.loginBusy) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp,
                        )
                    } else {
                        Text(
                            text = "Войти",
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 15.sp,
                        )
                    }
                }
            }

            Spacer(Modifier.height(26.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                Text("Версия", color = QberDim, fontSize = 10.sp)
                Text(state.version, color = QberSurfaceHigh, fontSize = 10.sp)
            }
            Text(
                text = "QberNet · Bedolaga / Remnawave",
                color = QberDim,
                fontSize = 9.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun QField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType,
    imeAction: ImeAction,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        label = { Text(label, fontSize = 11.sp) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        leadingIcon = leading,
        trailingIcon = trailing,
        visualTransformation = visualTransformation,
        keyboardOptions = KeyboardOptions(
            keyboardType = keyboardType,
            imeAction = imeAction,
        ),
        keyboardActions = keyboardActions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = QberSecondary,
            unfocusedBorderColor = QberSurfaceHigh,
            focusedLabelColor = QberSecondary,
            unfocusedLabelColor = QberDim,
            focusedTextColor = QberText,
            unfocusedTextColor = QberText,
            cursorColor = QberSecondary,
        ),
    )
}
