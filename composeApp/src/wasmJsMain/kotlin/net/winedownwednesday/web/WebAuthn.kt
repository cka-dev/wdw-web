package net.winedownwednesday.web

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.await
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import net.winedownwednesday.web.data.network.JsonInstanceProvider
import org.khronos.webgl.ArrayBuffer
import org.khronos.webgl.Int8Array
import org.khronos.webgl.Uint8Array
import org.khronos.webgl.get
import org.khronos.webgl.set
import kotlin.js.Promise

@JsFun(
    """() => typeof window !== "undefined" && typeof window.myWebAuthnBridge !== "undefined" && window.myWebAuthnBridge !== null"""
)
external fun isWebAuthnBridgeReady(): Boolean

@JsFun(
    """() => {
    if (typeof window !== "undefined" && typeof window.__wdwLoadBridge === "function") {
        return window.__wdwLoadBridge("webauthn");
    }
    return null;
}"""
)
private external fun jsLoadWebAuthnBridgePromise(): Promise<JsAny?>?

suspend fun awaitWebAuthnBridgeReady(timeoutMs: Int = 5000): Boolean {
    if (isWebAuthnBridgeReady()) return true
    val loadPromise = try {
        jsLoadWebAuthnBridgePromise()
    } catch (_: Throwable) {
        null
    }
    if (loadPromise != null) {
        return try {
            withTimeoutOrNull(timeoutMs.toLong()) {
                loadPromise.await<JsAny?>()
            }
            isWebAuthnBridgeReady()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Throwable) {
            isWebAuthnBridgeReady()
        }
    }
    var elapsed = 0
    while (elapsed < timeoutMs) {
        delay(25)
        elapsed += 25
        if (isWebAuthnBridgeReady()) return true
    }
    return isWebAuthnBridgeReady()
}


@JsFun(
    """() => typeof window !== "undefined" && (
    (typeof window.PublicKeyCredential !== "undefined" &&
        window.PublicKeyCredential !== null &&
        typeof window.PublicKeyCredential.signalAllAcceptedCredentials === "function") ||
    (typeof window.myWebAuthnBridge !== "undefined" &&
        window.myWebAuthnBridge !== null &&
        typeof window.myWebAuthnBridge.signalAllAcceptedCredentials === "function")
)"""
)
internal external fun hasSignalAcceptedSupportOrMockBridge(): Boolean

@JsFun(
    """(rpId, userId, acceptedIdsJson) => {
    if (
        typeof window !== "undefined" &&
        window.myWebAuthnBridge &&
        typeof window.myWebAuthnBridge.signalAllAcceptedCredentials === "function"
    ) {
        return window.myWebAuthnBridge.signalAllAcceptedCredentials(rpId, userId, acceptedIdsJson);
    }
    return null;
}"""
)
private external fun jsSignalAllAcceptedCredentials(
    rpId: String,
    userId: String,
    acceptedIdsJson: String,
): Promise<JsAny?>?

@JsFun("(value) => value !== false")
private external fun jsIsSignalDelivered(value: JsAny?): Boolean

suspend fun signalAcceptedPasskeysBestEffort(
    rpId: String?,
    userId: String?,
    acceptedIds: List<String>,
    shouldContinue: () -> Boolean = { true },
): Boolean {
    val cleanRpId = rpId?.trim().orEmpty()
    val cleanUserId = userId?.trim().orEmpty()
    if (cleanRpId.isEmpty() || cleanUserId.isEmpty()) return false
    if (!shouldContinue()) return false
    if (!hasSignalAcceptedSupportOrMockBridge()) return false
    return try {
        if (!awaitWebAuthnBridgeReady()) return false
        if (!shouldContinue()) return false
        val idsJson = JsonInstanceProvider.json.encodeToString(
            ListSerializer(String.serializer()),
            acceptedIds,
        )
        val promise = jsSignalAllAcceptedCredentials(cleanRpId, cleanUserId, idsJson)
        if (promise != null) {
            withTimeoutOrNull(2000L) {
                jsIsSignalDelivered(promise.await<JsAny?>())
            } == true
        } else {
            false
        }
    } catch (e: CancellationException) {
        throw e
    } catch (_: Throwable) {
        // Signal API synchronization is progressive and best-effort
        false
    }
}

external object myWebAuthnBridge {
    fun startRegistration(
        challenge: String,
        rpId: String,
        rpName: String,
        userId: String,
        userName: String,
        userDisplayName: String,
        timeout: Int,
        attestationType: String?,
        authenticatorAttachment: String?,
        residentKey: String?,
        requireResidentKey: Boolean?,
        userVerification: String?,
        pubKeyCredParamsJson: String?,
    ): Promise<PublicKeyCredential>

    fun startAuthentication(
        challenge: String,
        rpId: String,
        timeout: Int,
        userVerification: String?,
        allowCredentialIds: String,
    ): Promise<PublicKeyCredential>

    fun isSecureContext(): Boolean


    fun encodeBase64(bytes: Uint8Array): String
    fun decodeBase64(encoded: String): Uint8Array
    fun arrayBufferToBase64Url(buffer: ArrayBuffer): String
}

external interface AuthenticatorResponse: JsAny {
    val clientDataJSON: ArrayBuffer
    val attestationObject: ArrayBuffer?
    val authenticatorData: ArrayBuffer?
    val signature: ArrayBuffer?
    val userHandle: ArrayBuffer?
}

external interface PublicKeyCredential: JsAny {
    val id: String
    val rawId: ArrayBuffer
    val response: AuthenticatorResponse
    val type: String
}


fun ArrayBuffer.toBase64Url(): String {
    try {
        return myWebAuthnBridge.arrayBufferToBase64Url(this)
    } catch (e: Throwable) {
        throw e
    }
}



fun ByteArray.toBase64Url(): String {
    return myWebAuthnBridge.encodeBase64(this.toUint8Array())
        .replace('+', '-')
        .replace('/', '_')
        .replace("=", "")
}

fun Uint8Array.toByteArray(): ByteArray {
    val int8Array = Int8Array(this.buffer, this.byteOffset, this.length)
    return ByteArray(int8Array.length) { index -> int8Array[index] }
}

fun ByteArray.toUint8Array(): Uint8Array {
    val int8Array = Int8Array(this.size)
    for (i in this.indices) {
        int8Array[i] = this[i]
    }
    return Uint8Array(int8Array.buffer)
}