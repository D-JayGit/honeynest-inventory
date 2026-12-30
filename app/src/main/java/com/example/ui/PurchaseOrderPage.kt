package com.example.ui

import android.net.Uri
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.InventoryItem
import com.example.data.ProductColorCatalog
import com.example.data.ProductSizeCatalog
import com.example.data.api.BackendPurchaseOrder
import com.example.data.api.PurchaseOrderLineRequest
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class PurchaseOrderLine(val item: InventoryItem, val quantity: Int)
private data class PurchaseOrderPdfLine(
    val productName: String, val sku: String?, val colorName: String, val sizeCode: String,
    val availableQuantity: Int, val quantity: Int, val unitCost: Double
)

private data class PurchaseOrderPdfData(
    val orderNumber: String,
    val supplier: String,
    val date: String,
    val lines: List<PurchaseOrderPdfLine>
)

@Composable
fun PurchaseOrderPage(
    items: List<InventoryItem>,
    savedOrders: List<BackendPurchaseOrder>,
    onBack: () -> Unit,
    onRefreshOrders: () -> Unit,
    onCreateOrder: (String, List<PurchaseOrderLineRequest>, (BackendPurchaseOrder?, String?) -> Unit) -> Unit,
    onUpdateOrder: (Long, String, List<PurchaseOrderLineRequest>, (BackendPurchaseOrder?, String?) -> Unit) -> Unit,
    onReceiveOrder: (Long, (BackendPurchaseOrder?, String?) -> Unit) -> Unit,
    onDeleteOrder: (Long, (String?) -> Unit) -> Unit
) {
    val context = LocalContext.current
    var search by rememberSaveable { mutableStateOf("") }
    var supplier by rememberSaveable { mutableStateOf("") }
    val enteredQuantities = remember { mutableStateMapOf<Long, String>() }
    val enteredPrices = remember { mutableStateMapOf<Long, String>() }
    var editingOrderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var pdfData by remember { mutableStateOf<PurchaseOrderPdfData?>(null) }
    var isReceiving by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var receivingOrderId by remember { mutableStateOf<Long?>(null) }
    var orderToReceive by remember { mutableStateOf<BackendPurchaseOrder?>(null) }
    var expandedOrderId by rememberSaveable { mutableStateOf<Long?>(null) }
    var selectedTab by rememberSaveable { mutableStateOf(0) }
    var orderToDelete by remember { mutableStateOf<BackendPurchaseOrder?>(null) }
    var isDeleting by remember { mutableStateOf(false) }
    var deleteError by remember { mutableStateOf<String?>(null) }
    var showReceiveConfirmation by remember { mutableStateOf(false) }
    var operationMessage by remember { mutableStateOf<String?>(null) }

    val orderLines = items.mapNotNull { item ->
        val quantity = enteredQuantities[item.id]?.toIntOrNull() ?: 0
        if (quantity > 0) PurchaseOrderLine(item, quantity) else null
    }
    val totalUnits = orderLines.sumOf { it.quantity }
    val estimatedTotal = orderLines.sumOf { (enteredPrices[it.item.id]?.toDoubleOrNull() ?: it.item.purchasePrice) * it.quantity }
    val purchaseRequestLines = orderLines.mapNotNull { line ->
        val unitCost = enteredPrices[line.item.id]?.toDoubleOrNull() ?: line.item.purchasePrice
        if (unitCost < 0) null else PurchaseOrderLineRequest(line.item.id, line.quantity, unitCost)
    }
    val hasInvalidPrice = orderLines.any { line ->
        val rawPrice = enteredPrices[line.item.id]
        rawPrice != null && rawPrice.isNotBlank() && (rawPrice.toDoubleOrNull() == null || rawPrice.toDoubleOrNull()!! < 0)
    }
    val visibleItems = remember(items, search) {
        items.filter { item ->
            item.name.contains(search, ignoreCase = true) ||
                    item.barcode.contains(search, ignoreCase = true) ||
                    item.sku.orEmpty().contains(search, ignoreCase = true) ||
                    item.category.contains(search, ignoreCase = true)
        }.sortedWith(compareBy<InventoryItem> { it.currentQuantity > it.threshold }.thenBy { it.name.lowercase(Locale.ROOT) })
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        val snapshot = pdfData
        pdfData = null
        if (uri != null && snapshot != null) {
            val saved = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { output ->
                    writePurchaseOrderPdf(output, snapshot)
                } ?: error("Could not open the selected file")
            }.isSuccess
            Toast.makeText(
                context,
                if (saved) "Purchase order PDF saved." else "Could not create the purchase order PDF.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { onRefreshOrders() }

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            TextButton(onClick = onBack) { Text("‹  Back to inventory") }
            Text("Purchase orders", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(
                "Enter a supplier and save the order before sending it. Saved orders stay here until you receive the delivery into inventory.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        item {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(selected = selectedTab == 0, onClick = { selectedTab = 0 }, text = { Text("Create order") })
                Tab(selected = selectedTab == 1, onClick = { selectedTab = 1 }, text = { Text("Saved orders (${savedOrders.size})") })
            }
        }
        if (operationMessage != null) {
            item { Text(operationMessage.orEmpty(), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyMedium) }
        }
        if (selectedTab == 0) {
        item {
            OutlinedTextField(
                value = supplier,
                onValueChange = { supplier = it },
                label = { Text("Supplier name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        item {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                label = { Text("Search products") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        if (visibleItems.isEmpty()) {
            item { Text("No products match your search.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(visibleItems, key = { it.id }) { item ->
            val sizeLabel = ProductSizeCatalog.displayLabel(item.sizeCode)
            val colorLabel = ProductColorCatalog.displayLabel(item.colorCode, item.colorName)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(item.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val variant = listOfNotNull(
                                colorLabel.takeUnless { item.colorCode.equals("NA", true) },
                                sizeLabel.takeUnless { item.sizeCode.equals("NA", true) }
                            ).joinToString(" · ")
                            Text(
                                listOf(item.category, variant).filter(String::isNotBlank).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                "SKU ${item.sku.orEmpty()} · ₹${formatRupees(item.purchasePrice)} each",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(horizontalAlignment = Alignment.End) {
                            Text("Available", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(item.currentQuantity.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        }
                    }
                    OutlinedTextField(
                        value = enteredQuantities[item.id].orEmpty(),
                        onValueChange = { input ->
                            val quantity = input.filter(Char::isDigit).take(6)
                            if (quantity.isBlank() || quantity.toIntOrNull() == 0) enteredQuantities.remove(item.id)
                            else enteredQuantities[item.id] = quantity
                            operationMessage = null
                        },
                        label = { Text("Quantity to order") },
                        placeholder = { Text("Enter quantity") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    if ((enteredQuantities[item.id]?.toIntOrNull() ?: 0) > 0) {
                        OutlinedTextField(
                            value = enteredPrices[item.id] ?: item.purchasePrice.toString(),
                            onValueChange = { input ->
                                val normalized = input.filter { it.isDigit() || it == '.' }.let { value ->
                                    val firstDot = value.indexOf('.')
                                    if (firstDot < 0) value else value.take(firstDot + 1) + value.drop(firstDot + 1).replace(".", "")
                                }.take(12)
                                enteredPrices[item.id] = normalized
                                operationMessage = null
                            },
                            label = { Text("Unit purchase price (₹)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        item {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${orderLines.size} products · $totalUnits units", fontWeight = FontWeight.SemiBold)
                    Text("Estimated purchase total: ₹${formatRupees(estimatedTotal)}")
                }
            }
        }
        item {
            Button(
                enabled = supplier.isNotBlank() && orderLines.isNotEmpty() && purchaseRequestLines.size == orderLines.size && !hasInvalidPrice && !isReceiving && !isSaving,
                onClick = {
                    isSaving = true
                    operationMessage = null
                    val updateId = editingOrderId
                    val save: ((BackendPurchaseOrder?, String?) -> Unit) -> Unit = { callback ->
                        if (updateId == null) onCreateOrder(supplier.trim(), purchaseRequestLines, callback)
                        else onUpdateOrder(updateId, supplier.trim(), purchaseRequestLines, callback)
                    }
                    save { order, error ->
                        isSaving = false
                        if (order != null) {
                            enteredQuantities.clear()
                            enteredPrices.clear()
                            editingOrderId = null
                            supplier = ""
                            selectedTab = 1
                            operationMessage = if (updateId == null) "Saved ${order.orderNumber}. It has not changed inventory."
                                else "Updated ${order.orderNumber}. Inventory has not changed."
                        } else operationMessage = error ?: "Could not save purchase order."
                    }
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text(if (isSaving) "Saving order…" else if (editingOrderId == null) "Save purchase order" else "Update purchase order") }
        }
        }
        if (selectedTab == 1) {
        item {
            Text("Saved purchase orders", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        }
        if (savedOrders.isEmpty()) {
            item { Text("No saved purchase orders yet.", color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        items(savedOrders, key = { "po-${it.id}" }) { order ->
            Card(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(order.orderNumber, fontWeight = FontWeight.SemiBold)
                            Text("Supplier: ${order.supplierName.ifBlank { "Not specified" }}", style = MaterialTheme.typography.bodySmall)
                            Text("${order.items.size} products · ${order.totalUnits} units · ₹${formatRupees(order.estimatedTotal)}",
                                style = MaterialTheme.typography.bodySmall)
                        }
                        if (order.status == "RECEIVED") {
                            Text("Received", color = MaterialTheme.colorScheme.primary)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = {
                            val created = runCatching { java.time.Instant.parse(order.createdAt).toEpochMilli() }.getOrDefault(System.currentTimeMillis())
                            pdfData = PurchaseOrderPdfData(order.orderNumber, order.supplierName,
                                SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault()).format(Date(created)),
                                order.items.map { PurchaseOrderPdfLine(it.productName, it.sku, it.colorName,
                                    it.sizeCode, it.availableQuantity, it.quantity, it.unitCost) })
                            pdfLauncher.launch("${order.orderNumber}.pdf")
                        }, modifier = Modifier.weight(1f)) { Text("PDF") }
                        OutlinedButton(
                            onClick = { expandedOrderId = if (expandedOrderId == order.id) null else order.id },
                            modifier = Modifier.weight(1f)
                        ) { Text(if (expandedOrderId == order.id) "Close" else "Open") }
                        if (order.status == "OPEN") {
                            Button(onClick = { orderToReceive = order; showReceiveConfirmation = true }, enabled = !isReceiving,
                                modifier = Modifier.weight(1f)) { Text(if (receivingOrderId == order.id) "Receiving…" else "Receive") }
                        }
                    }
                    if (order.status == "OPEN") {
                        OutlinedButton(
                            onClick = {
                                enteredQuantities.clear()
                                enteredPrices.clear()
                                order.items.forEach { line ->
                                    enteredQuantities[line.productId] = line.quantity.toString()
                                    enteredPrices[line.productId] = line.unitCost.toString()
                                }
                                editingOrderId = order.id
                                supplier = order.supplierName
                                selectedTab = 0
                            },
                            enabled = !isSaving && !isReceiving,
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Edit order and prices") }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { orderToDelete = order; deleteError = null }, enabled = !isDeleting) { Text("Delete order") }
                        }
                    }
                    if (expandedOrderId == order.id) {
                        androidx.compose.material3.HorizontalDivider()
                        Text("Order details", fontWeight = FontWeight.SemiBold)
                        order.items.forEach { line ->
                            val variant = listOfNotNull(
                                line.colorName.takeIf(String::isNotBlank),
                                ProductSizeCatalog.displayLabel(line.sizeCode).takeUnless { it.equals("NA", true) }
                            ).joinToString(" · ")
                            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(line.productName, style = MaterialTheme.typography.bodyMedium)
                                    Text(listOfNotNull(line.sku?.takeIf(String::isNotBlank), variant.takeIf(String::isNotBlank))
                                        .joinToString(" · "), style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text("${line.quantity} × ₹${formatRupees(line.unitCost)}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text("Supplier: ${order.supplierName.ifBlank { "Not specified" }}",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Estimated total: ₹${formatRupees(order.estimatedTotal)}", fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        }
    }

    if (showReceiveConfirmation) {
        AlertDialog(
            onDismissRequest = { if (!isReceiving) showReceiveConfirmation = false },
            title = { Text("Receive purchase order?") },
            text = {
                Text("This will add ${orderToReceive?.totalUnits ?: 0} units from ${orderToReceive?.orderNumber.orEmpty()} to the shared inventory. This order can only be received once.")
            },
            confirmButton = {
                Button(
                    enabled = !isReceiving,
                    onClick = {
                        showReceiveConfirmation = false
                        val order = orderToReceive ?: return@Button
                        isReceiving = true
                        receivingOrderId = order.id
                        operationMessage = null
                        onReceiveOrder(order.id) { received, error ->
                            isReceiving = false
                            receivingOrderId = null
                            orderToReceive = null
                            operationMessage = if (received != null) {
                                "Received ${received.orderNumber} into inventory." + (error ?: "")
                            } else error ?: "Could not receive purchase order."
                        }
                    }
                ) { Text("Confirm receipt") }
            },
            dismissButton = {
            TextButton(onClick = { showReceiveConfirmation = false; orderToReceive = null }, enabled = !isReceiving) { Text("Cancel") }
            }
        )
    }

    orderToDelete?.let { order ->
        AlertDialog(
            onDismissRequest = { if (!isDeleting) orderToDelete = null },
            title = { Text("Delete purchase order?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${order.orderNumber} for ${order.supplierName} will be permanently removed. Inventory will not change.")
                    deleteError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            },
            confirmButton = {
                Button(enabled = !isDeleting, onClick = {
                    isDeleting = true
                    onDeleteOrder(order.id) { error ->
                        isDeleting = false
                        if (error == null) {
                            orderToDelete = null
                            operationMessage = "Deleted ${order.orderNumber}."
                        } else {
                            deleteError = error
                            operationMessage = null
                        }
                    }
                }) { Text(if (isDeleting) "Deleting…" else "Delete order") }
            },
            dismissButton = {
                TextButton(enabled = !isDeleting, onClick = { orderToDelete = null }) { Text("Cancel") }
            }
        )
    }
}

private fun formatRupees(value: Double): String = String.format(Locale.getDefault(), "%.2f", value)

private fun writePurchaseOrderPdf(output: OutputStream, data: PurchaseOrderPdfData) {
    val document = PdfDocument()
    val pageWidth = 595
    val pageHeight = 842
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 21f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 11f }
    val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.DKGRAY; textSize = 9f }
    val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.BLACK; textSize = 10f; typeface = android.graphics.Typeface.DEFAULT_BOLD }
    val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.LTGRAY; strokeWidth = 1f }

    fun newPage(pageNumber: Int): PdfDocument.Page = document.startPage(
        PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNumber).create()
    )

    fun drawPageHeading(canvas: Canvas): Float {
        canvas.drawText("Honeynest Purchase Order", 36f, 48f, titlePaint)
        canvas.drawText("Order: ${data.orderNumber}", 36f, 75f, bodyPaint)
        canvas.drawText("Date: ${data.date}", 36f, 94f, bodyPaint)
        canvas.drawText("Supplier: ${data.supplier.ifBlank { "________________________" }}", 36f, 113f, bodyPaint)
        canvas.drawLine(36f, 128f, 559f, 128f, linePaint)
        canvas.drawText("Product / SKU", 36f, 148f, headerPaint)
        canvas.drawText("Avail.", 324f, 148f, headerPaint)
        canvas.drawText("Order", 372f, 148f, headerPaint)
        canvas.drawText("Unit cost", 424f, 148f, headerPaint)
        canvas.drawText("Line total", 500f, 148f, headerPaint)
        canvas.drawLine(36f, 157f, 559f, 157f, linePaint)
        return 178f
    }

    try {
        var pageNumber = 1
        var page = newPage(pageNumber)
        var y = drawPageHeading(page.canvas)
        var total = 0.0

        data.lines.forEach { line ->
            if (y + 44f > 785f) {
                document.finishPage(page)
                pageNumber++
                page = newPage(pageNumber)
                y = drawPageHeading(page.canvas)
            }
            val canvas = page.canvas
            val details = listOfNotNull(
                line.sku?.takeIf(String::isNotBlank)?.let { "SKU $it" },
                line.colorName.takeIf(String::isNotBlank),
                ProductSizeCatalog.displayLabel(line.sizeCode).takeUnless { it.equals("NA", true) }
            ).joinToString(" · ")
            val productName = line.productName.let { if (it.length > 40) it.take(37) + "…" else it }
            val unitCost = line.unitCost
            val lineTotal = unitCost * line.quantity
            total += lineTotal
            canvas.drawText(productName, 36f, y, bodyPaint)
            canvas.drawText(details.take(70), 36f, y + 14f, smallPaint)
            canvas.drawText(line.availableQuantity.toString(), 334f, y + 5f, bodyPaint)
            canvas.drawText(line.quantity.toString(), 380f, y + 5f, bodyPaint)
            canvas.drawText("₹${formatRupees(unitCost)}", 424f, y + 5f, bodyPaint)
            canvas.drawText("₹${formatRupees(lineTotal)}", 500f, y + 5f, bodyPaint)
            y += 43f
            canvas.drawLine(36f, y - 6f, 559f, y - 6f, linePaint)
        }

        if (y + 40f > 805f) {
            document.finishPage(page)
            pageNumber++
            page = newPage(pageNumber)
            y = drawPageHeading(page.canvas)
        }
        page.canvas.drawText("Estimated total: ₹${formatRupees(total)}", 36f, y + 12f, headerPaint)
        page.canvas.drawText("Please confirm prices and availability with the supplier.", 36f, y + 34f, smallPaint)
        document.finishPage(page)
        document.writeTo(output)
    } finally {
        document.close()
    }
}
