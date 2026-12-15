package com.opdssync.app.opds

data class OpdsFeed(
    val title: String,
    val entries: List<OpdsEntry>,
    val nextUrl: String? = null,
    val prevUrl: String? = null,
    val searchUrl: String? = null
)

data class OpdsEntry(
    val id: String,
    val title: String,
    val author: String?,
    val summary: String?,
    val navigationUrl: String?,
    val acquisitionLinks: List<AcquisitionLink>
) {
    val isBook: Boolean get() = acquisitionLinks.isNotEmpty()
}

data class AcquisitionLink(
    val url: String,
    val type: String,
    val formatLabel: String
)
