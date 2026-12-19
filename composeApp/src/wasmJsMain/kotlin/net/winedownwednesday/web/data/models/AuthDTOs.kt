package net.winedownwednesday.web.data.models

import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonDecoder
import kotlinx.serialization.json.JsonEncoder
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.encodeToJsonElement
import net.winedownwednesday.web.BuildConfig

@Serializable
data class PublicKeyCredentialCreationOptions(
    val rp: RelyingParty,
    val user: User,
    val challenge: String,
    val pubKeyCredParams: List<PubKeyCredParam>,
    val timeout: Int? = 60000,
    val excludeCredentials: List<Credential>? = emptyList(),
    val authenticatorSelection: AuthenticatorSelectionCriteria = AuthenticatorSelectionCriteria(),
    val attestation: String? = "none",
    val extensions: Map<String, String>? = null,
) {
    @Serializable
    data class RelyingParty(
        val id: String,
        val name: String,
    )

    @Serializable
    data class User(
        val id: String,
        val name: String,
        val displayName: String,
    )

    @Serializable
    data class PubKeyCredParam(
        val type: String,
        val alg: Int,
    )

    @Serializable
    data class Credential(
        val id: ByteArray,
        val type: String,
        val transports: List<String>? = null,
    ) {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (other == null || this::class != other::class) return false

            other as Credential

            if (!id.contentEquals(other.id)) return false
            if (type != other.type) return false
            if (transports != other.transports) return false

            return true
        }

        override fun hashCode(): Int {
            var result = id.contentHashCode()
            result = 31 * result + type.hashCode()
            result = 31 * result + (transports?.hashCode() ?: 0)
            return result
        }
    }

    @Serializable
    data class AuthenticatorSelectionCriteria(
        val authenticatorAttachment: String? = null,
        val residentKey: String? = null,
        val userVerification: String? = null,
        val requireResidentKey: Boolean? = null,
    )
}

@Serializable
data class PublicKeyCredentialRequestOptions(
    val challenge: String,
    val timeout: Int? = 60000,
    val rpId: String,
    val allowCredentials: List<Credential>? = emptyList(),
    val userVerification: String? = null,
    val extensions: Map<String, String>? = null,
) {
    @Serializable
    data class Credential(
        val id: ByteArray,
        val type: String,
        val transports: List<String>? = null,
    )
}

@Serializable
data class AuthenticationResponse(
    val id: String,
    val rawId: String,
    val type: String,
    val response: ResponseData,
) {
    @Serializable
    data class ResponseData(
        val clientDataJSON: String,
        val authenticatorData: String,
        val signature: String,
        val userHandle: String? = null,
    )
}

@Serializable
data class RegistrationResponse(
    val id: String,
    val rawId: String,
    val type: String,
    val response: ResponseData,
) {
    @Serializable
    data class ResponseData(
        val clientDataJSON: String,
        val attestationObject: String,
    )
}

@Serializable
data class VerifyRegistrationRequest(
    val credential: RegistrationResponse,
    val email: String
)

@Serializable
data class VerifyAuthenticationRequest(
    val credential: AuthenticationResponse,
    val email: String
)

@Serializable
data class RegistrationOptionsRequest(
    val email: String,
    val platform: String = "web",
)

@Serializable
data class FirebaseAuthResponse(
    val token: String,
    val verified: Boolean? = null,
)

@Serializable
data class EmailPasswordRequest(
    val email: String,
    val password: String,
)

@Serializable
data class ChangePasswordRequest(
    val email: String,
    @SerialName("oldPassword")
    val oldPassword: String? = null,
    val newPassword: String,
)

@Serializable
data class UserProfileRequest(
    val email: String,
    val platform: String = "web",
    val appVersion: String = BuildConfig.VERSION,
)

/**
 * Dedicated outgoing wire DTO for `POST /updateUserProfile`.
 *
 * - Always serializes editable user fields (`name`, `email`, `phone`, `aboutMe`,
 *   `birthDate`, `profession`, `company`, `interests`, `favoriteWines`) with
 *   explicit JSON `null` on clears so the server's `!== undefined` checks honor clears.
 * - Omits optional payload fields (`profileImageBitmap`, `profileImageUrl`,
 *   `removeProfileImage`, `isOnboardingComplete`, `eventRsvps`,
 *   `notificationPreferences`) when `null` (and emits `removeProfileImage` ONLY when `true`).
 * - NEVER includes server-owned privilege/auth fields (`isVerified`, `isMember`,
 *   `hasPassword`, `hasPasskey`, `passkeyCount`, `passkeys`).
 */
@Serializable(with = UpdateUserProfileRequestSerializer::class)
data class UpdateUserProfileRequest(
    val name: String?,
    val email: String?,
    val phone: String?,
    val aboutMe: String?,
    val birthDate: String?,
    val profession: String?,
    val company: String?,
    val interests: List<String>?,
    val favoriteWines: List<String>?,
    val profileImageBitmap: String? = null,
    val profileImageUrl: String? = null,
    val removeProfileImage: Boolean? = null,
    val isOnboardingComplete: Boolean? = null,
    val eventRsvps: Map<Long, RSVPRequest>? = null,
    val notificationPreferences: NotificationPreferences? = null,
)

object UpdateUserProfileRequestSerializer : KSerializer<UpdateUserProfileRequest> {
    override val descriptor: SerialDescriptor = JsonObject.serializer().descriptor

    override fun serialize(encoder: Encoder, value: UpdateUserProfileRequest) {
        val jsonEncoder = encoder as? JsonEncoder
            ?: error("UpdateUserProfileRequestSerializer supports JSON only")
        val json = jsonEncoder.json
        val obj = buildJsonObject {
            put("name", value.name?.let(::JsonPrimitive) ?: JsonNull)
            put("email", value.email?.let(::JsonPrimitive) ?: JsonNull)
            put("phone", value.phone?.let(::JsonPrimitive) ?: JsonNull)
            put("aboutMe", value.aboutMe?.let(::JsonPrimitive) ?: JsonNull)
            put("birthDate", value.birthDate?.let(::JsonPrimitive) ?: JsonNull)
            put("profession", value.profession?.let(::JsonPrimitive) ?: JsonNull)
            put("company", value.company?.let(::JsonPrimitive) ?: JsonNull)
            put(
                "interests",
                value.interests?.let { list -> JsonArray(list.map(::JsonPrimitive)) } ?: JsonNull,
            )
            put(
                "favoriteWines",
                value.favoriteWines?.let { list -> JsonArray(list.map(::JsonPrimitive)) } ?: JsonNull,
            )
            value.profileImageBitmap?.let { put("profileImageBitmap", JsonPrimitive(it)) }
            value.profileImageUrl?.let { put("profileImageUrl", JsonPrimitive(it)) }
            if (value.removeProfileImage == true) {
                put("removeProfileImage", JsonPrimitive(true))
            }
            value.isOnboardingComplete?.let { put("isOnboardingComplete", JsonPrimitive(it)) }
            value.eventRsvps?.let { put("eventRsvps", json.encodeToJsonElement(it)) }
            value.notificationPreferences?.let {
                put("notificationPreferences", json.encodeToJsonElement(it))
            }
        }
        jsonEncoder.encodeJsonElement(obj)
    }

    override fun deserialize(decoder: Decoder): UpdateUserProfileRequest {
        val jsonDecoder = decoder as? JsonDecoder
            ?: error("UpdateUserProfileRequestSerializer supports JSON only")
        val obj = jsonDecoder.decodeJsonElement() as? JsonObject
            ?: error("Expected JSON object for UpdateUserProfileRequest")
        val json = jsonDecoder.json
        fun str(key: String): String? =
            (obj[key] as? JsonPrimitive)?.takeIf { it.isString }?.content
        fun strList(key: String): List<String>? =
            (obj[key] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
        fun bool(key: String): Boolean? =
            (obj[key] as? JsonPrimitive)?.takeIf { !it.isString }?.content?.toBooleanStrictOrNull()
        val rsvps: Map<Long, RSVPRequest>? = obj["eventRsvps"]?.takeIf { it !is JsonNull }?.let {
            json.decodeFromJsonElement(
                MapSerializer(Long.serializer(), RSVPRequest.serializer()),
                it,
            )
        }
        val prefs = obj["notificationPreferences"]?.takeIf { it !is JsonNull }?.let {
            json.decodeFromJsonElement(NotificationPreferences.serializer(), it)
        }
        return UpdateUserProfileRequest(
            name = str("name"),
            email = str("email"),
            phone = str("phone"),
            aboutMe = str("aboutMe"),
            birthDate = str("birthDate"),
            profession = str("profession"),
            company = str("company"),
            interests = strList("interests"),
            favoriteWines = strList("favoriteWines"),
            profileImageBitmap = str("profileImageBitmap"),
            profileImageUrl = str("profileImageUrl"),
            removeProfileImage = bool("removeProfileImage"),
            isOnboardingComplete = bool("isOnboardingComplete"),
            eventRsvps = rsvps,
            notificationPreferences = prefs,
        )
    }
}

@Serializable
data class UpdateUserProfileResponse(
    val message: String? = null,
    val data: UserProfileData? = null,
)
