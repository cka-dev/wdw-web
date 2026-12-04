package net.winedownwednesday.web.data

import kotlinx.serialization.Serializable

@Serializable
data class Member(
    val id: Long,                       // Long: Date.now() timestamps overflow Int
    val name: String = "",
    val role: String = "",
    val memberType: MembershipType = MembershipType.UNKNOWN,
    val profilePictureUrl: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val birthday: String = "",
    val profession: String = "",
    val company: String = "",
    val business: String? = null,
    val interests: List<String> = emptyList(),
    val favoriteWines: List<String> = emptyList(),
    val spotlightReason: String? = null,
    val isEmeritus: Boolean = false
)

enum class MembershipType{
    LEADER,
    MEMBER,
    GUEST,
    UNKNOWN
}
