package com.example.assistant

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.UnknownHostException

/**
 * Direct HTTPS client for the Gemini REST API using the end user's locally stored API key.
 * - Uses supported Gemini 3.x model (`gemini-3.8-flash`).
 * - Passes the API key strictly in the `x-goog-api-key` header (never in URLs or logs).
 * - Uses structured JSON schemas (`responseMimeType: application/json`) for both Mode A & Mode B.
 */
object GeminiMotionClient {

    private const val MODEL_ID = "gemini-3.8-flash"
    private const val ENDPOINT_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/$MODEL_ID:generateContent"
    private const val REQUEST_TIMEOUT_MS = 55_000L

    suspend fun requestMotionIdeas(
        apiKey: String,
        contextJson: String,
        userGoal: String
    ): Result<MotionIdeasResponse> {
        val systemInstruction = """
            You are a senior motion graphics director assisting a manual After Effects / FrameCut designer.
            You give concise, practical, manual motion-design direction tailored ONLY to the provided composition JSON.
            Never assume auto-edits will occur; give exact numbers the artist can dial in manually:
            - Typography hierarchy and anchor-point placement (in local px offsets).
            - Parenting chains and Follow Delay frame counts (0-30 frames).
            - Slice or Voronoi Shatter timing aligned to existing beat marker frames when markers exist.
            - Exact Cubic-Bezier speed curve handles (x1, y1, x2, y2 where x1,x2 are in [0,1] and y1,y2 in [-0.5, 1.6]).
            - Respect Arabic RTL layers: remind the designer to keep tracking at 0px on Arabic text so letters stay connected.
            Return exactly 3 distinct, actionable concepts in the requested JSON schema.
        """.trimIndent()

        val userPrompt = """
            COMPOSITION CONTEXT (READ-ONLY):
            $contextJson

            DESIGNER GOAL:
            $userGoal
        """.trimIndent()

        val schema = buildIdeasResponseSchema()
        val rawResult = executeGenerateContent(
            apiKey = apiKey,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            responseSchema = schema,
            temperature = 0.65
        )

        return rawResult.mapCatching { text -> parseIdeasResponse(text) }
    }

    suspend fun requestKeyframeDraftJson(
        apiKey: String,
        contextJson: String,
        userGoal: String,
        targetLayerIds: List<String>
    ): Result<String> {
        val systemInstruction = """
            You are a precision motion-graphics keyframe drafter for FrameCut.
            Output ONLY valid JSON conforming strictly to the provided responseSchema.
            Rules:
            1. Only edit layerId values present in TARGET_LAYER_IDS and where locked == false.
            2. All frame numbers must be integers within [0, durationFrames - 1]. Sync key moments to beatMarkers when present.
            3. Allowed property names ONLY:
               POSITION_X, POSITION_Y, SCALE_X, SCALE_Y, ROTATION, OPACITY, TRACKING,
               SLICE_SPLIT_DISTANCE, SLICE_SLIDE_OFFSET, SHATTER_PROGRESS,
               MASK_X, MASK_Y, MASK_WIDTH, MASK_HEIGHT, MASK_ROTATION, MASK_FEATHER.
            4. NEVER output TRACKING keyframes for layers where isArabicRtl == true.
            5. Use realistic composition pixel coordinates matching composition.width and composition.height,
               scales around 0-200%, opacity 0-100%, and expressive Cubic-Bezier handles (easeX1, easeY1, easeX2, easeY2).
            6. Keep drafts clean, minimal, and easy for a human designer to tweak manually (2-4 keyframes per animated track).
        """.trimIndent()

        val targetListStr = targetLayerIds.joinToString(", ")
        val userPrompt = """
            COMPOSITION CONTEXT (READ-ONLY):
            $contextJson

            TARGET_LAYER_IDS (unlocked layers only):
            [$targetListStr]

            REQUESTED STARTING DRAFT:
            $userGoal
        """.trimIndent()

        return executeGenerateContent(
            apiKey = apiKey,
            systemInstruction = systemInstruction,
            userPrompt = userPrompt,
            responseSchema = buildDraftResponseSchema(),
            temperature = 0.35
        )
    }

    private suspend fun executeGenerateContent(
        apiKey: String,
        systemInstruction: String,
        userPrompt: String,
        responseSchema: JSONObject,
        temperature: Double
    ): Result<String> {
        return try {
            withTimeout(REQUEST_TIMEOUT_MS) {
                withContext(Dispatchers.IO) {
                    val body = JSONObject().apply {
                        put(
                            "systemInstruction",
                            JSONObject().put(
                                "parts",
                                JSONArray().put(JSONObject().put("text", systemInstruction))
                            )
                        )
                        put(
                            "contents",
                            JSONArray().put(
                                JSONObject().apply {
                                    put("role", "user")
                                    put("parts", JSONArray().put(JSONObject().put("text", userPrompt)))
                                }
                            )
                        )
                        put(
                            "generationConfig",
                            JSONObject().apply {
                                put("temperature", temperature)
                                put("responseMimeType", "application/json")
                                put("responseSchema", responseSchema)
                            }
                        )
                    }

                    val conn = (URL(ENDPOINT_URL).openConnection() as HttpURLConnection).apply {
                        requestMethod = "POST"
                        connectTimeout = 15_000
                        readTimeout = 50_000
                        doOutput = true
                        setRequestProperty("Content-Type", "application/json; charset=utf-8")
                        setRequestProperty("x-goog-api-key", apiKey)
                    }

                    try {
                        conn.outputStream.use { os ->
                            os.write(body.toString().toByteArray(Charsets.UTF_8))
                            os.flush()
                        }

                        val code = conn.responseCode
                        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                        val responseText = stream?.use { input ->
                            BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText()
                        }.orEmpty()

                        if (code !in 200..299) {
                            val friendly = when (code) {
                                400 -> "Gemini rejected the request (HTTP 400). Check your API key or try a shorter prompt."
                                401, 403 -> "Invalid or unauthorized Gemini API key (HTTP $code). Verify your key in API Key setup."
                                429 -> "Gemini API rate limit reached (HTTP 429). Wait a moment and try again."
                                else -> "Gemini API error (HTTP $code). Manual tools remain unaffected."
                            }
                            return@withContext Result.failure(IllegalStateException(friendly))
                        }

                        val root = JSONObject(responseText)
                        val candidates = root.optJSONArray("candidates")
                        val firstCandidate = candidates?.optJSONObject(0)
                        val parts = firstCandidate?.optJSONObject("content")?.optJSONArray("parts")
                        val text = parts?.optJSONObject(0)?.optString("text", "")?.trim().orEmpty()
                        if (text.isBlank()) {
                            return@withContext Result.failure(IllegalStateException("Gemini returned an empty response."))
                        }
                        Result.success(text)
                    } finally {
                        conn.disconnect()
                    }
                }
            }
        } catch (e: TimeoutCancellationException) {
            Result.failure(IllegalStateException("Request timed out after 55 seconds. Check your connection and try again."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: UnknownHostException) {
            Result.failure(IllegalStateException("Offline: could not reach Gemini API. All manual tools continue working normally."))
        } catch (e: Throwable) {
            Result.failure(IllegalStateException(e.message ?: "Could not reach Gemini API."))
        }
    }

    private fun parseIdeasResponse(rawJson: String): MotionIdeasResponse {
        val cleaned = rawJson.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()
        val root = JSONObject(cleaned)
        val overview = root.optString("overview", "").trim()
        val arr = root.optJSONArray("concepts") ?: JSONArray()
        val concepts = buildList {
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val curvesArr = obj.optJSONArray("bezierCurves") ?: JSONArray()
                val curves = buildList {
                    for (c in 0 until curvesArr.length()) {
                        val cObj = curvesArr.optJSONObject(c) ?: continue
                        add(
                            BezierSuggestion(
                                label = cObj.optString("label", "Curve").take(32),
                                x1 = cObj.optDouble("x1", 0.22).toFloat().coerceIn(0f, 1f),
                                y1 = cObj.optDouble("y1", 1.0).toFloat().coerceIn(-0.6f, 1.8f),
                                x2 = cObj.optDouble("x2", 0.36).toFloat().coerceIn(0f, 1f),
                                y2 = cObj.optDouble("y2", 1.0).toFloat().coerceIn(-0.6f, 1.8f)
                            )
                        )
                    }
                }
                add(
                    MotionIdeaConcept(
                        title = obj.optString("title", "Concept ${i + 1}"),
                        summary = obj.optString("summary", ""),
                        typographyAndAnchor = obj.optString("typographyAndAnchor", ""),
                        parentingAndDelay = obj.optString("parentingAndDelay", ""),
                        effectsTiming = obj.optString("effectsTiming", ""),
                        bezierCurves = curves
                    )
                )
            }
        }
        require(concepts.isNotEmpty()) { "No motion concepts were returned." }
        return MotionIdeasResponse(overview = overview, concepts = concepts.take(3))
    }

    private fun buildIdeasResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("overview", JSONObject().put("type", "STRING"))
                put(
                    "concepts",
                    JSONObject().apply {
                        put("type", "ARRAY")
                        put(
                            "items",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    JSONObject().apply {
                                        put("title", JSONObject().put("type", "STRING"))
                                        put("summary", JSONObject().put("type", "STRING"))
                                        put("typographyAndAnchor", JSONObject().put("type", "STRING"))
                                        put("parentingAndDelay", JSONObject().put("type", "STRING"))
                                        put("effectsTiming", JSONObject().put("type", "STRING"))
                                        put(
                                            "bezierCurves",
                                            JSONObject().apply {
                                                put("type", "ARRAY")
                                                put(
                                                    "items",
                                                    JSONObject().apply {
                                                        put("type", "OBJECT")
                                                        put(
                                                            "properties",
                                                            JSONObject().apply {
                                                                put("label", JSONObject().put("type", "STRING"))
                                                                put("x1", JSONObject().put("type", "NUMBER"))
                                                                put("y1", JSONObject().put("type", "NUMBER"))
                                                                put("x2", JSONObject().put("type", "NUMBER"))
                                                                put("y2", JSONObject().put("type", "NUMBER"))
                                                            }
                                                        )
                                                        put("required", JSONArray(listOf("label", "x1", "y1", "x2", "y2")))
                                                    }
                                                )
                                            }
                                        )
                                    }
                                )
                                put(
                                    "required",
                                    JSONArray(
                                        listOf(
                                            "title",
                                            "summary",
                                            "typographyAndAnchor",
                                            "parentingAndDelay",
                                            "effectsTiming",
                                            "bezierCurves"
                                        )
                                    )
                                )
                            }
                        )
                    }
                )
            }
        )
        put("required", JSONArray(listOf("overview", "concepts")))
    }

    private fun buildDraftResponseSchema(): JSONObject = JSONObject().apply {
        put("type", "OBJECT")
        put(
            "properties",
            JSONObject().apply {
                put("summary", JSONObject().put("type", "STRING"))
                put(
                    "layerEdits",
                    JSONObject().apply {
                        put("type", "ARRAY")
                        put(
                            "items",
                            JSONObject().apply {
                                put("type", "OBJECT")
                                put(
                                    "properties",
                                    JSONObject().apply {
                                        put("layerId", JSONObject().put("type", "STRING"))
                                        put("rationale", JSONObject().put("type", "STRING"))
                                        put("followDelayFrames", JSONObject().put("type", "INTEGER").put("nullable", true))
                                        put("enableSlice", JSONObject().put("type", "BOOLEAN").put("nullable", true))
                                        put("sliceCutAngleDeg", JSONObject().put("type", "NUMBER").put("nullable", true))
                                        put("enableShatter", JSONObject().put("type", "BOOLEAN").put("nullable", true))
                                        put(
                                            "tracks",
                                            JSONObject().apply {
                                                put("type", "ARRAY")
                                                put(
                                                    "items",
                                                    JSONObject().apply {
                                                        put("type", "OBJECT")
                                                        put(
                                                            "properties",
                                                            JSONObject().apply {
                                                                put("property", JSONObject().put("type", "STRING"))
                                                                put(
                                                                    "keyframes",
                                                                    JSONObject().apply {
                                                                        put("type", "ARRAY")
                                                                        put(
                                                                            "items",
                                                                            JSONObject().apply {
                                                                                put("type", "OBJECT")
                                                                                put(
                                                                                    "properties",
                                                                                    JSONObject().apply {
                                                                                        put("frame", JSONObject().put("type", "INTEGER"))
                                                                                        put("value", JSONObject().put("type", "NUMBER"))
                                                                                        put("easeX1", JSONObject().put("type", "NUMBER"))
                                                                                        put("easeY1", JSONObject().put("type", "NUMBER"))
                                                                                        put("easeX2", JSONObject().put("type", "NUMBER"))
                                                                                        put("easeY2", JSONObject().put("type", "NUMBER"))
                                                                                    }
                                                                                )
                                                                                put(
                                                                                    "required",
                                                                                    JSONArray(listOf("frame", "value", "easeX1", "easeY1", "easeX2", "easeY2"))
                                                                                )
                                                                            }
                                                                        )
                                                                    }
                                                                )
                                                            }
                                                        )
                                                        put("required", JSONArray(listOf("property", "keyframes")))
                                                    }
                                                )
                                            }
                                        )
                                    }
                                )
                                put("required", JSONArray(listOf("layerId", "rationale", "tracks")))
                            }
                        )
                    }
                )
            }
        )
        put("required", JSONArray(listOf("summary", "layerEdits")))
    }
}
