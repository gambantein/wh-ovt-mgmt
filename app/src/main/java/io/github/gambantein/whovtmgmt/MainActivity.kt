package io.github.gambantein.whovtmgmt

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dagger.hilt.android.AndroidEntryPoint
import io.github.gambantein.whovtmgmt.navigation.AppNavHost
import io.github.gambantein.whovtmgmt.ui.crash.CrashReportPrompt
import io.github.gambantein.whovtmgmt.ui.theme.WarehouseTheme

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WarehouseTheme {
                AppNavHost()
                // 前回異常終了していたら、記録を送るよう案内する
                CrashReportPrompt()
            }
        }
    }
}
