package net.winedownwednesday.web.data.network

@JsFun(
    """() => {
    try {
        const h = window.location && window.location.hostname;
        return h === 'winedown.app'
            || h === 'www.winedown.app'
            || h === 'wdw-app-52a3c.web.app'
            || h === 'wdw-app-52a3c.firebaseapp.com'
            || /^wdw-app-52a3c--[a-z0-9-]+\.web\.app$/i.test(h);
    } catch (_) { return false; }
}"""
)
private external fun jsIsSameOriginApiHost(): Boolean

/**
 * Centralized Cloud Function endpoint URLs.
 *
 * Public GET endpoints prefer same-origin Firebase Hosting rewrites (`/api/...`)
 * on production Hosting domains (zero CORS preflight + Fastly CDN edge caching)
 * with automatic fallback to [SERVER_URL].
 */
object CloudFunctionUrls {
    const val SERVER_URL =
        "https://us-central1-wdw-app-52a3c.cloudfunctions.net"

    fun useSameOriginPublicApi(): Boolean = jsIsSameOriginApiHost()

    // ─── Same-origin Hosting rewrites for public GETs ───────────────────
    const val API_INITIAL_DATA = "/api/initialData"
    const val API_BLOG_POSTS = "/api/blogPosts"
    const val API_BLOG_POST = "/api/blogPost"
    const val API_WINE_REVIEWS = "/api/wineReviews"
    const val API_EVENTS = "/api/events"
    const val API_MEMBERS = "/api/members"
    const val API_WINES = "/api/wines"
    const val API_EPISODES = "/api/episodes"
    const val API_FEATURED_WINES = "/api/featuredWines"
    const val API_MEMBER_SPOTLIGHT = "/api/memberSpotlight"
    const val API_ABOUT_ITEMS = "/api/aboutItems"

    // ─── AI / Bot endpoints (called directly from ViewModels) ───────────

    const val AI_INFER = "$SERVER_URL/aiInfer"
    const val CHAT_WITH_BOT = "$SERVER_URL/chatWithBot"
    const val SUMMARIZE_THREAD = "$SERVER_URL/summarizeThread"
    const val RECOMMEND_WINES = "$SERVER_URL/recommendWines"
    const val RECOMMEND_EVENTS = "$SERVER_URL/recommendEvents"

    // ─── Cloud Run endpoints ────────────────────────────────────────────

    const val SEND_CONTACT_EMAIL =
        "https://sendcontactemail-iktff5ztia-uc.a.run.app"
    const val GENERATE_PASSKEY_REGISTRATION =
        "https://generatepasskeyregistrationoptions-iktff5ztia-uc.a.run.app"
    const val GENERATE_PASSKEY_AUTH =
        "https://generatepasskeyauthenticationoptions-iktff5ztia-uc.a.run.app"
    const val VERIFY_PASSKEY_REGISTRATION_WITH_TOKEN =
        "https://verifypasskeyregistrationwithfirebaseauth-iktff5ztia-uc.a.run.app"

    // ─── Passkey Management endpoints ──────────────────────────────────

    const val GET_PASSKEYS =
        "$SERVER_URL/getPasskeys"
    const val DELETE_PASSKEY =
        "$SERVER_URL/deletePasskey"
    const val RENAME_PASSKEY =
        "$SERVER_URL/renamePasskey"
}
