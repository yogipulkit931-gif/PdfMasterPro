package com.pdfmaster.pro

import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.pdfmaster.pro.library.RecentStore
import javax.inject.Inject
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.pdfmaster.pro.design.PdfMasterTheme
import com.pdfmaster.pro.navigation.AppNavigation
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var store: RecentStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val mode by store.theme.collectAsState()
            val dark = mode == 2 || (mode == 0 && isSystemInDarkTheme())
            LaunchedEffect(dark) {
                val clear = android.graphics.Color.TRANSPARENT
                val style = SystemBarStyle.auto(clear, clear) { dark }
                enableEdgeToEdge(style, style)
            }
            PdfMasterTheme(dark) { AppNavigation() }
        }
    }
}
