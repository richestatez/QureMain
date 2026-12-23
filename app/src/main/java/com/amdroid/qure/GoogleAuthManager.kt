package com.amdroid.qure

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import com.google.android.libraries.identity.googleid.GetGoogleIdOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.tasks.await

class GoogleAuthManager(context: Context) {
    private val appContext = context.applicationContext
    private val credentialManager = CredentialManager.create(appContext)
    private val firebaseAuth = FirebaseAuth.getInstance()

    suspend fun signIn(activityContext: Context): String {
        val webClientIdResource = appContext.resources.getIdentifier(
            "default_web_client_id",
            "string",
            appContext.packageName
        )
        val webClientId = if (webClientIdResource == 0) "" else appContext.getString(webClientIdResource)
        require(webClientId.isNotBlank()) {
            "Missing default_web_client_id. Add Firebase google-services.json."
        }

        val googleOption = GetGoogleIdOption.Builder()
            .setServerClientId(webClientId)
            .setFilterByAuthorizedAccounts(false)
            .setAutoSelectEnabled(false)
            .build()

        val request = GetCredentialRequest.Builder()
            .addCredentialOption(googleOption)
            .build()

        val result = try {
            credentialManager.getCredential(activityContext, request)
        } catch (e: GetCredentialException) {
            throw IllegalStateException("Google account selection was cancelled or failed.", e)
        }

        val googleCredential = GoogleIdTokenCredential.createFrom(result.credential.data)
        val firebaseCredential = GoogleAuthProvider.getCredential(
            googleCredential.idToken,
            null
        )
        val authResult = firebaseAuth.signInWithCredential(firebaseCredential).await()
        val user = authResult.user ?: error("Firebase sign-in returned no user")
        return user.getIdToken(true).await().token
            ?: error("Could not obtain Firebase ID token")
    }

    suspend fun freshFirebaseIdToken(): String {
        val user = firebaseAuth.currentUser ?: error("Not signed in")
        return user.getIdToken(true).await().token
            ?: error("Could not obtain Firebase ID token")
    }

    fun isSignedIn(): Boolean = firebaseAuth.currentUser != null

    fun signOut() {
        firebaseAuth.signOut()
    }
}
