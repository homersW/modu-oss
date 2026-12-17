package com.iread.app

import androidx.compose.runtime.getValue
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.collectAsState
import com.iread.app.navigation.IReadApp
import com.iread.core.designsystem.theme.IReadTheme
import com.iread.core.model.ReaderStyle

/** 应用唯一的 Activity，承载 Compose 界面。 */
class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                lightScrim = android.graphics.Color.TRANSPARENT,
                darkScrim = android.graphics.Color.TRANSPARENT,
            ) { false },
        )
        setContent {
            val app = application as IReadApplication

            val style by app.data.readerStyle.observe().collectAsState(initial = ReaderStyle.Default)
            IReadTheme(darkTheme = style.themeMode.isDark(isSystemInDarkTheme())) {
                IReadApp()
            }
        }
    }
}
