package com.gestion.misaip.core.network.di

import com.gestion.misaip.core.network.api.ApelacionApiService
import com.gestion.misaip.core.network.api.AuthApiService
import com.gestion.misaip.core.network.api.EntidadApiService
import com.gestion.misaip.core.network.api.DispositivoPushApiService
import com.gestion.misaip.core.network.api.DocumentoApiService
import com.gestion.misaip.core.network.api.RespuestaApiService
import com.gestion.misaip.core.network.api.SolicitudApiService
import com.gestion.misaip.core.network.api.TTAIPApiService
import com.gestion.misaip.core.network.datasource.ApelacionRemoteDataSource
import com.gestion.misaip.core.network.datasource.ApelacionRestDataSource
import com.gestion.misaip.core.network.datasource.EntidadPublicaRemoteDataSource
import com.gestion.misaip.core.network.datasource.EntidadPublicaRestDataSource
import com.gestion.misaip.core.network.datasource.DispositivoPushRemoteDataSource
import com.gestion.misaip.core.network.datasource.DispositivoPushRestDataSource
import com.gestion.misaip.core.network.datasource.DocumentoRemoteDataSource
import com.gestion.misaip.core.network.datasource.DocumentoRestDataSource
import com.gestion.misaip.core.network.datasource.ExpedienteTtaipRemoteDataSource
import com.gestion.misaip.core.network.datasource.ExpedienteTtaipRestDataSource
import com.gestion.misaip.core.network.datasource.SolicitudRemoteDataSource
import com.gestion.misaip.core.network.datasource.SolicitudRestDataSource
import com.gestion.misaip.core.network.datasource.TokenStorage
import com.gestion.misaip.core.network.datasource.UsuarioRemoteDataSource
import com.gestion.misaip.core.network.datasource.UsuarioRestDataSource
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import org.koin.dsl.module
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

private val PUBLIC_AUTH_PATHS = setOf(
    "/api/auth/login",
    "/api/auth/registro",
    "/api/auth/verificar-dni",
    "/api/auth/verificar-email"
)

/**
 * Módulo Koin para la Capa de Red (REST API — Spring Boot Backend).
 *
 * Provee Retrofit, OkHttp y los DataSources que consumen el backend REST.
 * El backend Spring Boot + JWT es la unica fuente remota de datos; Firebase se
 * conserva solo para Cloud Messaging en el modulo app.
 *
 * @param baseUrl URL base del backend. Debug usa el emulador; release usa la API publicada.
 * @param enableHttpLogging Trazas HTTP básicas solo en debug. Nunca bodies ni headers.
 * @param onUnauthorized Limpia token y caché ante 401 de una ruta autenticada. Un 403 no entra aquí.
 */
fun restNetworkModule(
    baseUrl: String,
    enableHttpLogging: Boolean = false,
    rolAdmitido: String,
    onUnauthorized: () -> Unit = {}
) = module {

    // ===========================================
    // JSON Serialization
    // ===========================================

    single {
        Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }
    }

    // ===========================================
    // OkHttp
    // ===========================================

    single {
        val tokenStorage: TokenStorage = get()
        val builder = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor { chain ->
                val original = chain.request()
                val path = original.url.encodedPath
                // El perfil /api/auth/me/{id} requiere JWT; solo se excluyen rutas publicas.
                val token = if (path !in PUBLIC_AUTH_PATHS) tokenStorage.getToken() else null
                val request = if (token != null) {
                    original.newBuilder()
                        .header("Authorization", "Bearer $token")
                        .build()
                } else {
                    original
                }
                val response = chain.proceed(request)
                if (response.code == 401 && path !in PUBLIC_AUTH_PATHS) {
                    try {
                        onUnauthorized()
                    } catch (_: Exception) {
                        // La respuesta 401 sigue su curso aunque la limpieza local falle.
                    }
                }
                response
            }

        if (enableHttpLogging) {
            builder.addInterceptor(
                HttpLoggingInterceptor().apply {
                    // No registrar bodies ni headers: pueden contener passwords o JWT.
                    level = HttpLoggingInterceptor.Level.BASIC
                }
            )
        }

        builder.build()
    }

    // ===========================================
    // Retrofit
    // ===========================================

    single {
        val json: Json = get()
        val client: OkHttpClient = get()
        Retrofit.Builder()
            .baseUrl(baseUrl)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
    }

    // ===========================================
    // API Services (Retrofit)
    // ===========================================

    single<AuthApiService> { get<Retrofit>().create(AuthApiService::class.java) }
    single<SolicitudApiService> { get<Retrofit>().create(SolicitudApiService::class.java) }
    single<ApelacionApiService> { get<Retrofit>().create(ApelacionApiService::class.java) }
    single<EntidadApiService> { get<Retrofit>().create(EntidadApiService::class.java) }
    single<TTAIPApiService> { get<Retrofit>().create(TTAIPApiService::class.java) }
    single<DispositivoPushApiService> { get<Retrofit>().create(DispositivoPushApiService::class.java) }
    single<DocumentoApiService> { get<Retrofit>().create(DocumentoApiService::class.java) }
    single<RespuestaApiService> { get<Retrofit>().create(RespuestaApiService::class.java) }

    // ===========================================
    // DATA SOURCES REMOTOS (REST)
    // ===========================================

    single<UsuarioRemoteDataSource> {
        UsuarioRestDataSource(
            authApi = get(),
            tokenStorage = get(),
            rolAdmitido = rolAdmitido,
            logDiagnostics = enableHttpLogging
        )
    }

    single<SolicitudRemoteDataSource> {
        SolicitudRestDataSource(
            solicitudApi = get(),
            respuestaApi = get(),
            tokenStorage = get(),
            json = get()
        )
    }

    single<ApelacionRemoteDataSource> {
        ApelacionRestDataSource(
            apelacionApi = get(),
            ttaipApi = get(),
            tokenStorage = get(),
            json = get()
        )
    }

    single<EntidadPublicaRemoteDataSource> {
        EntidadPublicaRestDataSource(entidadApi = get())
    }

    single<ExpedienteTtaipRemoteDataSource> {
        ExpedienteTtaipRestDataSource(apelacionApi = get(), ttaipApi = get(), json = get())
    }

    single<DispositivoPushRemoteDataSource> {
        DispositivoPushRestDataSource(api = get(), json = get())
    }

    single<DocumentoRemoteDataSource> {
        DocumentoRestDataSource(api = get(), json = get())
    }
}
