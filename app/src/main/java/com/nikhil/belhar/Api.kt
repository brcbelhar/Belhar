package com.nikhil.belhar

import com.google.gson.annotations.SerializedName
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

data class GitHubVersionConfig(
    @SerializedName("latest_version_code") val latestVersionCode: Int = 1,
    @SerializedName("latest_version_name") val latestVersionName: String = "1.0",
    @SerializedName("min_version_code") val minVersionCode: Int = 1,
    @SerializedName("force_update") val forceUpdate: Boolean = false,
    @SerializedName("apk_url") val apkUrl: String = "",
    @SerializedName("update_title") val updateTitle: String? = null,
    @SerializedName("update_message") val updateMessage: String? = null,
    @SerializedName("release_notes") val releaseNotes: String? = null
)

data class AppUpdateInfo(
    val latestVersionCode: Int = 1,
    val latestVersionName: String = "1.0",
    val minRequiredVersionCode: Int = 1,
    val forceUpdate: Boolean = false,
    val apkUrl: String = "",
    val updateTitle: String = "Mandatory App Update Required",
    val updateMessage: String = "A new required version of Belhar App is available. Please update to continue using the application.",
    val releaseNotes: String = ""
)

data class ApiResponse(
    val RESULT: String,
    val MESSAGE: String? = null,
    val STATUS: String? = null,
    val ID: String? = null,
    val ALL_DATA: List<List<Any>> = emptyList()
)

interface BelharApiService {
    @GET("exec?action=read_teacher")
    suspend fun fetchTeachers(): ApiResponse

    @GET("exec?action=read_not_teacher")
    suspend fun fetchExclamationTeachers(): ApiResponse

    @GET("exec?action=read_private")
    suspend fun fetchPrivateTeachers(): ApiResponse

    @GET("exec?action=read_school")
    suspend fun fetchSchools(): ApiResponse

    @GET("exec?action=read_private_school")
    suspend fun fetchPrivateSchools(): ApiResponse

    @GET("exec?action=read_cluster")
    suspend fun fetchClusters(): ApiResponse

    @POST("exec?action=add_teacher")
    suspend fun addTeacher(
        @Query("code") code: String,
        @Query("name") name: String,
        @Query("mobile") mobile: Long,
        @Query("school") school: String,
        @Query("udise") udise: String,
        @Query("type") type: String,
        @Query("head") head: String,
        @Query("date") date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    ): ApiResponse

    @POST("exec?action=add_not_teacher")
    suspend fun addNotTeacher(
        @Query("code") code: String,
        @Query("name") name: String,
        @Query("mobile") mobile: Long,
        @Query("school") school: String,
        @Query("udise") udise: String,
        @Query("type") type: String,
        @Query("head") head: String,
        @Query("date") date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    ): ApiResponse

    @POST("exec?action=add_private")
    suspend fun addPrivateTeacher(
        @Query("code") code: String,
        @Query("name") name: String,
        @Query("mobile") mobile: Long,
        @Query("school") school: String,
        @Query("udise") udise: String,
        @Query("type") type: String,
        @Query("head") head: String,
        @Query("date") date: String = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
    ): ApiResponse

    @POST("exec?action=update_teacher")
    suspend fun updateTeacher(
        @Query("code") code: String,
        @Query("id") id: String,
        @Query("name") name: String,
        @Query("mobile") mobile: Long,
        @Query("school") school: String,
        @Query("udise") udise: String,
        @Query("type") type: String,
        @Query("head") head: String
    ): ApiResponse

    @POST("exec?action=update_not_teacher")
    suspend fun updateNotTeacher(
        @Query("code") code: String,
        @Query("id") id: String,
        @Query("name") name: String,
        @Query("mobile") mobile: Long,
        @Query("school") school: String,
        @Query("udise") udise: String,
        @Query("type") type: String,
        @Query("head") head: String
    ): ApiResponse

    @POST("exec?action=update_private")
    suspend fun updatePrivateTeacher(
        @Query("code") code: String,
        @Query("id") id: String,
        @Query("name") name: String,
        @Query("mobile") mobile: Long,
        @Query("school") school: String,
        @Query("udise") udise: String,
        @Query("type") type: String,
        @Query("head") head: String
    ): ApiResponse

    @POST("exec?action=delete_teacher")
    suspend fun deleteTeacher(
        @Query("code") code: String,
        @Query("id") id: String
    ): ApiResponse

    @POST("exec?action=delete_not_teacher")
    suspend fun deleteNotTeacher(
        @Query("code") code: String,
        @Query("id") id: String
    ): ApiResponse

    @POST("exec?action=delete_private")
    suspend fun deletePrivateTeacher(
        @Query("code") code: String,
        @Query("id") id: String
    ): ApiResponse

    @POST("exec?action=update_cluster")
    suspend fun updateCluster(
        @Query("security_code") securityCode: String,
        @Query("code") clusterCode: String,
        @Query("tagged") taggedUdise: String
    ): ApiResponse
}

object Api {
    private const val BASE_URL = "https://script.google.com/macros/s/AKfycbxDIUSzGX5muQndsREPJyE55kysU_U3G3f0wL8xDDzjtBS4OM3ZdNml9k0nd_OLUemJ/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    val service: BelharApiService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(BelharApiService::class.java)
    }

    // Helper to format numeric IDs consistently as plain strings
    fun formatId(idObj: Any?): String {
        if (idObj == null) return ""
        val str = idObj.toString().trim()
        if (str.isEmpty()) return ""
        
        return try {
            // Use BigDecimal to handle scientific notation precisely
            val plain = java.math.BigDecimal(str).stripTrailingZeros().toPlainString()
            if (plain.contains('.')) {
                plain.replace(Regex("\\.0+$"), "")
            } else {
                plain
            }
        } catch (e: Exception) {
            // Fallback for non-numeric strings
            str.replace(Regex("\\.0+$"), "")
        }
    }
}

interface GitHubVersionService {
    @GET("brcbelhar/Belhar/master/update/version.json")
    suspend fun fetchVersionConfigMaster(): GitHubVersionConfig

    @GET("brcbelhar/Belhar/main/update/version.json")
    suspend fun fetchVersionConfigMain(): GitHubVersionConfig
}

object GitHubApi {
    private const val BASE_URL = "https://raw.githubusercontent.com/"

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    val service: GitHubVersionService by lazy {
        Retrofit.Builder()
            .baseUrl(BASE_URL)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(GitHubVersionService::class.java)
    }
}
