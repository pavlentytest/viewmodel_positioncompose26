package com.example.myapplication

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.myapplication.ui.theme.MyApplicationTheme


class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyApplicationTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                   LocationScreen()
                }
            }
        }
    }
}

@Composable
fun LocationScreen() {
    val context = LocalContext.current
    val viewModel: LocationViewModel = viewModel(
        factory = remember(context) {
            object : ViewModelProvider.Factory {
                override fun <T : ViewModel> create(modelClass: Class<T>): T {
                    @Suppress("UNCHECKED_CAST")
                    return LocationViewModel(context) as T
                }
            }
        }
    )

    val location by viewModel.location.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val granted = permissions.values.any { it }
        if (granted) {
            viewModel.startLocationUpdates()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.startLocationUpdates()
    }

    LaunchedEffect(uiState) {
        if (uiState !is LocationViewModel.LocationUiState.PermissionRequired) {
            viewModel.startLocationUpdates()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when (uiState) {
            is LocationViewModel.LocationUiState.Idle -> {
                Text("Загрузка...")
            }

            is LocationViewModel.LocationUiState.PermissionRequired -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = "Требуется разрешение на геолокацию",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(16.dp))

                    Text(
                        text = "Приложению нужен доступ к местоположению",
                        textAlign = TextAlign.Center
                    )

                    Spacer(Modifier.height(32.dp))

                    Button(onClick = {
                        permissionLauncher.launch(
                            arrayOf(
                                Manifest.permission.ACCESS_FINE_LOCATION,
                                Manifest.permission.ACCESS_COARSE_LOCATION
                            )
                        )
                    }) {
                        Text("Разрешить доступ")
                    }
                }
            }

            is LocationViewModel.LocationUiState.Updating -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("Определяем ваше местоположение... (это может занять 10–60 секунд)")

                    Spacer(Modifier.height(32.dp))

                    Button(onClick = {
                        viewModel.startLocationUpdates()
                    }) {
                        Text("Обновить локацию")
                    }
                }
            }

            is LocationViewModel.LocationUiState.LocationReceived -> {
                val loc = (uiState as LocationViewModel.LocationUiState.LocationReceived).location
                Text(
                    text = "Текущая локация:\nШирота: ${"%.6f".format(loc.latitude)}\nДолгота: ${"%.6f".format(loc.longitude)}",
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center
                )
            }

            is LocationViewModel.LocationUiState.ResolvableSettingsError -> {
                Text("Включите геолокацию в настройках")
            }

            is LocationViewModel.LocationUiState.Error -> {
                Text("Ошибка: ${(uiState as LocationViewModel.LocationUiState.Error).message}")
            }
        }
    }
}
