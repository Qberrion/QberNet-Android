package ru.qbernet.mobile

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import ru.qbernet.mobile.ui.AppViewModel
import ru.qbernet.mobile.ui.QberRoot
import ru.qbernet.mobile.ui.theme.QberNetTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            QberNetTheme {
                val viewModel: AppViewModel = viewModel()
                QberRoot(viewModel)
            }
        }
    }
}
