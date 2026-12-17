package com.example.mas_cake1.ui.components

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.mas_cake1.data.remote.LoadState
import com.example.mas_cake1.data.remote.UiError
import com.example.mas_cake1.ui.theme.*

@Composable
fun RemoteContent(state: LoadState, onRetry: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    when {
        state.loaded -> content()
        state.loading || (!state.loaded && state.error == null) -> Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Mas.colors.accent)
        }
        state.error != null -> Column(modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(state.error.text(LocalEnglish.current), color = Mas.colors.text)
            Spacer(Modifier.height(16.dp))
            PrimaryButton(tr("Retry", "Повторить"), onClick = onRetry)
        }
        else -> content()
    }
}

@Composable
fun OperationError(error: UiError?) {
    error?.let { Text(it.text(LocalEnglish.current), color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(vertical = 8.dp)) }
}

fun combineStates(vararg states: LoadState) = LoadState(
    loading = states.any { it.loading },
    loaded = states.all { it.loaded },
    error = states.firstNotNullOfOrNull { it.error }
)
