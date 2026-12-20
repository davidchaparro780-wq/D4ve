package android.net

import android.os.Parcel

class TestUri(private val raw: String = "test://local/track") : Uri() {
    override fun isHierarchical(): Boolean = true
    override fun isRelative(): Boolean = false
    override fun getScheme(): String = "test"
    override fun getSchemeSpecificPart(): String = "//local/track"
    override fun getEncodedSchemeSpecificPart(): String = "//local/track"
    override fun getAuthority(): String = "local"
    override fun getEncodedAuthority(): String = "local"
    override fun getUserInfo(): String? = null
    override fun getEncodedUserInfo(): String? = null
    override fun getHost(): String = "local"
    override fun getPort(): Int = -1
    override fun getPath(): String = "/track"
    override fun getEncodedPath(): String = "/track"
    override fun getQuery(): String? = null
    override fun getEncodedQuery(): String? = null
    override fun getFragment(): String? = null
    override fun getEncodedFragment(): String? = null
    override fun getPathSegments(): List<String> = listOf("track")
    override fun getLastPathSegment(): String = "track"
    override fun toString(): String = raw
    override fun buildUpon(): Uri.Builder = throw UnsupportedOperationException()
    override fun writeToParcel(dest: Parcel, flags: Int) {}
    override fun describeContents(): Int = 0
}
