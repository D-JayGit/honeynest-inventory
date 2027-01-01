package com.example.data

import java.util.Locale
object SkuGenerator {
    private val componentCodePattern = Regex("^[A-Z0-9]{1,4}$")
    private val sizeCodePattern = Regex("^[A-Z0-9]{1,10}$")
    private val serialCodePattern = Regex("^[A-Z0-9]{1,12}$")

    fun normalizeCode(value: String): String =
        value.trim().uppercase(Locale.ROOT)

    fun isValidComponents(
        productCode: String,
        colorCode: String,
        sizeCode: String
    ): Boolean =
        componentCodePattern.matches(normalizeCode(productCode)) &&
                componentCodePattern.matches(normalizeCode(colorCode)) &&
                sizeCodePattern.matches(normalizeCode(sizeCode))

    fun normalizeSerial(value: String): String = normalizeCode(value)

    fun isValidOptionalSerial(value: String): Boolean =
        value.isBlank() || serialCodePattern.matches(normalizeSerial(value))

    fun preview(productCode: String, colorCode: String, sizeCode: String, serial: String = ""): String {
        val product = normalizeCode(productCode).ifBlank { "??" }
        val color = normalizeCode(colorCode).ifBlank { "??" }
        val size = normalizeCode(sizeCode).ifBlank { "?" }
        val serialSuffix = normalizeSerial(serial).ifBlank { "#####" }
        return "HN-$product-$color-$size-$serialSuffix"
    }

    fun create(
        productCode: String,
        colorCode: String,
        sizeCode: String,
        itemId: Long
    ): String {
        require(isValidComponents(productCode, colorCode, sizeCode))
        require(itemId > 0)

        val sequence = itemId.toString().padStart(5, '0')
        return createWithSerial(productCode, colorCode, sizeCode, sequence)
    }

    fun createWithSerial(productCode: String, colorCode: String, sizeCode: String, serial: String): String {
        require(isValidComponents(productCode, colorCode, sizeCode))
        require(serialCodePattern.matches(normalizeSerial(serial)))
        return "HN-${normalizeCode(productCode)}-${normalizeCode(colorCode)}-${normalizeCode(sizeCode)}-${normalizeSerial(serial)}"
    }

    fun compactBarcode(productCode: String, itemId: Long): String {
        require(itemId > 0)
        val code = normalizeCode(productCode)
            .filter { it in 'A'..'Z' || it in '0'..'9' }
            .take(4)
            .ifBlank { "GN" }
        val encodedId = itemId.toString(36).uppercase(Locale.ROOT)
        require(encodedId.length <= 8) { "Product id exceeds compact barcode capacity" }
        return code + encodedId.padStart(8, '0')
    }
}
