package com.example.data

import java.util.Locale

data class ProductSizeOption(val code: String, val label: String)

object ProductSizeCatalog {
    val options = listOf(
        ProductSizeOption("NB", "New Born"),
        ProductSizeOption("03M", "0-3 M"),
        ProductSizeOption("36M", "3-6 M"),
        ProductSizeOption("69M", "6-9 M"),
        ProductSizeOption("612M", "6-12 M"),
        ProductSizeOption("912M", "9-12 M"),
        ProductSizeOption("1218M", "12-18 M"),
        ProductSizeOption("1824M", "18-24 M"),
        ProductSizeOption("2430M", "24-30 M"),
        ProductSizeOption("3036M", "30-36 M"),
        ProductSizeOption("12Y", "1 - 2 Yr"),
        ProductSizeOption("23Y", "2 - 3 Yr"),
        ProductSizeOption("34Y", "3 - 4 Yr"),
        ProductSizeOption("45Y", "4 - 5 Yr"),
        ProductSizeOption("56Y", "5 - 6 Yr"),
        ProductSizeOption("67Y", "6 - 7 Yr"),
        ProductSizeOption("78Y", "7 - 8 Yr"),
        ProductSizeOption("89Y", "8 - 9 Yr"),
        ProductSizeOption("910Y", "9 - 10 Yr"),
        ProductSizeOption("1011Y", "10 - 11 Yr"),
        ProductSizeOption("NA", "Not applicable")
    )

    private val byCode = options.associateBy { it.code }

    fun displayLabel(sizeCode: String): String {
        val normalized = codeForInput(sizeCode) ?: sizeCode.trim().uppercase(Locale.ROOT)
        return byCode[normalized]?.label ?: when (normalized) {
            "03" -> "0-3 M"
            "36" -> "3-6 M"
            "69" -> "6-9 M"
            "612" -> "6-12 M"
            "912" -> "9-12 M"
            "1218" -> "12-18 M"
            "1824" -> "18-24 M"
            "2430" -> "24-30 M"
            "3036" -> "30-36 M"
            "12" -> "1 - 2 Yr"
            "23" -> "2 - 3 Yr"
            "34" -> "3 - 4 Yr"
            "45" -> "4 - 5 Yr"
            "56" -> "5 - 6 Yr"
            "67" -> "6 - 7 Yr"
            "78" -> "7 - 8 Yr"
            "89" -> "8 - 9 Yr"
            "910" -> "9 - 10 Yr"
            "1011" -> "10 - 11 Yr"
            else -> normalized
        }
    }

    /** Converts a readable size range, or an existing compact code, into the stored SKU component. */
    fun codeForInput(value: String): String? {
        val compact = value.trim().uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
        val code = when (compact) {
            "", "NA", "NOSIZE", "NOTAPPLICABLE" -> "NA"
            "NB", "NEWBORN" -> "NB"
            "03", "03M", "03MONTH", "03MONTHS" -> "03M"
            "36", "36M", "36MONTH", "36MONTHS" -> "36M"
            "69", "69M", "69MONTH", "69MONTHS" -> "69M"
            "912", "912M", "912MONTH", "912MONTHS" -> "912M"
            "1218", "1218M", "1218MONTH", "1218MONTHS" -> "1218M"
            "1824", "1824M", "1824MONTH", "1824MONTHS" -> "1824M"
            "612", "612M", "612MONTH", "612MONTHS" -> "612M"
            "2430", "2430M", "2430MONTH", "2430MONTHS" -> "2430M"
            "3036", "3036M", "3036MONTH", "3036MONTHS" -> "3036M"
            "12", "12Y", "12YR", "12YEAR", "12YEARS" -> "12Y"
            "23", "23Y", "23YR", "23YEAR", "23YEARS" -> "23Y"
            "34", "34Y", "34YR", "34YEAR", "34YEARS" -> "34Y"
            "45", "45Y", "45YR", "45YEAR", "45YEARS" -> "45Y"
            "56", "56Y", "56YR", "56YEAR", "56YEARS" -> "56Y"
            "67", "67Y", "67YR", "67YEAR", "67YEARS" -> "67Y"
            "78", "78Y", "78YR", "78YEAR", "78YEARS" -> "78Y"
            "89", "89Y", "89YR", "89YEAR", "89YEARS" -> "89Y"
            "910", "910Y", "910YR", "910YEAR", "910YEARS" -> "910Y"
            "1011", "1011Y", "1011YR", "1011YEAR", "1011YEARS" -> "1011Y"
            else -> compact
        }
        return code.takeIf { it.matches(Regex("^[A-Z0-9]{1,10}$")) }
    }
}
