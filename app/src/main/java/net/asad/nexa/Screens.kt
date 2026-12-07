package net.asad.nexa

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

const val ACCESS_CODE = "asad.net"

@Composable
fun SplashScreen(onDone: () -> Unit) {
    var show by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        show = true
        delay(1900)
        onDone()
    }
    Box(
        Modifier.fillMaxSize().background(NxBgBrush),
        contentAlignment = Alignment.Center
    ) {
        AnimatedVisibility(
            visible = show,
            enter = fadeIn(tween(700)) + scaleIn(tween(700), initialScale = 0.6f)
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                NexaCore(190.dp, active = true)
                Spacer(Modifier.height(20.dp))
                Text(
                    "NEXA",
                    fontSize = 34.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 8.sp,
                    color = NxText
                )
                Text("Your AI assistant", color = NxMuted)
            }
        }
    }
}

@Composable
fun GateScreen(onUnlock: () -> Unit) {
    var code by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    fun check() {
        if (code.trim().equals(ACCESS_CODE, ignoreCase = true)) {
            onUnlock()
        } else {
            error = true
        }
    }

    Column(
        Modifier.fillMaxSize().background(NxBgBrush).systemBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NexaLogo(84.dp)
        Spacer(Modifier.height(24.dp))
        Text("Welcome to Nexa", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text("Enter the access code to continue", color = NxMuted)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = code,
            onValueChange = { code = it; error = false },
            singleLine = true,
            label = { Text("Access code") },
            isError = error,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { check() }),
            modifier = Modifier.fillMaxWidth()
        )
        if (error) {
            Spacer(Modifier.height(6.dp))
            Text("Wrong access code", color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(20.dp))
        Button(onClick = { check() }, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Unlock", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SetupScreen(defaultAssistant: String, onDone: (String, String) -> Unit) {
    var name by remember { mutableStateOf("") }
    var aName by remember { mutableStateOf(defaultAssistant) }

    Column(
        Modifier.fillMaxSize().background(NxBgBrush).systemBarsPadding().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        NexaLogo(72.dp, pulse = false)
        Spacer(Modifier.height(20.dp))
        Text("Let's get you set up", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            label = { Text("Your name") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = aName,
            onValueChange = { aName = it },
            singleLine = true,
            label = { Text("Assistant name") },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(24.dp))
        Button(
            onClick = { onDone(name.trim(), aName.trim()) },
            enabled = name.isNotBlank() && aName.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) { Text("Continue", fontWeight = FontWeight.Bold) }
    }
}
