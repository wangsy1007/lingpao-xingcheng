package app.lingpao.xingcheng

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.lingpao.xingcheng.ble.NearFieldUnlockService
import app.lingpao.xingcheng.ui.BleKeyScreen
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val openBleKey = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeBleExtra(intent)
        val scrim = 0xFF10140F.toInt()
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(scrim),
            navigationBarStyle = SystemBarStyle.dark(scrim),
        )
        setContent {
            LingpaoTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Bg) {
                    val vm: TripViewModel = viewModel()
                    val nav = rememberNavController()
                    val wantBle by openBleKey.collectAsState()
                    LaunchedEffect(wantBle) {
                        if (wantBle) {
                            nav.navigate("ble_key") {
                                launchSingleTop = true
                            }
                            openBleKey.value = false
                        }
                    }
                    NavHost(navController = nav, startDestination = "home") {
                        composable("home") {
                            HomeScreen(
                                vm = vm,
                                onOpen = { id -> nav.navigate("detail/${Uri.encode(id)}") },
                                onSettings = { nav.navigate("settings") },
                            )
                        }
                        composable(
                            route = "detail/{tripId}",
                            arguments = listOf(navArgument("tripId") { type = NavType.StringType }),
                        ) { entry ->
                            val id = Uri.decode(entry.arguments?.getString("tripId").orEmpty())
                            DetailScreen(vm = vm, tripId = id, onBack = { nav.popBackStack() })
                        }
                        composable("settings") {
                            SettingsScreen(
                                vm = vm,
                                onBack = { nav.popBackStack() },
                                onBleKey = { nav.navigate("ble_key") },
                            )
                        }
                        composable("ble_key") {
                            BleKeyScreen(onBack = { nav.popBackStack() })
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeBleExtra(intent)
    }

    private fun consumeBleExtra(intent: Intent?) {
        if (intent?.getBooleanExtra(NearFieldUnlockService.EXTRA_OPEN_BLE, false) == true) {
            openBleKey.value = true
        }
    }
}
