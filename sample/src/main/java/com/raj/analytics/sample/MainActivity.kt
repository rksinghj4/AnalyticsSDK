package com.raj.analytics.sample

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.raj.analytics.Analytics

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Activity title is read by ActivityScreenTracker for the screen event name.
        title = "Home"
        setContent {
            MaterialTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    SampleScreen()
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SampleScreen() {
    Scaffold(
        topBar = { TopAppBar(title = { Text("Analytics SDK Demo") }) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Button(
                onClick = {
                    Analytics.track(
                        "button_clicked",
                        mapOf("screen" to "home", "label" to "track-event"),
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Track event") }

            Button(
                onClick = {
                    Analytics.identify("user-42", mapOf("plan" to "pro", "trial" to false))
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Identify user") }

            Button(
                onClick = { Analytics.flush() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Flush now") }

            Button(
                onClick = { Analytics.reset() },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Reset (logout)") }

            Button(
                onClick = { Analytics.optOut(true) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Opt out + delete data") }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun Preview() {
    MaterialTheme { SampleScreen() }
}