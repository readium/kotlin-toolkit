/*
 * Copyright 2022 Readium Foundation. All rights reserved.
 * Use of this source code is governed by the BSD-style license
 * available in the top-level LICENSE file of the project.
 */

package org.readium.r2.navigator.epub.css

import androidx.annotation.FontRes
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.util.Either
import org.readium.r2.shared.util.Url

/**
 * Build a declaration for [fontFamily] using [builderAction].
 *
 * @param alternates Specifies a list of alternative font families used as fallbacks when symbols
 * are missing from [fontFamily].
 */
@ExperimentalReadiumApi
internal fun buildFontFamilyDeclaration(
    fontFamily: String,
    alternates: List<String>,
    builderAction: (MutableFontFamilyDeclaration).() -> Unit,
) =
    MutableFontFamilyDeclaration(fontFamily, alternates).apply(builderAction).toFontFamilyDeclaration()

/**
 * A font family declaration.
 *
 * @param alternates Specifies a list of alternative font families used as fallbacks when symbols
 * are missing from [fontFamily].
 */
@ExperimentalReadiumApi
internal data class FontFamilyDeclaration(
    val fontFamily: String,
    val alternates: List<String>,
    val fontFaces: List<FontFaceDeclaration>,
)

/**
 * Returns the IDs of the Android resources used as font face sources in these declarations.
 */
@ExperimentalReadiumApi
internal fun List<FontFamilyDeclaration>.androidResourceSourceIds(): List<Int> =
    flatMap { family ->
        family.fontFaces.flatMap { fontFace ->
            fontFace.sources
                .filterIsInstance<FontFaceSource.AndroidResource>()
                .map { it.resId }
        }
    }

/**
 * An immutable font face declaration.
 */
@ExperimentalReadiumApi
internal data class FontFaceDeclaration(
    val fontFamily: String,
    val sources: List<FontFaceSource>,
    var fontStyle: FontStyle? = null,
    var fontWeight: Either<FontWeight, ClosedRange<Int>>? = null,
) {

    fun links(): List<String> =
        sources
            .filterIsInstance<FontFaceSource.Href>()
            .filter { it.preload }
            .map {
                """<link rel="preload" href="${it.href}" as="font" crossorigin="" />"""
            }

    fun toCss(): String {
        val descriptors = buildMap {
            set("font-family", """"$fontFamily"""")

            val urls = sources
                .filterIsInstance<FontFaceSource.Href>()
                .map { it.href }
            val src = urls.joinToString(", ") { """url("$it")""" }
            set("src", src)

            fontStyle?.let { set("font-style", it.name.lowercase()) }

            fontWeight?.let {
                when (it) {
                    is Either.Left ->
                        set("font-weight", it.value.value)
                    is Either.Right ->
                        set("font-weight", "${it.value.start} ${it.value.endInclusive}")
                }
            }
        }

        val descriptorList = descriptors
            .map { entry -> "${entry.key}: ${entry.value};" }
            .joinToString(" ")

        return "@font-face { $descriptorList }"
    }
}

/**
 * Represents an individual font file.
 *
 * Only [Href] sources are emitted in CSS. [AndroidResource] sources must be resolved to [Href]
 * sources before the declaration is injected.
 */
internal sealed interface FontFaceSource {

    /**
     * Indicates whether this source will be declared for preloading in the HTML using
     * `<link rel="preload">`.
     */
    val preload: Boolean

    data class Href(
        val href: Url,
        override val preload: Boolean = false,
    ) : FontFaceSource

    data class AndroidResource(
        @FontRes val resId: Int,
        override val preload: Boolean = false,
    ) : FontFaceSource
}

/**
 * A mutable font family declaration.
 */
@ExperimentalReadiumApi
public data class MutableFontFamilyDeclaration internal constructor(
    private val fontFamily: String,
    private val alternates: List<String>,
    private val fontFaces: MutableList<FontFaceDeclaration> = mutableListOf(),
) {

    public fun addFontFace(builderAction: MutableFontFaceDeclaration.() -> Unit) {
        val fontFace = MutableFontFaceDeclaration(fontFamily).apply(builderAction)
        fontFaces.add(fontFace.toFontFaceDeclaration())
    }

    internal fun toFontFamilyDeclaration(): FontFamilyDeclaration {
        check(fontFaces.isNotEmpty())
        return FontFamilyDeclaration(fontFamily, alternates, fontFaces)
    }
}

/**
 * A mutable font face declaration.
 */
@ExperimentalReadiumApi
public data class MutableFontFaceDeclaration internal constructor(
    private val fontFamily: String,
    private val sources: MutableList<FontFaceSource> = mutableListOf(),
    private var fontStyle: FontStyle? = null,
    private var fontWeight: Either<FontWeight, ClosedRange<Int>>? = null,
) {

    /**
     * Add a source for the font face.
     *
     * @param path Path to the font file.
     * @param preload Indicates whether this source will be declared for preloading in the HTML
     * using `<link rel="preload">`.
     */
    public fun addSource(path: String, preload: Boolean = false) {
        val url = requireNotNull(Url.fromDecodedPath(path)) {
            "Invalid font path: $path"
        }
        addSource(url, preload = preload)
    }

    /**
     * Add a source for the font face.
     *
     * @param preload Indicates whether this source will be declared for preloading in the HTML
     * using `<link rel="preload">`.
     */
    public fun addSource(href: Url, preload: Boolean = false) {
        this.sources.add(FontFaceSource.Href(href = href, preload = preload))
    }

    /**
     * Add an Android font resource as a source for the font face, for example `R.font.my_font`.
     *
     * The navigator serves the resource to the EPUB resources automatically, so it does not need
     * to be listed in `EpubNavigatorFragment.Configuration.servedAndroidResources`.
     *
     * [resId] must identify a font file (such as `.ttf`, `.otf`, `.woff` or `.woff2`), not an XML
     * font family. A source whose ID does not identify a file-backed resource is ignored.
     *
     * @param preload Indicates whether this source will be declared for preloading in the HTML
     * using `<link rel="preload">`.
     */
    public fun addSource(@FontRes resId: Int, preload: Boolean = false) {
        this.sources.add(FontFaceSource.AndroidResource(resId = resId, preload = preload))
    }

    /**
     * Set the font style of the font face.
     */
    public fun setFontStyle(fontStyle: FontStyle) {
        this.fontStyle = fontStyle
    }

    /**
     * Set the font weight of the font face.
     */
    public fun setFontWeight(fontWeight: FontWeight) {
        this.fontWeight = Either(fontWeight)
    }

    /**
     * Set the font weight range of a variable font face.
     */
    public fun setFontWeight(range: ClosedRange<Int>) {
        require(range.start >= 1)
        require(range.endInclusive <= 1000)
        this.fontWeight = Either(range)
    }

    internal fun toFontFaceDeclaration() =
        FontFaceDeclaration(fontFamily, sources, fontStyle, fontWeight)
}

/**
 *  Styles that a font can be styled with.
 */
@ExperimentalReadiumApi
public enum class FontStyle {
    NORMAL,
    ITALIC,
}

/**
 * Weight (or boldness) of a font.
 *
 * See https://developer.mozilla.org/en-US/docs/Web/CSS/@font-face/font-weight#common_weight_name_mapping
 */
@ExperimentalReadiumApi
public enum class FontWeight(public val value: Int) {
    THIN(100),
    EXTRA_LIGHT(200),
    LIGHT(300),
    NORMAL(400),
    MEDIUM(500),
    SEMI_BOLD(600),
    BOLD(700),
    EXTRA_BOLD(800),
    BLACK(900),
}
