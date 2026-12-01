package com.nutriobox.dutyallocation.data.pmr

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * PMR data: the live PACT BOM feed + the Job/PMR submit + status endpoints on the ops
 * dashboard (same backend the Expo app used). Falls back to a tiny built-in BOM seed when
 * the feed is unreachable so the Plan screen is still usable for a demo.
 */
class PmrRepository {

    private val bomUrl = "https://opsdashboard.sukhnafoods.com/api/costing/bom"
    private val apiBase = "https://opsdashboard.sukhnafoods.com"

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val JSON = "application/json".toMediaType()

    data class SubmitResult(val ok: Boolean, val id: Int, val jobs: Int, val pmrs: Int, val deduped: Boolean, val error: String? = null)

    suspend fun getBoms(): List<Bom> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("$bomUrl?t=${System.currentTimeMillis()}").get().build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw RuntimeException("BOM feed ${resp.code}")
                val j = JSONObject(text)
                val data = j.optJSONArray("data") ?: return@use emptyList<Bom>()
                val rows = (0 until data.length()).map { i ->
                    val row = data.optJSONArray(i) ?: JSONArray()
                    (0 until row.length()).map { c -> row.opt(c) }
                }
                BomTransform.transform(rows).sortedBy { it.name }
            }
        }.getOrElse { seedBoms() }
    }

    suspend fun submit(productionDate: String, createdBy: String, jobs: List<BuiltJob>, pmrs: List<BuiltPmr>, dedupeKey: String): SubmitResult =
        withContext(Dispatchers.IO) {
            val body = JSONObject().apply {
                put("productionDate", productionDate)
                put("createdBy", createdBy)
                put("dedupeKey", dedupeKey)
                put("jobs", JSONArray().apply {
                    jobs.forEach { j ->
                        put(JSONObject().apply {
                            put("bomCode", j.bomCode); put("bomName", j.bomName); put("docName", j.docName)
                            put("batches", j.batches); put("isPack", j.isPack); j.parentBomCode?.let { put("parentBomCode", it) }
                        })
                    }
                })
                put("pmrs", JSONArray().apply {
                    pmrs.forEach { p ->
                        put(JSONObject().apply {
                            put("jobBomCode", p.jobBomCode); put("batchNo", p.batchNo); put("batchQty", p.batchQty)
                            put("bomCode", p.bomCode); put("bomName", p.bomName)
                            put("lines", JSONArray().apply {
                                p.lines.forEach { l ->
                                    put(JSONObject().apply {
                                        put("materialCode", l.materialCode); put("materialName", l.materialName)
                                        put("qty", l.qty); put("uom", l.uom); put("stage", l.stage)
                                    })
                                }
                            })
                        })
                    }
                })
            }
            val req = Request.Builder().url("$apiBase/api/pmr-inbox").post(body.toString().toRequestBody(JSON)).build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) return@withContext SubmitResult(false, 0, 0, 0, false, "HTTP ${resp.code}: $text")
                val j = JSONObject(text)
                SubmitResult(j.optBoolean("ok", true), j.optInt("id"), j.optInt("jobs"), j.optInt("pmrs"), j.optBoolean("deduped", false))
            }
        }

    suspend fun getSubmitted(): List<ProductionSubmission> = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder().url("$apiBase/api/pmr-status").get().build()
            client.newCall(req).execute().use { resp ->
                val text = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) throw RuntimeException("pmr-status ${resp.code}")
                val items = JSONObject(text).optJSONArray("items") ?: JSONArray()
                (0 until items.length()).map { i -> parseSubmission(items.getJSONObject(i)) }
            }
        }.getOrElse { emptyList() }
    }

    private fun parseSubmission(o: JSONObject): ProductionSubmission {
        val payload = o.optJSONObject("payload") ?: JSONObject()
        val result = o.optJSONObject("result") ?: JSONObject()
        val pJobs = payload.optJSONArray("jobs") ?: JSONArray()
        val pPmrs = payload.optJSONArray("pmrs") ?: JSONArray()
        val rJobs = result.optJSONArray("jobs") ?: JSONArray()
        val rPmrs = result.optJSONArray("pmrs") ?: JSONArray()

        val jobNo = HashMap<String, String?>()
        for (i in 0 until rJobs.length()) { val j = rJobs.getJSONObject(i); jobNo[j.optString("bomCode")] = j.opt("jobNo")?.toString() }
        val pmrNo = HashMap<String, String?>()
        for (i in 0 until rPmrs.length()) { val p = rPmrs.getJSONObject(i); pmrNo["${p.optString("jobBomCode")}#${p.optInt("batchNo")}"] = p.opt("pmrNo")?.toString() }

        val jobs = (0 until pJobs.length()).map { i ->
            val j = pJobs.getJSONObject(i)
            SubJob(j.optString("bomCode"), j.optString("docName"), jobNo[j.optString("bomCode")], j.optInt("batches"), j.optBoolean("isPack", false))
        }
        val pmrs = (0 until pPmrs.length()).map { i ->
            val p = pPmrs.getJSONObject(i)
            val mats = p.optJSONArray("lines")?.length() ?: 0
            SubPmr(p.optString("jobBomCode"), p.optInt("batchNo"), pmrNo["${p.optString("jobBomCode")}#${p.optInt("batchNo")}"], mats)
        }
        val postedJobs = (0 until rJobs.length()).count { rJobs.getJSONObject(it).opt("jobNo") != null && rJobs.getJSONObject(it).opt("jobNo") != JSONObject.NULL }
        val postedPmrs = (0 until rPmrs.length()).count {
            val v = rPmrs.getJSONObject(it).opt("pmrNo")
            v != null && v != JSONObject.NULL && !v.toString().startsWith("unconfirmed")
        }
        return ProductionSubmission(
            id = o.optInt("id"), productionDate = o.optString("production_date"), groupName = o.optString("group_name"),
            status = o.optString("status"), note = o.opt("note")?.toString(), jobs = jobs, pmrs = pmrs, postedJobs = postedJobs, postedPmrs = postedPmrs,
        )
    }

    /** Minimal offline BOM seed so Plan works without the live feed (demo only). */
    private fun seedBoms(): List<Bom> = listOf(
        Bom(
            bomCode = "BOM000210", name = "DAL MAKHNI (1 KG)", category = "Gravy", uom = "KG", sizeType = "KG",
            batchSize = 96.0, batchUom = "KG",
            stage1 = listOf(
                BomLine("RM0012", "Black Urad Dal", 8.0, "KG"), BomLine("RM0031", "Rajma", 1.5, "KG"),
            ),
            stage2 = listOf(
                BomLine("RM0104", "Butter (Amul)", 2.0, "KG"), BomLine("RM0220", "Fresh Cream", 1.2, "KG"), BomLine("RM0450", "Dal Makhni Masala", 0.6, "KG"),
            ),
            stage1Out = StageOut(96.0, "KG", "KG"), stage2Out = StageOut(96.0, "KG", "KG"),
        ),
        Bom(
            bomCode = "BOM000311", name = "PANEER BUTTER MASALA (1 KG)", category = "Gravy", uom = "KG", sizeType = "KG",
            batchSize = 80.0, batchUom = "KG",
            stage1 = listOf(BomLine("RM0600", "Paneer Cubes", 10.0, "KG")),
            stage2 = listOf(BomLine("RM0104", "Butter (Amul)", 1.5, "KG"), BomLine("RM0460", "Makhani Gravy Masala", 0.8, "KG")),
            stage1Out = StageOut(80.0, "KG", "KG"), stage2Out = StageOut(80.0, "KG", "KG"),
        ),
    )
}
