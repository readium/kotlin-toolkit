/*
 * Copyright 2023 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

@file:OptIn(InternalReadiumApi::class)

package org.readium.r2.shared.util

import android.net.Uri
import android.net.UrlQuerySanitizer
import android.os.Parcelable
import java.io.File
import java.net.URI
import java.net.URL
import kotlinx.parcelize.Parcelize
import org.readium.r2.shared.DelicateReadiumApi
import org.readium.r2.shared.InternalReadiumApi
import org.readium.r2.shared.extensions.isPrintableAscii
import org.readium.r2.shared.extensions.percentEncodedPath
import org.readium.r2.shared.extensions.percentEncodedQueryOrFragment
import org.readium.r2.shared.extensions.tryOrNull

/**
 * A Uniform Resource Locator.
 *
 * https://url.spec.whatwg.org/
 */
public sealed class Url : Parcelable {

    internal abstract val uri: Uri

    public companion object {

        /**
         * Creates a [RelativeUrl] from a percent-decoded path.
         */
        public fun fromDecodedPath(path: String): RelativeUrl? =
            RelativeUrl(path.percentEncodedPath())

        /**
         * Creates a [Url] from its encoded string representation.
         */
        public operator fun invoke(url: String): Url? {
            if (!url.isValidUrl()) return null
            return invoke(Uri.parse(url))
        }

        internal operator fun invoke(uri: Uri): Url? =
            if (uri.isAbsolute) {
                AbsoluteUrl(uri)
            } else {
                RelativeUrl(uri)
            }
    }

    /**
     * Decoded path segments identifying a location.
     */
    public val path: String?
        get() = uri.path?.takeUnless { it.isBlank() }

    /**
     * Decoded filename portion of the URL path.
     */
    public val filename: String?
        get() = if (path?.endsWith("/") == true) {
            null
        } else {
            uri.lastPathSegment
        }

    /**
     * Extension of the filename portion of the URL path.
     */
    public val extension: FileExtension?
        get() = filename?.substringAfterLast('.', "")
            ?.takeIf { it.isNotEmpty() }
            ?.let { FileExtension(it) }

    /**
     * Represents a list of query parameters in a URL.
     */
    public data class Query(
        public val parameters: List<QueryParameter>,
    ) {

        /**
         * Returns the first value for the parameter with the given [name].
         */
        public fun firstNamedOrNull(name: String): String? =
            parameters.firstOrNull { it.name == name }?.value

        /**
         * Returns all the values for the parameter with the given [name].
         */
        public fun allNamed(name: String): List<String> =
            parameters.filter { it.name == name }.mapNotNull { it.value }
    }

    /**
     * Represents a single query parameter and its value in a URL.
     */
    public data class QueryParameter(
        public val name: String,
        public val value: String?,
    )

    /**
     * Returns the decoded query parameters present in this URL, in the order they appear.
     */
    @InternalReadiumApi
    public val query: Query get() =
        Query(
            UrlQuerySanitizer(removeFragment().toString()).parameterList
                .map { p ->
                    QueryParameter(
                        name = p.mParameter,
                        value = p.mValue.takeUnless { it.isBlank() }
                    )
                }
        )

    /**
     * Returns a copy of this URL after dropping its query.
     */
    public open fun removeQuery(): Url =
        if (uri.query == null) {
            this
        } else {
            checkNotNull(invoke(uri.buildUpon().clearQuery().build()))
        }

    /**
     * Returns a copy of this URL after adding the given decoded fragment..
     */
    @InternalReadiumApi
    public fun addFragment(fragment: String): Url =
        checkNotNull(
            invoke(
                this.uri.buildUpon()
                    .fragment(fragment)
                    .build()
            )
        )

    /**
     * Returns the decoded fragment present in this URL, if any.
     */
    public val fragment: String? get() =
        uri.fragment?.takeUnless { it.isBlank() }

    /**
     * Returns a copy of this URL after dropping its fragment.
     */
    public open fun removeFragment(): Url =
        if (fragment == null) {
            this
        } else {
            // FIXME: Check URL with only a fragment #id
            checkNotNull(invoke(uri.buildUpon().fragment(null).build()))
        }

    /**
     * Resolves the given [url] to this URL.
     *
     * For example:
     *     this = "http://example.com/foo/"
     *     url = "bar/baz"
     *     result = "http://example.com/foo/bar/baz"
     */
    public open fun resolve(url: Url): Url =
        when (url) {
            is AbsoluteUrl -> url
            is RelativeUrl -> checkNotNull(toURI().resolve(url.toURI()).toUrl())
        }

    /**
     * Relativizes the given [url] against this URL.
     *
     * For example:
     *     this = "http://example.com/foo/"
     *     url = "http://example.com/foo/bar/baz"
     *     result = "bar/baz"
     */
    public open fun relativize(url: Url): Url {
        // Unlike the regular JRE (used in unit tests), the Android implementation of URI doesn't
        // add "/" at the end of the base if it's missing. We might need to align the behaviors
        // at some point.
        return checkNotNull(toURI().relativize(url.toURI()).toUrl())
    }

    /**
     * Normalizes the URL using a subset of the RFC-3986 rules.
     *
     * https://datatracker.ietf.org/doc/html/rfc3986#section-6
     */
    public open fun normalize(): Url =
        uri.buildUpon()
            .apply {
                path?.let {
                    var normalizedPath = File(it).normalize().path
                    if (it.endsWith("/")) {
                        normalizedPath += "/"
                    }
                    path(normalizedPath)
                }

                if (this@Url is AbsoluteUrl) {
                    scheme(scheme.value)
                }
            }
            .build()
            .toUrl()!!

    override fun toString(): String =
        uri.toString()

    /**
     * Returns whether two URLs are strictly equal, by comparing their string representation.
     *
     * WARNING: Strict URL comparisons can be a source of bug, if the URLs are not normalized.
     * In most cases, you should compare using [Url.isEquivalent].
     */
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (javaClass != other?.javaClass) return false

        other as Url

        if (uri.toString() != other.uri.toString()) return false

        return true
    }

    /**
     * Returns whether the receiver is equivalent to the given `url` after normalization.
     */
    @OptIn(DelicateReadiumApi::class)
    public fun isEquivalent(url: Url?): Boolean {
        url ?: return false
        return normalize() == url.normalize()
    }

    override fun hashCode(): Int =
        uri.toString().hashCode()

    /**
     * A URL scheme, e.g. http or file.
     */
    @JvmInline
    public value class Scheme private constructor(public val value: String) {

        public companion object {
            public operator fun invoke(scheme: String): Scheme =
                Scheme(scheme.lowercase())
        }

        override fun toString(): String = value

        public val isFile: Boolean
            get() = value == "file"

        public val isHttp: Boolean
            get() = value == "http" || value == "https"

        public val isContent: Boolean
            get() = value == "content"
    }
}

/**
 * Represents an absolute Uniform Resource Locator.
 */
@Parcelize
public class AbsoluteUrl private constructor(override val uri: Uri) : Url() {

    public companion object {

        /**
         * Creates an [AbsoluteUrl] from its encoded string representation.
         */
        public operator fun invoke(url: String): AbsoluteUrl? {
            if (!url.isValidUrl()) return null
            return invoke(Uri.parse(url))
        }

        internal operator fun invoke(uri: Uri): AbsoluteUrl? =
            tryOrNull {
                require(uri.isAbsolute)
                require(uri.isHierarchical)
                AbsoluteUrl(uri)
            }
    }

    public override fun resolve(url: Url): AbsoluteUrl =
        super.resolve(url) as AbsoluteUrl

    public override fun normalize(): AbsoluteUrl =
        super.normalize() as AbsoluteUrl

    public override fun removeFragment(): AbsoluteUrl =
        super.removeFragment() as AbsoluteUrl

    public override fun removeQuery(): AbsoluteUrl =
        super.removeQuery() as AbsoluteUrl

    /**
     * Identifies the type of URL.
     */
    public val scheme: Scheme
        get() = Scheme(uri.scheme!!)

    /**
     * Indicates whether this URL points to a HTTP resource.
     */
    public val isHttp: Boolean get() =
        scheme.isHttp

    /**
     * Indicates whether this URL points to a file.
     */
    public val isFile: Boolean get() =
        scheme.isFile

    /**
     * Indicates whether this URL points to an Android content resource.
     */
    public val isContent: Boolean get() =
        scheme.isContent

    /**
     * Hostname of the URL.
     */
    public val host: String? get() = uri.host

    /**
     * Converts the URL to a [File], if it's a file URL.
     */
    public fun toFile(): File? =
        if (isFile) File(path!!) else null
}

/**
 * Represents a relative Uniform Resource Locator.
 */
@Parcelize
public class RelativeUrl private constructor(override val uri: Uri) : Url() {

    public companion object {

        /**
         * Creates a [RelativeUrl] from its encoded string representation.
         */
        public operator fun invoke(url: String): RelativeUrl? {
            if (!url.isValidUrl()) return null
            return invoke(Uri.parse(url))
        }

        internal operator fun invoke(uri: Uri): RelativeUrl? =
            tryOrNull {
                require(uri.isRelative)
                RelativeUrl(uri)
            }
    }

    public override fun normalize(): RelativeUrl =
        super.normalize() as RelativeUrl
}

/**
 * Creates an [Url] from a legacy HREF.
 *
 * For example, if it is a relative path such as `/dir/my chapter.html`, it will be
 * converted to the valid relative URL `dir/my%20chapter.html`.
 *
 * Only use this API when you are upgrading to Readium 3.x and migrating the HREFs stored in
 * your database. See the 3.0 migration guide for more information.
 */
@DelicateReadiumApi
public fun Url.Companion.fromLegacyHref(href: String): Url? =
    AbsoluteUrl(href) ?: fromDecodedPath(href.removePrefix("/"))

/**
 * According to the EPUB specification, the HREFs in the EPUB package must be valid URLs (so
 * percent-encoded). Unfortunately, many EPUBs don't follow this rule, and use invalid HREFs such
 * as `my chapter.html` or `/dir/my chapter.html`.
 *
 * As a workaround, we assume the HREFs are valid percent-encoded URLs, and fallback to decoded paths
 * if we can't parse the URL.
 */
@InternalReadiumApi
public fun Url.Companion.fromEpubHref(href: String): Url? {
    // A well-formed HREF is already a valid percent-encoded URL.
    Url(href)?.let { return it }

    // Otherwise the HREF is not a valid URL (e.g. a decoded path containing spaces). Split off the
    // query and fragment, so each component can be encoded independently. The path ends at the first
    // `?` or `#`: since the query always precedes the fragment in a URL, a `?` occurring inside a
    // fragment is left in the suffix rather than mistaken for a query separator.
    val splitIndex = href.indexOfFirst { it == '?' || it == '#' }
    val pathPart = if (splitIndex < 0) href else href.substring(0, splitIndex)
    val suffix = if (splitIndex < 0) "" else href.substring(splitIndex)

    val pathUrl = fromDecodedPath(pathPart) ?: return null

    // Reattach the query and fragment. First try them verbatim, so an already-encoded suffix is not
    // double-encoded. If that fails to parse (e.g. a raw space inside the query/fragment), encode
    // their invalid characters while preserving the `?`/`#` separators and query structure.
    Url(pathUrl.toString() + suffix)?.let { return it }
    return Url(pathUrl.toString() + encodeEpubHrefSuffix(suffix)) ?: pathUrl
}

/**
 * Percent-encodes the invalid characters of an EPUB HREF [suffix] (`?query#fragment`), keeping the
 * `?`/`#` separators and the query/fragment structural characters (e.g. `&`, `=`) intact.
 */
private fun encodeEpubHrefSuffix(suffix: String): String {
    val fragmentIndex = suffix.indexOf('#')
    val query = if (fragmentIndex < 0) suffix else suffix.substring(0, fragmentIndex)
    val fragment = if (fragmentIndex < 0) "" else suffix.substring(fragmentIndex)

    // Encodes a single component while keeping its leading `?`/`#` separator intact.
    fun encodeComponent(component: String, separator: Char): String =
        component.takeIf { it.startsWith(separator) }
            ?.let { separator + it.drop(1).percentEncodedQueryOrFragment() }
            ?: component

    return encodeComponent(query, '?') + encodeComponent(fragment, '#')
}

/**
 * Creates a URL pointing to this [File] which must denote an absolute path.
 *
 * @param isDirectory If the URL must end with a trailing slash because it points to a directory.
 */
public fun File.toUrl(isDirectory: Boolean): AbsoluteUrl {
    require(isAbsolute)

    val uri = Uri.Builder().also {
        it.scheme("file")
        it.authority("")
        it.path(path)
        if (isDirectory) it.appendPath("")
    }.build()

    return checkNotNull(AbsoluteUrl(uri))
}

public fun Uri.toUrl(): Url? =
    Url(this)

public fun Uri.toAbsoluteUrl(): AbsoluteUrl? =
    AbsoluteUrl(this)

public fun Uri.toRelativeUrl(): RelativeUrl? =
    RelativeUrl(this)

public fun Url.toUri(): Uri =
    uri

internal fun Url.toURI(): URI =
    // URLs built from an Android Uri (e.g. a WebView request) can contain characters
    // that java.net.URI rejects, such as the [ and ] Chromium leaves unescaped in a
    // path. Percent-encode those instead of throwing, so the result matches the
    // encoded hrefs stored in a publication manifest. A URL that URI already accepts
    // is passed through untouched, and the fallback keeps the authority (including
    // an IPv6 literal) as it is, encoding only what follows it.
    tryOrNull { URI(toString()) } ?: URI(toString().percentEncodeIllegalUriChars())

private fun String.percentEncodeIllegalUriChars(): String {
    val input = this

    // Keep the scheme and authority untouched, so the brackets of an IPv6
    // authority (e.g. http://[::1]/...) are not percent-encoded. Only the
    // path, query and fragment after the authority are encoded.
    val schemeEnd = input.indexOf("://")
    val authorityStart = when {
        input.startsWith("//") -> 2
        schemeEnd > 0 && input[0].isLetter() &&
            input.substring(0, schemeEnd).all { it.isLetterOrDigit() || it in "+-." } ->
            schemeEnd + 3
        else -> -1
    }
    val pathStart = if (authorityStart < 0) {
        0
    } else {
        listOf('/', '?', '#')
            .map { input.indexOf(it, authorityStart) }
            .filter { it >= 0 }
            .minOrNull() ?: input.length
    }
    val fragmentStart = input.indexOf('#', pathStart)
    val queryStart = input.indexOf('?', pathStart)
        .takeIf { it >= 0 && (fragmentStart < 0 || it < fragmentStart) } ?: -1

    // [ and ] are illegal in the path, but URI accepts them in the query
    // and fragment, so only encode them in the path.
    val pathIllegal = "\"<>\\^`{|}[]"
    val suffixIllegal = "\"<>\\^`{|}"

    fun isHex(c: Char) = c in '0'..'9' || c in 'a'..'f' || c in 'A'..'F'

    return buildString(input.length) {
        append(input, 0, pathStart)
        var i = pathStart
        while (i < input.length) {
            val c = input[i]
            val inSuffix = (queryStart >= 0 && i > queryStart) ||
                (fragmentStart >= 0 && i > fragmentStart)
            val illegal = if (inSuffix) suffixIllegal else pathIllegal
            val isBarePercent = c == '%' &&
                (i + 2 >= input.length || !isHex(input[i + 1]) || !isHex(input[i + 2]))
            val isExtraFragmentHash = fragmentStart >= 0 && i > fragmentStart && c == '#'
            if (c.code in 0x21..0x7E && c !in illegal && !isBarePercent && !isExtraFragmentHash) {
                append(c)
                i++
            } else {
                // Encode a surrogate pair as one code point.
                val end = if (
                    c.isHighSurrogate() && i + 1 < input.length &&
                    input[i + 1].isLowSurrogate()
                ) {
                    i + 2
                } else {
                    i + 1
                }
                for (byte in input.substring(i, end).toByteArray(Charsets.UTF_8)) {
                    append('%')
                    append(byte.toInt().and(0xFF).toString(16).uppercase().padStart(2, '0'))
                }
                i = end
            }
        }
    }
}

public fun URL.toUrl(): Url? =
    Url(toUri())

public fun URL.toAbsoluteUrl(): AbsoluteUrl? =
    AbsoluteUrl(toUri())

public fun URL.toRelativeUrl(): RelativeUrl? =
    RelativeUrl(toUri())

private fun URL.toUri(): Uri =
    Uri.parse(toString()).addFileAuthority()

public fun URI.toUrl(): Url? =
    Url(Uri.parse(toString()).addFileAuthority())

/**
 * [URL] and [URI] can return a file URL without the empty authority, which is invalid.
 *
 * This method adds the empty authority if needed, for example:
 * `file:/path/to/file` becomes `file:///path/to/file`
 */
private fun Uri.addFileAuthority(): Uri =
    if (scheme?.lowercase() != "file" || authority != null) {
        this
    } else {
        buildUpon().authority("").build()
    }

private fun String.isValidUrl(): Boolean =
    // Uri.parse doesn't really validate the URL, it could contain invalid characters, so we use
    // URI. However, URI allows some non-ASCII characters.
    isNotBlank() && isPrintableAscii() && tryOrNull { URI(this) } != null

@JvmInline
public value class FileExtension(
    public val value: String,
) {
    override fun toString(): String = value
}

/**
 * Appends this file extension to [filename].
 */
public fun FileExtension?.appendToFilename(filename: String): String =
    this?.let { "$filename.$value" } ?: filename

/**
 * Returns whether the receiver is equivalent to the given `url` after normalization.
 */
@OptIn(DelicateReadiumApi::class)
public fun Url?.isEquivalent(url: Url?): Boolean {
    if (this == null && url == null) return true
    return this?.normalize() == url?.normalize()
}

/**
 * Returns the value of the first key matching `key` after normalization.
 */
@OptIn(DelicateReadiumApi::class)
public fun <T> Map<Url, T>.getEquivalent(key: Url): T? =
    get(key) ?: run {
        val url = key.normalize()
        keys.firstOrNull { it.normalize() == url }
            ?.let { get(it) }
    }
