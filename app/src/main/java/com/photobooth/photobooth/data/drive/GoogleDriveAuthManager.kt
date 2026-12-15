@file:Suppress("DEPRECATION")

package com.photobooth.photobooth.data.drive

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import com.google.android.gms.auth.GoogleAuthUtil
import com.google.android.gms.auth.UserRecoverableAuthException
import com.google.android.gms.auth.api.signin.GoogleSignIn
import com.google.android.gms.auth.api.signin.GoogleSignInOptions
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.IOException
import java.security.MessageDigest
import kotlin.coroutines.resume

sealed interface DriveTokenResult {
    data class Success(val token: String) : DriveTokenResult
    data object AuthRequired : DriveTokenResult
    data class TransientError(val cause: Throwable) : DriveTokenResult
}

class DriveSignInException(
    val statusCode: Int?,
    val scopeMissing: Boolean = false,
    message: String
) : Exception(message)

/**
 * Handles Google Sign-In + Google Drive OAuth 2.0 scope authorization
 * (`https://www.googleapis.com/auth/drive.file`) without bundling any secret credentials.
 */
class GoogleDriveAuthManager(private val context: Context) {

    private val driveScope = Scope(DRIVE_FILE_SCOPE)

    private val signInOptions: GoogleSignInOptions by lazy {
        GoogleSignInOptions.Builder(GoogleSignInOptions.DEFAULT_SIGN_IN)
            .requestEmail()
            .requestScopes(driveScope)
            .build()
    }

    fun getAppPackageName(): String = context.packageName

    fun getSigningSha1Fingerprint(): String? {
        return runCatching {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                val signingInfo = info.signingInfo ?: return null
                if (signingInfo.hasMultipleSigners()) {
                    signingInfo.apkContentsSigners
                } else {
                    signingInfo.signingCertificateHistory
                }
            } else {
                pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return null
            val digest = MessageDigest.getInstance("SHA-1").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        }.getOrNull()
    }

    fun buildSignInIntent(): Intent {
        return GoogleSignIn.getClient(context, signInOptions).signInIntent
    }

    fun handleSignInResult(data: Intent?): Result<String> {
        return try {
            val task = GoogleSignIn.getSignedInAccountFromIntent(data)
            val account = task.getResult(ApiException::class.java)
            if (!GoogleSignIn.hasPermissions(account, driveScope)) {
                Result.failure(
                    DriveSignInException(
                        statusCode = null,
                        scopeMissing = true,
                        message = "Google Drive permission was not granted"
                    )
                )
            } else {
                val email = account.email ?: account.account?.name
                if (email.isNullOrBlank()) {
                    Result.failure(
                        DriveSignInException(
                            statusCode = null,
                            message = "Signed-in Google account has no email"
                        )
                    )
                } else {
                    Result.success(email)
                }
            }
        } catch (api: ApiException) {
            Result.failure(
                DriveSignInException(
                    statusCode = api.statusCode,
                    message = api.localizedMessage ?: "Google Sign-In failed (${api.statusCode})"
                )
            )
        } catch (t: Throwable) {
            Result.failure(
                DriveSignInException(
                    statusCode = null,
                    message = t.localizedMessage ?: "Google Sign-In failed"
                )
            )
        }
    }

    fun getConnectedEmail(): String? {
        val account = GoogleSignIn.getLastSignedInAccount(context) ?: return null
        if (!GoogleSignIn.hasPermissions(account, driveScope)) return null
        return account.email ?: account.account?.name
    }

    suspend fun getAccessToken(): DriveTokenResult = withContext(Dispatchers.IO) {
        val account = GoogleSignIn.getLastSignedInAccount(context)
        val androidAccount = account?.account
        if (account == null || androidAccount == null || !GoogleSignIn.hasPermissions(account, driveScope)) {
            return@withContext DriveTokenResult.AuthRequired
        }

        try {
            val token = GoogleAuthUtil.getToken(
                context,
                androidAccount,
                "oauth2:$DRIVE_FILE_SCOPE"
            )
            DriveTokenResult.Success(token)
        } catch (_: UserRecoverableAuthException) {
            DriveTokenResult.AuthRequired
        } catch (io: IOException) {
            DriveTokenResult.TransientError(io)
        } catch (_: Throwable) {
            DriveTokenResult.AuthRequired
        }
    }

    suspend fun invalidateToken(token: String) = withContext(Dispatchers.IO) {
        runCatching { GoogleAuthUtil.clearToken(context, token) }
    }

    suspend fun signOut() {
        val client = GoogleSignIn.getClient(context, signInOptions)
        suspendCancellableCoroutine { cont ->
            client.signOut().addOnCompleteListener {
                if (cont.isActive) cont.resume(Unit)
            }
        }
    }

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
    }
}
