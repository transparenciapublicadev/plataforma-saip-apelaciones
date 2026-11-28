package com.gestion.misaip

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.gestion.misaip.config.AppRolePolicy
import com.gestion.misaip.core.domain.model.TipoUsuario
import com.gestion.misaip.core.domain.usecase.auth.GetUsuarioActualUseCase
import com.gestion.misaip.navigation.*
import com.gestion.misaip.ui.screen.*
import com.gestion.misaip.ui.theme.MiSAIPTheme
import com.google.firebase.messaging.FirebaseMessaging
import com.gestion.misaip.messaging.PushTokenSyncCoordinator
import org.koin.android.ext.android.inject
import org.koin.compose.koinInject

class MainActivity : ComponentActivity() {

    private val pushTokenSyncCoordinator: PushTokenSyncCoordinator by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // getToken sigue siendo el token de registro que usa el envío.
        // register()/onRegistered entregan el ID de instalación y desactivan esta API.
        val registro = @Suppress("DEPRECATION") FirebaseMessaging.getInstance().token
        registro.addOnCompleteListener { task ->
            if (task.isSuccessful) {
                val token = task.result
                if (token != null) {
                    pushTokenSyncCoordinator.registrarEnSegundoPlano(token)
                }
            } else {
                android.util.Log.e("MainActivity", "Error al obtener token FCM al arrancar", task.exception)
            }
        }

        enableEdgeToEdge()
        setContent {
            MiSAIPTheme {
                MiSAIPNavigation(
                    deepLinkExpediente = intent?.getStringExtra("EXPEDIENTE"),
                    deepLinkTipo = intent?.getStringExtra("TIPO_NOTIFICACION")
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
    }
}

@Composable
fun MiSAIPNavigation(
    deepLinkExpediente: String? = null,
    deepLinkTipo: String? = null
) {
    val backStack = rememberNavBackStack(Splash)
    var welcomeMessage by remember { mutableStateOf<String?>(null) }
    var mensajeAcceso by remember { mutableStateOf<String?>(null) }
    val getUsuarioActual: GetUsuarioActualUseCase = koinInject()
    val usuarioActual by getUsuarioActual().collectAsStateWithLifecycle(initialValue = null)
    var huboSesion by remember { mutableStateOf(false) }

    LaunchedEffect(usuarioActual) {
        if (usuarioActual != null) {
            huboSesion = true
            return@LaunchedEffect
        }
        if (!huboSesion || esRutaPublica(backStack.lastOrNull())) {
            return@LaunchedEffect
        }
        backStack.clear()
        backStack.add(Login)
    }

    fun navigateAfterAuth(tipoUsuario: TipoUsuario) {
        if (!AppRolePolicy.isRoleAllowed(tipoUsuario)) {
            backStack.clear()
            backStack.add(Login)
            return
        }
        backStack.clear()
        backStack.add(dashboardRouteForRole(tipoUsuario))
        if (!deepLinkExpediente.isNullOrBlank()) {
            backStack.add(RequestDetail(deepLinkExpediente, deepLinkTipo ?: "SAIP"))
        }
    }

    NavDisplay(
        backStack = backStack,
        onBack = { backStack.removeLastOrNull() },
        entryProvider = entryProvider {
            entry<Splash> {
                SplashScreen(
                    onNavigateToLogin = {
                        backStack.clear()
                        backStack.add(Login)
                    },
                    onNavigateToOnboarding = {
                        backStack.clear()
                        backStack.add(Onboarding)
                    },
                    onNavigateToDashboard = { tipoUsuario ->
                        navigateAfterAuth(tipoUsuario)
                    }
                )
            }

            entry<Onboarding> {
                OnboardingScreen(
                    onOnboardingComplete = {
                        backStack.clear()
                        backStack.add(Login)
                    }
                )
            }

            entry<Login> {
                LoginScreen(
                    mensajeInicial = mensajeAcceso,
                    onMensajeMostrado = { mensajeAcceso = null },
                    onLoginSuccess = { tipoUsuario, _, _, nombreUsuario ->
                        welcomeMessage = "¡Bienvenido $nombreUsuario!"
                        val role = runCatching { TipoUsuario.valueOf(tipoUsuario) }
                            .getOrDefault(TipoUsuario.CIUDADANO)
                        navigateAfterAuth(role)
                    },
                    onNavigateToRegister = {
                        backStack.add(Register)
                    }
                )
            }

            entry<Register> {
                if (AppRolePolicy.allowsPublicRegistration) {
                    RegisterScreen(
                        onNavigateBack = { backStack.removeLastOrNull() },
                        onCuentaCreada = {
                            mensajeAcceso = "Cuenta creada. Inicia sesión para continuar."
                            backStack.clear()
                            backStack.add(Login)
                        }
                    )
                } else {
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        backStack.clear()
                        backStack.add(Login)
                    }
                }
            }

            entry<CitizenDashboard> {
                CitizenDashboardScreen(
                    onNavigateToDetail = { expediente, tipo ->
                        backStack.add(RequestDetail(expediente, tipo))
                    },
                    onNavigateToSAIPForm = {
                        backStack.add(SAIPForm())
                    },
                    onNavigateToAppealForm = {
                        backStack.add(AppealForm())
                    },
                    onNavigateToLogin = {
                        backStack.clear()
                        backStack.add(Login)
                    },
                    welcomeMessage = welcomeMessage,
                    onWelcomeShown = { welcomeMessage = null }
                )
            }

            entry<EntityDashboard> {
                EntityDashboardScreen(
                    onNavigateToDetail = { expediente, tipo ->
                        backStack.add(RequestDetail(expediente, tipo))
                    },
                    onNavigateToLogin = {
                        backStack.clear()
                        backStack.add(Login)
                    },
                    welcomeMessage = welcomeMessage,
                    onWelcomeShown = { welcomeMessage = null }
                )
            }

            entry<TTAIPDashboard> {
                TTAIPDashboardScreen(
                    onNavigateToDetail = { expediente, tipo ->
                        backStack.add(RequestDetail(expediente, tipo))
                    },
                    onNavigateToLogin = {
                        backStack.clear()
                        backStack.add(Login)
                    },
                    welcomeMessage = welcomeMessage,
                    onWelcomeShown = { welcomeMessage = null }
                )
            }

            entry<AdminDashboard> {
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    backStack.clear()
                    backStack.add(Login)
                }
            }

            entry<RequestDetail> { key ->
                RequestDetailScreen(
                    expediente = key.expediente,
                    tipo = key.tipo,
                    onNavigateBack = { backStack.removeLastOrNull() },
                    onNavigateToAppeal = { expedienteSAIP ->
                        backStack.add(AppealForm(expedienteSAIP))
                    }
                )
            }

            entry<SAIPForm> {
                SAIPFormScreen(
                    onNavigateBack = { backStack.removeLastOrNull() },
                    onSolicitudCreada = { expediente ->
                        welcomeMessage = "Solicitud $expediente creada exitosamente"
                        backStack.removeLastOrNull()
                    }
                )
            }

            entry<AppealForm> { key ->
                AppealFormScreen(
                    expedienteSAIP = key.expedienteSAIP.ifBlank { null },
                    onNavigateBack = { backStack.removeLastOrNull() }
                )
            }

            entry<Notifications> {
                NotificationsScreen(
                    onNavigateBack = { backStack.removeLastOrNull() },
                    onNavigateToDetail = { expediente, tipo ->
                        backStack.add(RequestDetail(expediente, tipo))
                    }
                )
            }

            entry<Profile> {
                ProfileScreen(
                    onNavigateBack = { backStack.removeLastOrNull() },
                    onNavigateToLogin = {
                        backStack.clear()
                        backStack.add(Login)
                    }
                )
            }
        }
    )
}

private fun esRutaPublica(ruta: NavKey?): Boolean {
    return ruta is Splash || ruta is Login || ruta is Onboarding || ruta is Register
}

private fun dashboardRouteForRole(tipoUsuario: TipoUsuario): NavKey = when (tipoUsuario) {
    TipoUsuario.CIUDADANO -> CitizenDashboard
    TipoUsuario.FUNCIONARIO -> EntityDashboard
    TipoUsuario.TTAIP -> TTAIPDashboard
    TipoUsuario.ADMIN -> Login
}
