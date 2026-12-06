package com.jyotishcalc.ui

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onResume() {
        super.onResume()
        vm.onResumed()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            JyotishTheme {
                BackHandler(enabled = vm.backStack.size > 1) { vm.back() }
                when (val r = vm.route) {
                    Route.Profiles -> ProfilesScreen(vm)
                    is Route.Edit -> BirthFormScreen(vm, r.profile)
                    is Route.Chart -> ChartScreen(vm, r.profile)
                    Route.Settings -> SettingsScreen(vm)
                    Route.Today -> TodayScreen(vm)
                    Route.Match -> MatchScreen(vm)
                }
            }
        }
    }
}

private val Saffron = Color(0xFFB4530F)
private val Indigo = Color(0xFF3B2F7A)

@Composable
fun JyotishTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ctx = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(ctx) else dynamicLightColorScheme(ctx)
        dark -> darkColorScheme(primary = Color(0xFFF4B860), secondary = Color(0xFFB9AEF5))
        else -> lightColorScheme(primary = Saffron, secondary = Indigo)
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
