package com.juanluishg.suuntohealthsync

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.juanluishg.suuntohealthsync.ui.theme.SuuntoHealthSyncTheme

class PermissionsRationaleActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SuuntoHealthSyncTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    Text(
                        text = "Esta aplicación necesita permiso para escribir pasos de Suunto en Google Health Connect.",
                        modifier = Modifier
                            .padding(innerPadding)
                            .padding(24.dp)
                    )
                }
            }
        }
    }
}
