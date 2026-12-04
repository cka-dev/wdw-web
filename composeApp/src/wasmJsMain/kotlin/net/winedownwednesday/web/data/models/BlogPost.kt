package net.winedownwednesday.web.data.models

import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonContentPolymorphicSerializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

@Serializable
data class BlogPostsResponse(
    val posts: List<BlogPost> = emptyList(),
    val hasMore: Boolean = false,
    val lastId: String? = null
)

@Serializable
data class BlogPost(
    val id: String = "",
    val title: String = "",
    val slug: String = "",
    val coverImageUrl: String = "",
    val summary: String = "",
    val content: List<ContentBlock> = emptyList(),
    val author: String = "",
    val tags: List<String> = emptyList(),
    val status: String = "draft",
    val createdAt: String = "",
    val updatedAt: String = "",
    val publishedAt: String? = null
)

object ContentBlockSerializer : JsonContentPolymorphicSerializer<ContentBlock>(ContentBlock::class) {
    override fun selectDeserializer(element: JsonElement): DeserializationStrategy<ContentBlock> {
        val type = (element as? JsonObject)?.get("type")?.jsonPrimitive?.contentOrNull
        return when (type) {
            "paragraph" -> ContentBlock.Paragraph.serializer()
            "heading" -> ContentBlock.Heading.serializer()
            "image" -> ContentBlock.Image.serializer()
            "quote" -> ContentBlock.Quote.serializer()
            "list" -> ContentBlock.ListBlock.serializer()
            "divider" -> ContentBlock.Divider.serializer()
            "code" -> ContentBlock.Code.serializer()
            else -> ContentBlock.Unknown.serializer()
        }
    }
}

@Serializable(with = ContentBlockSerializer::class)
sealed class ContentBlock {

    @Serializable
    @SerialName("paragraph")
    data class Paragraph(val text: String = "") : ContentBlock()

    @Serializable
    @SerialName("heading")
    data class Heading(val level: Int = 2, val text: String = "") : ContentBlock()

    @Serializable
    @SerialName("image")
    data class Image(val imageUrl: String = "", val caption: String? = null) : ContentBlock()

    @Serializable
    @SerialName("quote")
    data class Quote(val text: String = "") : ContentBlock()

    @Serializable
    @SerialName("list")
    data class ListBlock(val ordered: Boolean = false, val items: List<String> = emptyList()) : ContentBlock()

    @Serializable
    @SerialName("divider")
    class Divider() : ContentBlock()

    @Serializable
    @SerialName("code")
    data class Code(
        val text: String = "",
        val code: String = "",
        val language: String? = null
    ) : ContentBlock()

    @Serializable
    data class Unknown(
        val type: String = "",
        val text: String? = null
    ) : ContentBlock()
}
