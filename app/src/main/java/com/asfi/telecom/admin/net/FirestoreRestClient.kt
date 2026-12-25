package com.asfi.telecom.admin.net

import com.asfi.telecom.admin.BuildConfig
import com.asfi.telecom.admin.data.AsfiDbHelper
import com.asfi.telecom.admin.data.JsonCodec
import com.asfi.telecom.admin.data.SessionPrefs
import com.asfi.telecom.admin.model.FormatUtil
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.net.ssl.HttpsURLConnection

/**
 * Pure HTTPS REST API client for Firebase Auth + Firestore v1.
 * Zero Firebase SDK dependency -> works on Android 4.1.2 (API 16) using Tls12SocketFactory.
 */
class FirestoreRestClient(
    private val prefs: SessionPrefs,
    private val db: AsfiDbHelper
) {
    private val projectId = BuildConfig.FIREBASE_PROJECT_ID
    private val databaseId = BuildConfig.FIREBASE_DATABASE_ID
    private val apiKey = BuildConfig.FIREBASE_WEB_API_KEY

    private val docsBaseUrl =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents"
    private val runQueryUrl =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents:runQuery"
    private val commitUrl =
        "https://firestore.googleapis.com/v1/projects/$projectId/databases/$databaseId/documents:commit"

    data class SyncResult(
        val success: Boolean,
        val message: String,
        val pulledCount: Int = 0,
        val pushedCount: Int = 0
    )

    private fun openHttps(urlStr: String, method: String): HttpsURLConnection {
        val conn = URL(urlStr).openConnection() as HttpsURLConnection
        Tls12SocketFactory.applyIfLegacy(conn)
        conn.requestMethod = method
        conn.connectTimeout = 15000
        conn.readTimeout = 20000
        conn.setRequestProperty("Accept", "application/json")
        if (method == "POST" || method == "PATCH") {
            conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            conn.doOutput = true
        }
        return conn
    }

    private fun readResponse(conn: HttpsURLConnection): Pair<Int, String> {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val body = if (stream != null) {
            BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { it.readText() }
        } else ""
        return code to body
    }

    private fun ensureFreshToken(): String {
        val now = System.currentTimeMillis()
        if (prefs.idToken.isNotEmpty() && (prefs.tokenExpiresAtMs == 0L || prefs.tokenExpiresAtMs > now + 60000L)) {
            return prefs.idToken
        }
        if (prefs.refreshToken.isNotEmpty()) {
            try {
                val url = "https://securetoken.googleapis.com/v1/token?key=$apiKey"
                val conn = openHttps(url, "POST")
                conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                val payload = "grant_type=refresh_token&refresh_token=${URLEncoder.encode(prefs.refreshToken, "UTF-8")}"
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
                val (code, body) = readResponse(conn)
                if (code == 200) {
                    val j = JSONObject(body)
                    val newId = j.optString("id_token", "")
                    val newRefresh = j.optString("refresh_token", prefs.refreshToken)
                    val expiresIn = j.optString("expires_in", "3600").toLongOrNull() ?: 3600L
                    if (newId.isNotEmpty()) {
                        prefs.idToken = newId
                        prefs.refreshToken = newRefresh
                        prefs.userUid = j.optString("user_id", prefs.userUid)
                        prefs.tokenExpiresAtMs = now + (expiresIn * 1000L)
                        return newId
                    }
                }
            } catch (_: Throwable) {
                // fall through
            }
        }
        return prefs.idToken
    }

    fun signInWithToken(rawToken: String, emailHint: String): SyncResult {
        val token = rawToken.trim()
        if (token.isEmpty()) return SyncResult(false, "Please paste a valid Firebase ID token or refresh token.")
        return try {
            // Try as refresh token first, else verify as ID token via lookup
            if (token.count { it == '.' } < 2) {
                prefs.refreshToken = token
                prefs.idToken = ""
                prefs.tokenExpiresAtMs = 0L
                val idTok = ensureFreshToken()
                if (idTok.isEmpty()) {
                    prefs.clearSession()
                    return SyncResult(false, "Invalid or expired refresh token.")
                }
                lookupUserInfo(idTok, emailHint)
            } else {
                prefs.refreshToken = ""
                prefs.idToken = token
                prefs.tokenExpiresAtMs = 0L
                val res = lookupUserInfo(token, emailHint)
                if (res.success) {
                    SyncResult(true, "${res.message} (1-hour ID token — use a refresh token to stay online permanently)")
                } else {
                    res
                }
            }
        } catch (e: Exception) {
            SyncResult(false, "Network/TLS error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    private fun lookupUserInfo(idToken: String, emailHint: String): SyncResult {
        val url = "https://identitytoolkit.googleapis.com/v1/accounts:lookup?key=$apiKey"
        val conn = openHttps(url, "POST")
        val payload = JSONObject().put("idToken", idToken)
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
        val (code, body) = readResponse(conn)
        if (code != 200) {
            prefs.clearSession()
            return SyncResult(false, "Token verification failed (HTTP $code).")
        }
        val users = JSONObject(body).optJSONArray("users")
        val user = users?.optJSONObject(0)
        if (user == null) {
            prefs.clearSession()
            return SyncResult(false, "No user account found for this token.")
        }
        prefs.userEmail = user.optString("email", emailHint)
        prefs.userUid = user.optString("localId", "")
        prefs.tokenExpiresAtMs = System.currentTimeMillis() + 50 * 60 * 1000L
        prefs.lastSyncError = ""
        return SyncResult(true, "Connected as ${prefs.userEmail}")
    }

    /**
     * Exchanges a Google OAuth ID token (from the website Google Sign-In flow) for a
     * persistent Firebase session using Firebase Auth REST accounts:signInWithIdp.
     */
    fun signInWithGoogleIdToken(googleIdToken: String): SyncResult {
        val tok = googleIdToken.trim()
        if (tok.isEmpty()) return SyncResult(false, "Missing Google ID token.")
        return try {
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=$apiKey"
            val conn = openHttps(url, "POST")
            val postBody = "id_token=${URLEncoder.encode(tok, "UTF-8")}&providerId=google.com"
            val payload = JSONObject()
                .put("postBody", postBody)
                .put("requestUri", BuildConfig.WEB_APP_URL)
                .put("returnSecureToken", true)
                .put("returnIdpCredential", true)
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val (code, body) = readResponse(conn)
            if (code != 200) {
                val errMsg = try {
                    JSONObject(body).optJSONObject("error")?.optString("message", "HTTP $code") ?: "HTTP $code"
                } catch (_: Exception) { "HTTP $code" }
                return SyncResult(false, "Google sign-in failed: $errMsg")
            }
            val j = JSONObject(body)
            prefs.idToken = j.optString("idToken", "")
            prefs.refreshToken = j.optString("refreshToken", "")
            prefs.userEmail = j.optString("email", BuildConfig.BOOTSTRAPPED_OWNER_EMAIL)
            prefs.userUid = j.optString("localId", "")
            val exp = j.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
            prefs.tokenExpiresAtMs = System.currentTimeMillis() + exp * 1000L
            prefs.lastSyncError = ""
            SyncResult(true, "Signed in with Google (${prefs.userEmail})")
        } catch (e: Exception) {
            SyncResult(false, "Network/TLS error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    fun signInWithEmailPassword(email: String, password: String): SyncResult {
        if (email.isBlank() || password.isBlank()) return SyncResult(false, "Enter email and password.")
        return try {
            val url = "https://identitytoolkit.googleapis.com/v1/accounts:signInWithPassword?key=$apiKey"
            val conn = openHttps(url, "POST")
            val payload = JSONObject()
                .put("email", email.trim())
                .put("password", password)
                .put("returnSecureToken", true)
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload.toString()) }
            val (code, body) = readResponse(conn)
            if (code != 200) {
                val errMsg = try {
                    JSONObject(body).optJSONObject("error")?.optString("message", "HTTP $code") ?: "HTTP $code"
                } catch (_: Exception) { "HTTP $code" }
                return SyncResult(false, "Sign-in failed: $errMsg")
            }
            val j = JSONObject(body)
            prefs.idToken = j.optString("idToken", "")
            prefs.refreshToken = j.optString("refreshToken", "")
            prefs.userEmail = j.optString("email", email.trim())
            prefs.userUid = j.optString("localId", "")
            val exp = j.optString("expiresIn", "3600").toLongOrNull() ?: 3600L
            prefs.tokenExpiresAtMs = System.currentTimeMillis() + exp * 1000L
            SyncResult(true, "Signed in as ${prefs.userEmail}")
        } catch (e: Exception) {
            SyncResult(false, "Network/TLS error: ${e.message ?: e.javaClass.simpleName}")
        }
    }

    /**
     * Pulls public catalog collections even without sign-in, and private admin collections when signed in.
     */
    fun pullAll(): SyncResult {
        var total = 0
        val errors = ArrayList<String>()
        val token = if (prefs.isCloudSignedIn) ensureFreshToken() else ""

        val publicCols = listOf("products", "services", "deals", "banners", "coupons")
        val adminCols = if (token.isNotEmpty()) {
            val cols = ArrayList(
                listOf("orders", "repairs", "transactions", "dues", "recharges", "cashClosings", "restockBatches", "customers")
            )
            if (prefs.isCloudOwnerAccount) {
                cols.addAll(listOf("staffInvites", "productCosts", "saleProfitLogs"))
            }
            cols
        } else emptyList()

        for (col in publicCols + adminCols) {
            try {
                val pulled = pullCollection(col, token, isPublic = col in publicCols)
                total += pulled
            } catch (e: Exception) {
                errors.add("$col: ${e.message}")
            }
        }

        prefs.lastSyncMs = System.currentTimeMillis()
        return if (errors.isEmpty()) {
            prefs.lastSyncError = ""
            SyncResult(true, if (total > 0) "Synced $total update(s)." else "Everything is up to date.", pulledCount = total)
        } else {
            val firstErr = errors.first()
            prefs.lastSyncError = firstErr
            SyncResult(total > 0, "Synced $total item(s) with issue: $firstErr", pulledCount = total)
        }
    }

    private fun extractErrorMessage(code: Int, body: String): String {
        return try {
            val trimmed = body.trim()
            val err = if (trimmed.startsWith("[")) {
                JSONArray(trimmed).optJSONObject(0)?.optJSONObject("error")
            } else {
                JSONObject(trimmed).optJSONObject("error")
            }
            val status = err?.optString("status", "")?.trim().orEmpty()
            val msg = err?.optString("message", "")?.trim().orEmpty().take(120)
            when {
                msg.isNotEmpty() && status.isNotEmpty() -> "HTTP $code ($status): $msg"
                msg.isNotEmpty() -> "HTTP $code: $msg"
                else -> "HTTP $code"
            }
        } catch (_: Exception) {
            "HTTP $code"
        }
    }

    private fun executeRunQuery(collection: String, token: String): Pair<Int, String> {
        val payload = JSONObject().put(
            "structuredQuery",
            JSONObject()
                .put("from", JSONArray().put(JSONObject().put("collectionId", collection)))
                .put("limit", 500)
        ).toString()
        val conn = openHttps(runQueryUrl, "POST")
        if (token.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $token")
        OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(payload) }
        return readResponse(conn)
    }

    private fun pullCollection(collection: String, token: String, isPublic: Boolean): Int {
        var (code, body) = executeRunQuery(collection, token)

        // If a public catalog collection rejects the Bearer header (401/403), retry cleanly without auth
        if ((code == 401 || code == 403) && isPublic && token.isNotEmpty()) {
            val retry = executeRunQuery(collection, "")
            code = retry.first
            body = retry.second
        }

        if (code == 404 || code == 403) {
            // Optional/uncreated collections (like customers) should not break full sync
            if (collection == "customers") return 0
            throw RuntimeException(extractErrorMessage(code, body))
        }
        if (code != 200) {
            throw RuntimeException(extractErrorMessage(code, body))
        }
        val rows = JSONArray(body)
        val batch = ArrayList<Triple<String, JSONObject, String>>()
        for (i in 0 until rows.length()) {
            val row = rows.optJSONObject(i) ?: continue
            val docObj = row.optJSONObject("document") ?: continue
            val fullName = docObj.optString("name", "")
            val docId = fullName.substringAfterLast('/')
            if (docId.isEmpty()) continue
            val fields = docObj.optJSONObject("fields") ?: JSONObject()
            val plain = JsonCodec.firestoreFieldsToJson(fields)
            plain.put("id", docId)
            val sortKey = plain.optString("occurredAt", "")
                .ifEmpty { plain.optString("updatedAt", "") }
                .ifEmpty { plain.optString("createdAt", FormatUtil.nowIsoTimestamp()) }
            batch.add(Triple(docId, plain, sortKey))
        }
        return db.mergeCollectionLatestWins(collection, batch)
    }

    private fun checkDocExists(collection: String, docId: String, token: String): Boolean {
        return try {
            val conn = openHttps("$docsBaseUrl/$collection/$docId", "GET")
            if (token.isNotEmpty()) conn.setRequestProperty("Authorization", "Bearer $token")
            val (code, _) = readResponse(conn)
            code in 200..299
        } catch (_: Exception) {
            false
        }
    }

    private fun clamp(s: String, max: Int): String = FormatUtil.clampString(s, max)

    private fun sanitizeForPush(collection: String, plain: JSONObject) {
        when (collection) {
            "products" -> {
                val nEn = clamp(plain.optString("nameEn", ""), 120).ifEmpty { "Product" }
                val nBn = clamp(plain.optString("nameBn", ""), 120).ifEmpty { nEn }
                val allowedCats = setOf("chargers", "batteries", "headphones", "memory_cards", "sim_cards", "accessories")
                val cat = plain.optString("category", "accessories").let { if (it in allowedCats) it else "accessories" }
                val img = plain.optString("imageUrl", "key:accessories").let {
                    if (it.length > 45000) "key:accessories" else it
                }
                val skuRaw = plain.optString("sku", "").trim().uppercase()
                val sku = if (skuRaw.matches(Regex("^(|[A-Z0-9\\-]{4,24})$"))) skuRaw else ""
                val codeRaw = plain.optString("priceCode", "").trim().uppercase()
                val pCode = if (codeRaw.matches(Regex("^(|[A-Z]{1,2}[A-E][0-9])$"))) codeRaw else ""
                plain.put("nameEn", nEn)
                plain.put("nameBn", nBn)
                plain.put("category", cat)
                plain.put("descriptionEn", clamp(plain.optString("descriptionEn", ""), 400))
                plain.put("descriptionBn", clamp(plain.optString("descriptionBn", ""), 400))
                plain.put("price", FormatUtil.clampPositive(plain.optDouble("price", 0.0)))
                plain.put("costPrice", FormatUtil.clampPositive(plain.optDouble("costPrice", 0.0)))
                plain.put("stock", plain.optInt("stock", 0).coerceIn(0, 1000000))
                plain.put("imageUrl", img)
                plain.put("sku", sku)
                plain.put("priceCode", pCode)
                plain.put("brand", clamp(plain.optString("brand", ""), 60))
                plain.put("compareAtPrice", FormatUtil.clampPositive(plain.optDouble("compareAtPrice", 0.0)))
            }
            "services" -> {
                val tEn = clamp(plain.optString("titleEn", ""), 120).ifEmpty { "Service" }
                val tBn = clamp(plain.optString("titleBn", ""), 120).ifEmpty { tEn }
                plain.put("titleEn", tEn)
                plain.put("titleBn", tBn)
                plain.put("descriptionEn", clamp(plain.optString("descriptionEn", ""), 400))
                plain.put("descriptionBn", clamp(plain.optString("descriptionBn", ""), 400))
                plain.put("turnaroundEn", clamp(plain.optString("turnaroundEn", ""), 60))
                plain.put("turnaroundBn", clamp(plain.optString("turnaroundBn", ""), 60))
            }
            "dues" -> {
                val total = FormatUtil.clampPositive(plain.optDouble("totalAmount", 0.0))
                val paid = FormatUtil.clampPositive(plain.optDouble("paidAmount", 0.0)).coerceAtMost(total)
                val due = FormatUtil.clampPositive(plain.optDouble("dueAmount", 0.0)).coerceAtMost(total)
                plain.put("customerName", clamp(plain.optString("customerName", ""), 100).ifEmpty { "Customer" })
                plain.put("description", clamp(plain.optString("description", ""), 200).ifEmpty { "Shop Due" })
                plain.put("totalAmount", total)
                plain.put("paidAmount", paid)
                plain.put("dueAmount", due)
            }
            "transactions" -> {
                plain.put("category", clamp(plain.optString("category", ""), 60).ifEmpty { "general" })
                plain.put("title", clamp(plain.optString("title", ""), 140).ifEmpty { "Entry" })
                plain.put("customerName", clamp(plain.optString("customerName", ""), 100))
                plain.put("phone", clamp(plain.optString("phone", ""), 20))
                plain.put("notes", clamp(plain.optString("notes", ""), 300))
            }
            "recharges" -> {
                plain.put("customerName", clamp(plain.optString("customerName", ""), 100))
                plain.put("notes", clamp(plain.optString("notes", ""), 250))
            }
            "deals" -> {
                val tEn = clamp(plain.optString("titleEn", ""), 120).ifEmpty { "Deal" }
                plain.put("titleEn", tEn)
                plain.put("titleBn", clamp(plain.optString("titleBn", ""), 120).ifEmpty { tEn })
                plain.put("badgeTextEn", clamp(plain.optString("badgeTextEn", ""), 40))
                plain.put("badgeTextBn", clamp(plain.optString("badgeTextBn", ""), 40))
            }
            "banners" -> {
                val tEn = clamp(plain.optString("titleEn", ""), 120).ifEmpty { "Banner" }
                plain.put("titleEn", tEn)
                plain.put("titleBn", clamp(plain.optString("titleBn", ""), 120).ifEmpty { tEn })
                plain.put("subtitleEn", clamp(plain.optString("subtitleEn", ""), 240))
                plain.put("subtitleBn", clamp(plain.optString("subtitleBn", ""), 240))
                plain.put("ctaLabelEn", clamp(plain.optString("ctaLabelEn", ""), 40))
                plain.put("ctaLabelBn", clamp(plain.optString("ctaLabelBn", ""), 40))
            }
            "coupons" -> {
                plain.put("descriptionEn", clamp(plain.optString("descriptionEn", ""), 160))
                plain.put("descriptionBn", clamp(plain.optString("descriptionBn", ""), 160))
            }
        }
    }

    /**
     * Pushes all queued local mutations to Firestore using commit + REQUEST_TIME server timestamps.
     * Existing docs use updateMask so immutable fields like createdAt stay identical to Firestore.
     */
    fun pushPending(): SyncResult {
        if (!prefs.isCloudSignedIn) {
            return SyncResult(false, "Sign in with a Firebase token/account first to push changes.")
        }
        val token = ensureFreshToken()
        if (token.isEmpty()) return SyncResult(false, "Auth token expired. Please reconnect.")
        val ops = db.getPendingOps()
        if (ops.isEmpty()) return SyncResult(true, "Everything is already synced.", pushedCount = 0)

        var pushed = 0
        val docRootPath = "projects/$projectId/databases/$databaseId/documents"
        for (op in ops) {
            try {
                val writeObj = JSONObject()
                val docName = "$docRootPath/${op.collection}/${op.docId}"
                if (op.opType == "delete") {
                    writeObj.put("delete", docName)
                } else {
                    val plain = JSONObject(op.payloadJson)
                    sanitizeForPush(op.collection, plain)

                    val existsOnServer = checkDocExists(op.collection, op.docId, token)
                    if (existsOnServer && op.collection in IMMUTABLE_COLLECTIONS) {
                        // firestore.rules denies updates to cashClosings & restockBatches once created
                        db.removePendingOp(op.queueId)
                        pushed++
                        continue
                    }

                    val serverTsFields = if (existsOnServer) {
                        updateServerTsFieldsFor(op.collection)
                    } else {
                        createServerTsFieldsFor(op.collection)
                    }

                    val omitKeys = HashSet<String>().apply { add("id") }
                    if (existsOnServer) {
                        val allowedMutable = allowedUpdateFieldsFor(op.collection)
                        if (allowedMutable != null) {
                            val keysIter = plain.keys()
                            val toRemove = ArrayList<String>()
                            while (keysIter.hasNext()) {
                                val k = keysIter.next()
                                if (k != "id" && k !in allowedMutable && k !in serverTsFields) {
                                    toRemove.add(k)
                                }
                            }
                            for (k in toRemove) plain.remove(k)
                        }
                    }

                    val fields = JsonCodec.jsonToFirestoreFields(
                        plain,
                        serverTimestampFields = serverTsFields,
                        omitKeys = omitKeys
                    )
                    val updateObj = JSONObject()
                        .put("name", docName)
                        .put("fields", fields)
                    writeObj.put("update", updateObj)

                    // On update, restrict write to only the fields in update.fields so createdAt is untouched
                    if (existsOnServer) {
                        val maskPaths = JSONArray()
                        val fKeys = fields.keys()
                        while (fKeys.hasNext()) {
                            maskPaths.put(fKeys.next())
                        }
                        writeObj.put("updateMask", JSONObject().put("fieldPaths", maskPaths))
                    }

                    if (serverTsFields.isNotEmpty()) {
                        val transforms = JSONArray()
                        for (f in serverTsFields) {
                            transforms.put(
                                JSONObject()
                                    .put("fieldPath", f)
                                    .put("setToServerValue", "REQUEST_TIME")
                            )
                        }
                        writeObj.put("updateTransforms", transforms)
                    }
                }
                val bodyJson = JSONObject().put("writes", JSONArray().put(writeObj))
                val conn = openHttps(commitUrl, "POST")
                conn.setRequestProperty("Authorization", "Bearer $token")
                OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(bodyJson.toString()) }
                val (code, resp) = readResponse(conn)
                if (code in 200..299) {
                    db.removePendingOp(op.queueId)
                    pushed++
                } else {
                    val msg = extractErrorMessage(code, resp)
                    return SyncResult(pushed > 0, "Push stopped at ${op.collection}/${op.docId}: $msg", pushedCount = pushed)
                }
            } catch (e: Exception) {
                return SyncResult(pushed > 0, "Push error: ${e.message}", pushedCount = pushed)
            }
        }
        prefs.lastSyncMs = System.currentTimeMillis()
        return SyncResult(true, "Pushed $pushed change(s) to cloud.", pushedCount = pushed)
    }

    private fun createServerTsFieldsFor(collection: String): Set<String> = when (collection) {
        "transactions", "recharges", "cashClosings", "restockBatches", "saleProfitLogs" -> setOf("createdAt")
        "productCosts" -> setOf("updatedAt")
        else -> setOf("createdAt", "updatedAt")
    }

    private fun updateServerTsFieldsFor(collection: String): Set<String> = when (collection) {
        "transactions", "recharges", "cashClosings", "restockBatches", "saleProfitLogs" -> emptySet()
        else -> setOf("updatedAt")
    }

    private fun allowedUpdateFieldsFor(collection: String): Set<String>? = when (collection) {
        "products" -> setOf(
            "nameEn", "nameBn", "category", "descriptionEn", "descriptionBn",
            "price", "costPrice", "stock", "imageUrl", "sku", "priceCode",
            "brand", "compareAtPrice", "active"
        )
        "services" -> setOf(
            "titleEn", "titleBn", "category", "descriptionEn", "descriptionBn",
            "estimatedPrice", "turnaroundEn", "turnaroundBn", "active"
        )
        "orders" -> setOf("status", "notes")
        "repairs" -> setOf("status", "estimatedCost", "finalCost", "issueNotes", "warrantyDays", "warrantyExpiresAt")
        "transactions" -> setOf("type", "category", "title", "amount", "paymentMethod", "customerName", "phone", "notes", "occurredAt")
        "dues" -> setOf("customerName", "phone", "description", "totalAmount", "paidAmount", "dueAmount", "status")
        "recharges" -> setOf("paymentStatus", "notes", "commission")
        "staffInvites" -> setOf("displayName", "role", "active")
        "deals" -> setOf("titleEn", "titleBn", "productId", "dealPrice", "originalPrice", "discountPercent", "endsAt", "badgeTextEn", "badgeTextBn", "active")
        "banners" -> setOf("titleEn", "titleBn", "subtitleEn", "subtitleBn", "ctaLabelEn", "ctaLabelBn", "targetPage", "accentTheme", "sortOrder", "active")
        "coupons" -> setOf("discountType", "discountValue", "minOrderAmount", "maxDiscount", "expiresAt", "descriptionEn", "descriptionBn", "active")
        "productCosts" -> setOf("costPrice", "lastUpdatedByEmail")
        "saleProfitLogs" -> setOf("items", "hasCostSnapshot", "totalCostAmount")
        else -> null
    }

    companion object {
        private val IMMUTABLE_COLLECTIONS = setOf("cashClosings", "restockBatches")
    }
}
