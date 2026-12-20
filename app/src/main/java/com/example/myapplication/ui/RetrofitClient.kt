package com.example.myapplication.ui

import com.example.myapplication.App
import com.example.myapplication.SesionManager
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit

object RetrofitClient {

    private const val BASE_URL = "https://actecnhology.com/api/"

    // El log completo incluye contraseñas (login) y tokens: solo en builds debug
    private val loggingInterceptor = HttpLoggingInterceptor().apply {
        level = if (App.esDebug) HttpLoggingInterceptor.Level.BODY else HttpLoggingInterceptor.Level.NONE
    }

    private val okHttpClient = OkHttpClient.Builder()
        .addInterceptor(loggingInterceptor)
        .addInterceptor { chain ->
            val builder = chain.request().newBuilder()
                .addHeader("Accept", "application/json")
                .addHeader("Content-Type", "application/json")

            // Sesión iniciada: el backend identifica al usuario por este token
            SesionManager.token?.let { builder.header("Authorization", "Bearer $it") }

            val response = chain.proceed(builder.build())

            // 401 = token vencido o revocado → volver al login.
            // En auth/login un 401 significa usuario o contraseña incorrectos, no sesión vencida.
            val esLogin = chain.request().url.encodedPath.endsWith("/auth/login")
            if (response.code == 401 && !esLogin) {
                SesionManager.sesionVencida()
            }
            response
        }
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build()

    val api: ApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(ApiService::class.java)
    }
}
