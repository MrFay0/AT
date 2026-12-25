package com.asfi.telecom.admin.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.asfi.telecom.admin.model.CashClosing
import com.asfi.telecom.admin.model.Coupon
import com.asfi.telecom.admin.model.CustomerDue
import com.asfi.telecom.admin.model.Deal
import com.asfi.telecom.admin.model.Order
import com.asfi.telecom.admin.model.PendingSyncOp
import com.asfi.telecom.admin.model.Product
import com.asfi.telecom.admin.model.ProductCost
import com.asfi.telecom.admin.model.PromoBanner
import com.asfi.telecom.admin.model.Recharge
import com.asfi.telecom.admin.model.RepairService
import com.asfi.telecom.admin.model.RepairTicket
import com.asfi.telecom.admin.model.RestockBatch
import com.asfi.telecom.admin.model.SaleProfitLog
import com.asfi.telecom.admin.model.StaffInvite
import com.asfi.telecom.admin.model.Transaction
import org.json.JSONObject

/**
 * Offline-first SQLite store compatible with Android 4.1.2 (API 16+).
 * Mirrors every Firestore collection plus a durable sync outbox queue.
 */
class AsfiDbHelper(context: Context) : SQLiteOpenHelper(context, "asfi_telecom_admin.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS docs (
                collection TEXT NOT NULL,
                doc_id TEXT NOT NULL,
                payload TEXT NOT NULL,
                sort_key TEXT NOT NULL,
                updated_ms INTEGER NOT NULL,
                PRIMARY KEY (collection, doc_id)
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_docs_col_sort ON docs(collection, sort_key DESC)")
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS sync_queue (
                queue_id INTEGER PRIMARY KEY AUTOINCREMENT,
                collection TEXT NOT NULL,
                doc_id TEXT NOT NULL,
                op_type TEXT NOT NULL,
                payload TEXT NOT NULL,
                created_ms INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        onCreate(db)
    }

    // ---- Generic Document CRUD ----

    fun upsertRaw(collection: String, docId: String, json: JSONObject, sortKey: String, queueSync: Boolean = true) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        val payload = json.toString()
        val cv = ContentValues().apply {
            put("collection", collection)
            put("doc_id", docId)
            put("payload", payload)
            put("sort_key", sortKey)
            put("updated_ms", now)
        }
        db.insertWithOnConflict("docs", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        if (queueSync) enqueueSync(collection, docId, "upsert", payload)
    }

    fun deleteRaw(collection: String, docId: String, queueSync: Boolean = true) {
        val db = writableDatabase
        db.delete("docs", "collection = ? AND doc_id = ?", arrayOf(collection, docId))
        if (queueSync) enqueueSync(collection, docId, "delete", "")
    }

    fun replaceCollectionRaw(collection: String, items: List<Triple<String, JSONObject, String>>) {
        val db = writableDatabase
        val now = System.currentTimeMillis()
        db.beginTransaction()
        try {
            db.delete("docs", "collection = ?", arrayOf(collection))
            for ((docId, json, sortKey) in items) {
                val cv = ContentValues().apply {
                    put("collection", collection)
                    put("doc_id", docId)
                    put("payload", json.toString())
                    put("sort_key", sortKey)
                    put("updated_ms", now)
                }
                db.insert("docs", null, cv)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun listRaw(collection: String): List<Pair<String, JSONObject>> {
        val out = ArrayList<Pair<String, JSONObject>>()
        val c = readableDatabase.rawQuery(
            "SELECT doc_id, payload FROM docs WHERE collection = ? ORDER BY sort_key DESC, updated_ms DESC",
            arrayOf(collection)
        )
        c.use {
            while (it.moveToNext()) {
                val id = it.getString(0)
                val raw = it.getString(1)
                try {
                    out.add(id to JSONObject(raw))
                } catch (_: Exception) {
                }
            }
        }
        return out
    }

    private fun enqueueSync(collection: String, docId: String, opType: String, payload: String) {
        val db = writableDatabase
        // Deduplicate previous pending op for same document to keep queue tiny
        db.delete("sync_queue", "collection = ? AND doc_id = ?", arrayOf(collection, docId))
        val cv = ContentValues().apply {
            put("collection", collection)
            put("doc_id", docId)
            put("op_type", opType)
            put("payload", payload)
            put("created_ms", System.currentTimeMillis())
        }
        db.insert("sync_queue", null, cv)
    }

    fun getPendingOps(): List<PendingSyncOp> {
        val out = ArrayList<PendingSyncOp>()
        val c = readableDatabase.rawQuery(
            "SELECT queue_id, collection, doc_id, op_type, payload, created_ms FROM sync_queue ORDER BY queue_id ASC",
            null
        )
        c.use {
            while (it.moveToNext()) {
                out.add(
                    PendingSyncOp(
                        queueId = it.getLong(0),
                        collection = it.getString(1),
                        docId = it.getString(2),
                        opType = it.getString(3),
                        payloadJson = it.getString(4),
                        createdAtMs = it.getLong(5)
                    )
                )
            }
        }
        return out
    }

    fun pendingSyncCount(): Int {
        val c = readableDatabase.rawQuery("SELECT COUNT(*) FROM sync_queue", null)
        return c.use { if (it.moveToFirst()) it.getInt(0) else 0 }
    }

    fun removePendingOp(queueId: Long) {
        writableDatabase.delete("sync_queue", "queue_id = ?", arrayOf(queueId.toString()))
    }

    fun clearSyncQueue() {
        writableDatabase.delete("sync_queue", null, null)
    }

    // ---- Typed Accessors ----

    fun getProducts(): List<Product> = listRaw("products").map { JsonCodec.productFromJson(it.second, it.first) }
    fun saveProduct(p: Product, queueSync: Boolean = true) =
        upsertRaw("products", p.id, JsonCodec.productToJson(p), p.updatedAtIso, queueSync)
    fun deleteProduct(id: String, queueSync: Boolean = true) = deleteRaw("products", id, queueSync)

    fun getProductCosts(): List<ProductCost> = listRaw("productCosts").map { JsonCodec.productCostFromJson(it.second, it.first) }
    fun getProductCostsMap(): Map<String, Double> = getProductCosts().associate { it.productId to it.costPrice }
    fun saveProductCost(c: ProductCost, queueSync: Boolean = true) =
        upsertRaw("productCosts", c.productId, JsonCodec.productCostToJson(c), c.updatedAtIso, queueSync)

    fun getServices(): List<RepairService> = listRaw("services").map { JsonCodec.serviceFromJson(it.second, it.first) }
    fun saveService(s: RepairService, queueSync: Boolean = true) =
        upsertRaw("services", s.id, JsonCodec.serviceToJson(s), s.updatedAtIso, queueSync)
    fun deleteService(id: String, queueSync: Boolean = true) = deleteRaw("services", id, queueSync)

    fun getOrders(): List<Order> = listRaw("orders").map { JsonCodec.orderFromJson(it.second, it.first) }
    fun saveOrder(o: Order, queueSync: Boolean = true) =
        upsertRaw("orders", o.id, JsonCodec.orderToJson(o), o.createdAtIso, queueSync)
    fun deleteOrder(id: String, queueSync: Boolean = true) = deleteRaw("orders", id, queueSync)

    fun getRepairs(): List<RepairTicket> = listRaw("repairs").map { JsonCodec.repairFromJson(it.second, it.first) }
    fun saveRepair(r: RepairTicket, queueSync: Boolean = true) =
        upsertRaw("repairs", r.id, JsonCodec.repairToJson(r), r.createdAtIso, queueSync)
    fun deleteRepair(id: String, queueSync: Boolean = true) = deleteRaw("repairs", id, queueSync)

    fun getTransactions(): List<Transaction> = listRaw("transactions").map { JsonCodec.txFromJson(it.second, it.first) }
    fun saveTransaction(t: Transaction, queueSync: Boolean = true) =
        upsertRaw("transactions", t.id, JsonCodec.txToJson(t), "${t.occurredAt}T${t.createdAtIso.takeLast(9)}", queueSync)
    fun deleteTransaction(id: String, queueSync: Boolean = true) = deleteRaw("transactions", id, queueSync)

    fun getDues(): List<CustomerDue> = listRaw("dues").map { JsonCodec.dueFromJson(it.second, it.first) }
    fun saveDue(d: CustomerDue, queueSync: Boolean = true) =
        upsertRaw("dues", d.id, JsonCodec.dueToJson(d), d.updatedAtIso, queueSync)
    fun deleteDue(id: String, queueSync: Boolean = true) = deleteRaw("dues", id, queueSync)

    fun getRecharges(): List<Recharge> = listRaw("recharges").map { JsonCodec.rechargeFromJson(it.second, it.first) }
    fun saveRecharge(r: Recharge, queueSync: Boolean = true) =
        upsertRaw("recharges", r.id, JsonCodec.rechargeToJson(r), "${r.occurredAt}T${r.createdAtIso.takeLast(9)}", queueSync)
    fun deleteRecharge(id: String, queueSync: Boolean = true) = deleteRaw("recharges", id, queueSync)

    fun getCashClosings(): List<CashClosing> = listRaw("cashClosings").map { JsonCodec.closingFromJson(it.second, it.first) }
    fun saveCashClosing(c: CashClosing, queueSync: Boolean = true) =
        upsertRaw("cashClosings", c.id, JsonCodec.closingToJson(c), c.closingDate + c.createdAtIso, queueSync)
    fun deleteCashClosing(id: String, queueSync: Boolean = true) = deleteRaw("cashClosings", id, queueSync)

    fun getRestockBatches(): List<RestockBatch> = listRaw("restockBatches").map { JsonCodec.restockFromJson(it.second, it.first) }
    fun saveRestockBatch(r: RestockBatch, queueSync: Boolean = true) =
        upsertRaw("restockBatches", r.id, JsonCodec.restockToJson(r), r.occurredAt + r.createdAtIso, queueSync)

    fun getDeals(): List<Deal> = listRaw("deals").map { JsonCodec.dealFromJson(it.second, it.first) }
    fun saveDeal(d: Deal, queueSync: Boolean = true) =
        upsertRaw("deals", d.id, JsonCodec.dealToJson(d), d.updatedAtIso, queueSync)
    fun deleteDeal(id: String, queueSync: Boolean = true) = deleteRaw("deals", id, queueSync)

    fun getBanners(): List<PromoBanner> = listRaw("banners").map { JsonCodec.bannerFromJson(it.second, it.first) }
    fun saveBanner(b: PromoBanner, queueSync: Boolean = true) =
        upsertRaw("banners", b.id, JsonCodec.bannerToJson(b), b.sortOrder.toString().padStart(3, '0'), queueSync)
    fun deleteBanner(id: String, queueSync: Boolean = true) = deleteRaw("banners", id, queueSync)

    fun getCoupons(): List<Coupon> = listRaw("coupons").map { JsonCodec.couponFromJson(it.second, it.first) }
    fun saveCoupon(c: Coupon, queueSync: Boolean = true) =
        upsertRaw("coupons", c.id, JsonCodec.couponToJson(c), c.updatedAtIso, queueSync)
    fun deleteCoupon(id: String, queueSync: Boolean = true) = deleteRaw("coupons", id, queueSync)

    fun getStaffInvites(): List<StaffInvite> = listRaw("staffInvites").map { JsonCodec.staffFromJson(it.second, it.first) }
    fun saveStaffInvite(s: StaffInvite, queueSync: Boolean = true) =
        upsertRaw("staffInvites", s.id, JsonCodec.staffToJson(s), s.createdAtIso, queueSync)
    fun deleteStaffInvite(id: String, queueSync: Boolean = true) = deleteRaw("staffInvites", id, queueSync)

    fun getSaleProfitLogs(): List<SaleProfitLog> = listRaw("saleProfitLogs").map { JsonCodec.profitLogFromJson(it.second, it.first) }
    fun saveSaleProfitLog(l: SaleProfitLog, queueSync: Boolean = true) =
        upsertRaw("saleProfitLogs", l.id, JsonCodec.profitLogToJson(l), l.occurredAt + l.createdAtIso, queueSync)

    fun seedStarterIfEmpty(queueSync: Boolean = false) {
        if (getProducts().isEmpty()) {
            val (products, costs) = StarterCatalog.productsWithCosts()
            products.forEach { saveProduct(it, queueSync) }
            costs.forEach { saveProductCost(it, queueSync) }
        }
        if (getServices().isEmpty()) {
            StarterCatalog.services().forEach { saveService(it, queueSync) }
        }
        if (getDeals().isEmpty()) {
            StarterCatalog.deals().forEach { saveDeal(it, queueSync) }
        }
        if (getBanners().isEmpty()) {
            StarterCatalog.banners().forEach { saveBanner(it, queueSync) }
        }
        if (getCoupons().isEmpty()) {
            StarterCatalog.coupons().forEach { saveCoupon(it, queueSync) }
        }
    }
}
