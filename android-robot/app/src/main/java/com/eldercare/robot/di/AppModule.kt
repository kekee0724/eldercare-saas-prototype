package com.eldercare.robot.di

import android.content.Context
import androidx.room.Room
import com.eldercare.robot.data.ApiConstants
import com.eldercare.robot.data.ApiService
import com.eldercare.robot.data.AuthInterceptor
import com.eldercare.robot.data.HealthRepository
import com.eldercare.robot.data.TokenStore
import com.eldercare.robot.data.VoiceRepository
import com.eldercare.robot.data.db.HealthDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideTokenStore(@ApplicationContext context: Context): TokenStore = TokenStore(context)

    @Provides
    @Singleton
    fun provideAuthInterceptor(tokenStore: TokenStore): AuthInterceptor = AuthInterceptor(tokenStore)

    @Provides
    @Singleton
    fun provideOkHttpClient(authInterceptor: AuthInterceptor): OkHttpClient = OkHttpClient.Builder()
        .addInterceptor(authInterceptor)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient): Retrofit = Retrofit.Builder()
        .baseUrl(ApiConstants.BASE_URL)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    @Provides
    @Singleton
    fun provideApiService(retrofit: Retrofit): ApiService = retrofit.create(ApiService::class.java)

    @Provides
    @Singleton
    fun provideHealthDatabase(@ApplicationContext context: Context): HealthDatabase =
        Room.databaseBuilder(context, HealthDatabase::class.java, "eldercare_health_cache.db").build()

    @Provides
    @Singleton
    fun provideHealthRepository(api: ApiService, db: HealthDatabase): HealthRepository =
        HealthRepository(api, db)

    @Provides
    @Singleton
    fun provideVoiceRepository(api: ApiService, db: HealthDatabase): VoiceRepository =
        VoiceRepository(api, db)
}
