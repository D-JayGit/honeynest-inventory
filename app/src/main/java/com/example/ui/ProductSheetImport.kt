package com.example.ui

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.InventoryItem
import com.example.data.ProductSheetImportResult
import com.example.data.ProductSheetPreview
import com.example.data.ProductSheetXlsx
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun BulkProductSheetActions(
    onPreviewCsv: (String, (ProductSheetPreview) -> Unit) -> Unit,
    onImportProducts: (List<InventoryItem>, (ProductSheetImportResult) -> Unit) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var preview by remember { mutableStateOf<ProductSheetPreview?>(null) }
    var result by remember { mutableStateOf<ProductSheetImportResult?>(null) }
    var isReading by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }

    val templateLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(ProductSheetXlsx.MIME_TYPE)
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = withContext(Dispatchers.IO) { writeTemplate(context, uri) }
                Toast.makeText(
                    context,
                    if (saved) "Excel template saved. Choose standard size and color codes from the dropdowns, or type a custom value." else "Could not save the template.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    val productFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            isReading = true
            scope.launch {
                val contents = withContext(Dispatchers.IO) { readProductSheet(context, uri) }
                if (contents == null) {
                    isReading = false
                    Toast.makeText(context, "Could not read that file. Select a CSV or .xlsx workbook.", Toast.LENGTH_LONG).show()
                } else {
                    onPreviewCsv(contents) { parsed ->
                        isReading = false
                        preview = parsed
                    }
                }
            }
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(
            onClick = { templateLauncher.launch("honeynest_products_template.xlsx") },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Download Excel template (.xlsx)") }
        Button(
            onClick = {
                productFilePicker.launch(
                    arrayOf("text/*", "application/csv", "application/vnd.ms-excel", ProductSheetXlsx.MIME_TYPE)
                )
            },
            enabled = !isReading,
            modifier = Modifier.fillMaxWidth()
        ) { Text(if (isReading) "Reading…" else "Import CSV or Excel workbook") }
    }

    preview?.let { parsed ->
        AlertDialog(
            onDismissRequest = { if (!isImporting) preview = null },
            title = { Text("Review product import") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${parsed.products.size} valid products from ${parsed.rowCount} rows.")
                    Text("Rows with errors will be skipped. The app assigns a compact barcode after saving each product. Leave serial blank to auto-generate it, or enter 1–12 letters/numbers for a custom serial.")
                    Text("Set selling price with discount_percentage, or enter selling_price directly. When selling_price is filled, it takes priority; leave it blank to calculate from MRP and discount.")
                    Text("The Excel template includes a color-name dropdown that fills the color code. Size labels use M for months and Yr for years, including ranges through 30-36 M and 10 - 11 Yr. To add a color, open the Options sheet and add a unique name and 1-4 character code in columns B and C below the existing list. Custom sizes can be up to 10 letters or numbers. For no size, choose Not applicable or enter NA.")
                    if (parsed.errors.isNotEmpty()) {
                        Text("Skipped rows", fontWeight = FontWeight.SemiBold)
                        LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                            items(parsed.errors.take(30)) { error -> Text("• $error") }
                            if (parsed.errors.size > 30) {
                                item { Text("And ${parsed.errors.size - 30} more row errors…") }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = parsed.products.isNotEmpty() && !isImporting,
                    onClick = {
                        isImporting = true
                        onImportProducts(parsed.products) { imported ->
                            isImporting = false
                            preview = null
                            result = imported.copy(errors = parsed.errors + imported.errors)
                        }
                    }
                ) { Text(if (isImporting) "Importing…" else "Import ${parsed.products.size} products") }
            },
            dismissButton = {
                TextButton(onClick = { preview = null }, enabled = !isImporting) { Text("Cancel") }
            }
        )
    }

    result?.let { importResult ->
        AlertDialog(
            onDismissRequest = { result = null },
            title = { Text("Import finished") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Imported ${importResult.importedCount} products.")
                    if (importResult.errors.isNotEmpty()) {
                        Text("${importResult.errors.size} rows were skipped:", fontWeight = FontWeight.SemiBold)
                        LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                            items(importResult.errors.take(30)) { error -> Text("• $error") }
                            if (importResult.errors.size > 30) {
                                item { Text("And ${importResult.errors.size - 30} more row errors…") }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { result = null }) { Text("Done") } }
        )
    }
}

private fun readProductSheet(context: Context, uri: Uri): String? {
    return try {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        val isXlsx = bytes.size >= 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
        val isLegacyXls = bytes.size >= 4 &&
            bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
        when {
            isXlsx -> ProductSheetXlsx.toCsv(bytes)
            isLegacyXls -> null
            else -> String(bytes, Charsets.UTF_8)
        }
    } catch (_: Exception) {
        null
    }
}

private fun writeTemplate(context: Context, uri: Uri): Boolean = try {
    context.contentResolver.openOutputStream(uri)?.use { it.write(ProductSheetXlsx.createTemplate()) } != null
} catch (_: Exception) {
    false
}
