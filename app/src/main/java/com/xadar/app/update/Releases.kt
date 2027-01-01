package com.xadar.app.update

import org.json.JSONObject

/** A published GitHub release that carries an APK. */
data class ReleaseInfo(
    val tag: String,
    val versionName: String,
    val versionCode: Int,
    val notes: String,
    val apkUrl: String,
    val apkSize: Long,
)

/** Pure helpers for reading GitHub's release JSON and comparing versions. */
object Releases {
    /**
     * v1.2.3 → 10203, the same rule as scripts/release.sh. Returns null for tags that are not
     * vMAJOR.MINOR.PATCH (a suffix such as -beta is ignored).
     */
    fun versionCodeFor(tag: String): Int? {
        val parts = tag.removePrefix("v").substringBefore('-').split('.')
        if (parts.size !in 1..3) return null
        val nums = parts.map { it.toIntOrNull() ?: return null }
        if (nums.any { it < 0 } || nums.drop(1).any { it > 99 }) return null
        val (major, minor, patch) = nums + List(3 - nums.size) { 0 }
        return (major * 10000 + minor * 100 + patch).takeIf { it > 0 }
    }

    /** Parses the body of GET /repos/{owner}/{repo}/releases/latest; null if it has no APK. */
    fun parseLatest(json: String): ReleaseInfo? {
        val o = JSONObject(json)
        if (o.optBoolean("draft") || o.optBoolean("prerelease")) return null
        val tag = o.optString("tag_name").ifEmpty { return null }
        val code = versionCodeFor(tag) ?: return null
        val assets = o.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val url = a.optString("browser_download_url")
            if (!a.optString("name").endsWith(".apk", ignoreCase = true) || !url.startsWith("https://")) continue
            return ReleaseInfo(
                tag = tag,
                versionName = tag.removePrefix("v"),
                versionCode = code,
                notes = plainText(o.optString("body")),
                apkUrl = url,
                apkSize = a.optLong("size"),
            )
        }
        return null
    }

    /**
     * The release that github.com/{owner}/{repo}/releases/latest forwards to, given that address; null if
     * there is none. Its APK has the name scripts/release.sh gives it. Notes and size stay unknown.
     */
    fun fromPage(address: String?, repo: String): ReleaseInfo? {
        val start = "https://github.com/$repo/releases/tag/"
        if (address == null || !address.startsWith(start)) return null
        val tag = address.removePrefix(start)
        if (!Regex("""v\d+\.\d+\.\d+""").matches(tag)) return null
        return ReleaseInfo(
            tag = tag, versionName = tag.removePrefix("v"), versionCode = versionCodeFor(tag) ?: return null, notes = "",
            apkUrl = "https://github.com/$repo/releases/download/$tag/Xadar-$tag.apk", apkSize = 0,
        )
    }

    /** Release notes are Markdown; drop the emphasis and heading marks for plain display. */
    fun plainText(markdown: String): String = markdown
        .replace(Regex("""\*\*|__|`"""), "")
        .replace(Regex("""(?m)^#+\s*"""), "")
        .trim()

    fun isNewer(release: ReleaseInfo, installedVersionCode: Int) = release.versionCode > installedVersionCode
}
