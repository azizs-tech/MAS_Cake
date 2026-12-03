package com.example.mas_cake1.ui.screens

import android.util.Patterns
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.mas_cake1.data.remote.LoadState
import com.example.mas_cake1.ui.components.*
import com.example.mas_cake1.ui.theme.*

@Composable
fun LoginScreen(
    state: LoadState,
    sessionExpired: Boolean = false,
    onLogin: (String, String) -> Unit,
    onRegister: () -> Unit,
    onBack: () -> Unit,
    onLanguageToggle: () -> Unit
) {
    var email by remember { mutableStateOf("") }
    // Password is deliberately not rememberSaveable and never enters persistent app state.
    var password by remember { mutableStateOf("") }
    var submitted by remember { mutableStateOf(false) }
    val emailValid = Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches()
    val passwordValid = com.example.mas_cake1.data.validPassword(password)
    Scaffold(topBar = { BackTopBar("", onBack) { LanguageToggle(onLanguageToggle) } }, containerColor = Mas.colors.background) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text("MAS CAKE", fontSize = 36.sp, fontWeight = FontWeight.ExtraBold, color = Mas.colors.text)
            Text(tr("Sign in", "Вход"), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Mas.colors.text)
            OutlinedTextField(
                value = email, onValueChange = { email = it }, label = { Text(tr("Email", "Эл. почта")) },
                enabled = !state.loading, singleLine = true, isError = submitted && !emailValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                colors = masTextFieldColors(), modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = password, onValueChange = { password = it }, label = { Text(tr("Password", "Пароль")) },
                enabled = !state.loading, singleLine = true, isError = submitted && !passwordValid,
                supportingText = { Text(tr("At least 8 characters", "Минимум 8 символов")) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                visualTransformation = PasswordVisualTransformation(), colors = masTextFieldColors(), modifier = Modifier.fillMaxWidth()
            )
            if (sessionExpired) Text(tr("Your session expired. Please sign in again.", "Сессия истекла. Войдите повторно."), color = Mas.colors.textMuted)
            state.error?.let { Text(it.text(LocalEnglish.current), color = MaterialTheme.colorScheme.error) }
            PrimaryButton(if (state.loading) tr("Signing in…", "Вход…") else tr("Sign in", "Войти"), enabled = !state.loading, onClick = {
                submitted = true
                if (emailValid && passwordValid) onLogin(email.trim(), password)
            })
            TextButton(onClick = onRegister, enabled = !state.loading) { Text(tr("Create account", "Создать аккаунт"), color = Mas.colors.accent) }
        }
    }
}
