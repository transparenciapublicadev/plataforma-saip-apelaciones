package com.gestion.misaip.ui.screen

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextObfuscationMode
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gestion.misaip.presentation.viewmodel.RegisterEvent
import com.gestion.misaip.presentation.viewmodel.RegisterUiState
import com.gestion.misaip.presentation.viewmodel.RegisterViewModel
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(
    onNavigateBack: () -> Unit,
    onCuentaCreada: () -> Unit,
    viewModel: RegisterViewModel = koinViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is RegisterEvent.ShowMessage -> snackbarHostState.showSnackbar(event.message)
                is RegisterEvent.NavigateToLogin -> onCuentaCreada()
                is RegisterEvent.NavigateBack -> onNavigateBack()
            }
        }
    }

    RegisterContent(
        uiState = uiState,
        snackbarHostState = snackbarHostState,
        onNavigateBack = onNavigateBack,
        onNombreChanged = viewModel::actualizarNombre,
        onDniChanged = viewModel::actualizarDni,
        onEmailChanged = viewModel::actualizarEmail,
        onTelefonoChanged = viewModel::actualizarTelefono,
        onDireccionChanged = viewModel::actualizarDireccion,
        onContrasenaChanged = viewModel::actualizarContrasena,
        onConfirmarContrasenaChanged = viewModel::actualizarConfirmarContrasena,
        onToggleContrasena = viewModel::toggleContrasenaVisible,
        onToggleTerminos = viewModel::toggleAceptaTerminos,
        onRegistrar = viewModel::registrar
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RegisterContent(
    uiState: RegisterUiState,
    snackbarHostState: SnackbarHostState,
    onNavigateBack: () -> Unit,
    onNombreChanged: (String) -> Unit,
    onDniChanged: (String) -> Unit,
    onEmailChanged: (String) -> Unit,
    onTelefonoChanged: (String) -> Unit,
    onDireccionChanged: (String) -> Unit,
    onContrasenaChanged: (String) -> Unit,
    onConfirmarContrasenaChanged: (String) -> Unit,
    onToggleContrasena: () -> Unit,
    onToggleTerminos: () -> Unit,
    onRegistrar: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    val contrasenaState = rememberSyncedTextFieldState(uiState.contrasena, onContrasenaChanged)
    val confirmarState = rememberSyncedTextFieldState(
        uiState.confirmarContrasena,
        onConfirmarContrasenaChanged
    )

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Registro de Ciudadano", fontWeight = FontWeight.Bold) },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                ),
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .padding(horizontal = 24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.nombre,
                onValueChange = onNombreChanged,
                label = { Text("Nombre completo") },
                isError = uiState.errorNombre != null,
                supportingText = uiState.errorNombre?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.dni,
                onValueChange = onDniChanged,
                label = { Text("DNI") },
                isError = uiState.errorDni != null,
                supportingText = uiState.errorDni?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.email,
                onValueChange = onEmailChanged,
                label = { Text("Correo electrónico") },
                isError = uiState.errorEmail != null,
                supportingText = uiState.errorEmail?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.telefono,
                onValueChange = onTelefonoChanged,
                label = { Text("Teléfono (opcional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = uiState.direccion,
                onValueChange = onDireccionChanged,
                label = { Text("Dirección (opcional)") },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { focusManager.moveFocus(FocusDirection.Down) }),
                singleLine = true,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedSecureTextField(
                state = contrasenaState,
                label = { Text("Contraseña") },
                isError = uiState.errorContrasena != null,
                supportingText = uiState.errorContrasena?.let { { Text(it) } },
                textObfuscationMode = if (uiState.contrasenaVisible) TextObfuscationMode.Visible
                                      else TextObfuscationMode.Hidden,
                trailingIcon = {
                    IconButton(onClick = onToggleContrasena) {
                        Icon(
                            if (uiState.contrasenaVisible) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = null
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (uiState.contrasenaVisible) KeyboardType.PasswordVisible
                                   else KeyboardType.Password,
                    imeAction = ImeAction.Next
                ),
                onKeyboardAction = { focusManager.moveFocus(FocusDirection.Down) },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedSecureTextField(
                state = confirmarState,
                label = { Text("Confirmar contraseña") },
                isError = uiState.errorConfirmarContrasena != null,
                supportingText = uiState.errorConfirmarContrasena?.let { { Text(it) } },
                textObfuscationMode = if (uiState.contrasenaVisible) TextObfuscationMode.Visible
                                      else TextObfuscationMode.Hidden,
                keyboardOptions = KeyboardOptions(
                    keyboardType = if (uiState.contrasenaVisible) KeyboardType.PasswordVisible
                                   else KeyboardType.Password,
                    imeAction = ImeAction.Done
                ),
                onKeyboardAction = { focusManager.clearFocus() },
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(16.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Checkbox(
                    checked = uiState.aceptaTerminos,
                    onCheckedChange = { onToggleTerminos() }
                )
                Text(
                    text = "Acepto los términos y condiciones",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }

            Spacer(modifier = Modifier.height(24.dp))

            Button(
                onClick = onRegistrar,
                enabled = !uiState.isLoading,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Registrarse", fontWeight = FontWeight.Bold)
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}
