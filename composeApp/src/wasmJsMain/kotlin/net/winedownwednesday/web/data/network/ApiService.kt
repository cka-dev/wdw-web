package net.winedownwednesday.web.data.network

import net.winedownwednesday.web.data.AboutItem
import net.winedownwednesday.web.data.Episode
import net.winedownwednesday.web.data.Event
import net.winedownwednesday.web.data.Member
import net.winedownwednesday.web.data.Wine
import net.winedownwednesday.web.data.models.AuthenticationResponse
import net.winedownwednesday.web.data.models.ChangePasswordRequest
import net.winedownwednesday.web.data.models.EmailPasswordRequest
import net.winedownwednesday.web.data.models.FcmInstanceRegistrationRequest
import net.winedownwednesday.web.data.models.FirebaseAuthResponse
import net.winedownwednesday.web.data.models.PublicKeyCredentialCreationOptions
import net.winedownwednesday.web.data.models.PublicKeyCredentialRequestOptions
import net.winedownwednesday.web.data.models.RSVPRequest
import net.winedownwednesday.web.data.models.RegistrationResponse
import net.winedownwednesday.web.data.models.UserProfileData
import net.winedownwednesday.web.data.models.FeaturedWinesResponse
import net.winedownwednesday.web.data.models.BlogPostsResponse
import net.winedownwednesday.web.data.models.BlogPost
import net.winedownwednesday.web.data.models.InitialDataResponse

interface ApiService {

    suspend fun fetchInitialData(): InitialDataResponse?

    suspend fun fetchEpisodes(): List<Episode>?

    suspend fun fetchBlogPosts(): BlogPostsResponse?

    suspend fun fetchAboutItems(): List<AboutItem>

    suspend fun fetchWines(): List<Wine>?

    suspend fun fetchFeaturedWines(): FeaturedWinesResponse?

    suspend fun fetchMembers(): List<Member>?

    suspend fun fetchEvents(): List<Event>?

    suspend fun fetchMemberSpotlight(): List<Member>

    suspend fun postRSVP(rsvp: RSVPRequest): Boolean

    suspend fun generatePasskeyRegistrationOptions(email: String):
            ApiResult<PublicKeyCredentialCreationOptions>

    suspend fun verifyPasskeyRegistration(
        credential: RegistrationResponse,
        email: String,
    ): Boolean

    suspend fun generatePasskeyAuthenticationOptions(email: String):
            ApiResult<PublicKeyCredentialRequestOptions>

    suspend fun verifyPasskeyAuthentication(
        credential: AuthenticationResponse,
        email: String,
    ): Boolean

    suspend fun fetchUserProfile(userEmail: String): UserProfileData?

    suspend fun updateProfile(profileData: UserProfileData): Boolean

    suspend fun addRsvpToEvent(rsvp: RSVPRequest): Boolean

    suspend fun cancelRsvp(eventId: Long, email: String): Boolean

    suspend fun registerFcmInstanceId(request: FcmInstanceRegistrationRequest): Boolean

    suspend fun unRegisterFcmInstanceId(request: FcmInstanceRegistrationRequest): Boolean

    suspend fun sendEmailVerification(email: String): Boolean

    suspend fun verifyPasskeyRegistrationWithToken(
        credential: RegistrationResponse, email: String
    ): ApiResult<FirebaseAuthResponse>

    suspend fun verifyPasskeyAuthenticationWithToken(
        credential: AuthenticationResponse, email: String
    ): ApiResult<FirebaseAuthResponse>

    suspend fun registerWithEmailPassword(request: EmailPasswordRequest): ApiResult<FirebaseAuthResponse>

    suspend fun signInWithEmailPassword(request: EmailPasswordRequest): ApiResult<FirebaseAuthResponse>

    suspend fun linkPasswordToAccount(request: EmailPasswordRequest): Boolean

    suspend fun changePassword(request: ChangePasswordRequest): Boolean

    suspend fun sendPasswordResetEmail(email: String): Boolean
    suspend fun fetchStreamToken(): ApiResult<net.winedownwednesday.web.data.models.StreamTokenResponse>

    // Moderation
    suspend fun blockUser(targetEmail: String): Boolean
    suspend fun unblockUser(targetEmail: String): Boolean
    suspend fun flagUser(targetEmail: String, reason: String?, category: String): Boolean
    suspend fun flagMessage(messageId: String, reason: String?, category: String): Boolean
    suspend fun getBlockedUsers(): List<String>
    suspend fun deleteAccount(confirmPhrase: String): Boolean

    // Wine Reviews
    suspend fun getWineReviews(wineId: Long): net.winedownwednesday.web.data.models.WineReviewsResponse?
    suspend fun getMyWineReview(wineId: Long): net.winedownwednesday.web.data.models.WineReview?
    suspend fun submitWineReview(request: net.winedownwednesday.web.data.models.SubmitReviewRequest): Boolean
    suspend fun deleteMyWineReview(wineId: Long): Boolean
    suspend fun flagWineReview(request: net.winedownwednesday.web.data.models.FlagReviewRequest): Boolean

    // Passkey Management
    suspend fun getPasskeys(): ApiResult<net.winedownwednesday.web.data.models.PasskeysResponse>
    suspend fun deletePasskey(credentialId: String): ApiResult<net.winedownwednesday.web.data.models.DeletePasskeyResponse>
    suspend fun renamePasskey(credentialId: String, label: String): ApiResult<Unit>

}