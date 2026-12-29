package com.autoledger.app.ai

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.ai.edge.litertlm.Backend
import com.google.ai.edge.litertlm.Contents
import com.google.ai.edge.litertlm.ConversationConfig
import com.google.ai.edge.litertlm.Engine
import com.google.ai.edge.litertlm.EngineConfig
import com.google.ai.edge.litertlm.SamplerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

sealed interface SlmStatus {
    data object NotInstalled : SlmStatus
    data class Ready(val fileName: String, val sizeMb: Long) : SlmStatus
    data class Loading(val fileName: String) : SlmStatus
    data class Loaded(val fileName: String, val backendName: String) : SlmStatus
    data class Error(val message: String) : SlmStatus
}

class LocalSlmEngine(private val context: Context) {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()

    private var engine: Engine? = null
    private var loadedFilePath: String? = null
    private var loadedBackendName: String = ""
    private var idleUnloadJob: Job? = null

    private val _status = MutableStateFlow<SlmStatus>(SlmStatus.NotInstalled)
    val status: StateFlow<SlmStatus> = _status.asStateFlow()

    init {
        refreshModelStatus()
    }

    fun modelsDir(): File {
        val dir = File(context.getExternalFilesDir(null) ?: context.filesDir, "models")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    fun findLocalModelFile(): File? {
        val candidates = modelsDir().listFiles { f ->
            f.isFile && (f.name.endsWith(".litertlm", ignoreCase = true) || f.name.endsWith(".task", ignoreCase = true)) && f.length() > 10_000_000L
        }?.sortedByDescending { it.lastModified() }
        return candidates?.firstOrNull()
    }

    fun refreshModelStatus() {
        val file = findLocalModelFile()
        if (file == null) {
            _status.value = SlmStatus.NotInstalled
        } else if (engine != null && loadedFilePath == file.absolutePath) {
            _status.value = SlmStatus.Loaded(file.name, loadedBackendName)
        } else {
            _status.value = SlmStatus.Ready(file.name, file.length() / (1024L * 1024L))
        }
    }

    suspend fun importModelFromUri(uri: Uri, displayName: String? = null): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val safeName = (displayName?.takeIf { it.endsWith(".litertlm") || it.endsWith(".task") })
                ?: "local_model.litertlm"
            val dest = File(modelsDir(), safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                dest.outputStream().use { output -> input.copyTo(output, bufferSize = 64 * 1024) }
            } ?: error("无法读取所选模型文件")
            unloadNow()
            refreshModelStatus()
            dest
        }
    }

    suspend fun unloadNow() {
        mutex.withLock {
            idleUnloadJob?.cancel()
            idleUnloadJob = null
            runCatching { engine?.close() }
            engine = null
            loadedFilePath = null
            loadedBackendName = ""
            refreshModelStatus()
            Log.i(TAG, "Local SLM unloaded to free memory")
        }
    }

    private fun scheduleIdleUnload() {
        idleUnloadJob?.cancel()
        idleUnloadJob = scope.launch {
            delay(IDLE_UNLOAD_MS)
            unloadNow()
        }
    }

    private suspend fun ensureEngineLocked(): Engine? {
        val file = findLocalModelFile() ?: run {
            _status.value = SlmStatus.NotInstalled
            return null
        }
        if (engine != null && loadedFilePath == file.absolutePath) {
            return engine
        }

        runCatching { engine?.close() }
        engine = null
        _status.value = SlmStatus.Loading(file.name)

        // Try GPU first for Snapdragon 8 Gen 3 speed, fall back cleanly to CPU (XNNPACK/YNNPACK)
        val attempts: List<Pair<String, Backend>> = listOf(
            "GPU" to Backend.GPU(),
            "CPU" to Backend.CPU(),
        )
        var lastError: Throwable? = null
        for ((name, backend) in attempts) {
            try {
                val cfg = EngineConfig(
                    modelPath = file.absolutePath,
                    backend = backend,
                    maxNumTokens = 1536,
                    cacheDir = context.cacheDir.absolutePath,
                )
                val created = Engine(cfg)
                created.initialize()
                engine = created
                loadedFilePath = file.absolutePath
                loadedBackendName = name
                _status.value = SlmStatus.Loaded(file.name, name)
                Log.i(TAG, "LiteRT-LM loaded ${file.name} on $name")
                return created
            } catch (t: Throwable) {
                Log.w(TAG, "LiteRT-LM init failed on $name: ${t.message}")
                lastError = t
            }
        }
        _status.value = SlmStatus.Error(lastError?.localizedMessage ?: "模型初始化失败")
        return null
    }

    fun streamFinancialReport(insight: FinancialInsightSummary): Flow<String> = flow {
        val systemPrompt = "你是严谨、简洁的个人记账财务顾问。只根据用户提供的精确统计数据做中文分析，禁止篡改或编造任何金额数字。直接输出正文，不要输出思考过程。"
        val userPrompt = "/no_think\n请基于以下精确账单统计，输出一份不超过 220 字的中文消费复盘（包含：1. 本期消费特点 2. 重点关注项 3. 两条具体可执行的省钱建议）：\n\n${insight.buildPromptContext()}"
        streamGenerate(systemPrompt, userPrompt, temperature = 0.4).collect { emit(it) }
    }.flowOn(Dispatchers.IO)

    fun streamQueryNarration(answer: LedgerQueryAnswer): Flow<String> = flow {
        val systemPrompt = "你是个人离线记账助手。请基于给出的精确数据库查询结果，用自然、友好的中文一句话到三句话回答用户问题，严禁改动任何金额与笔数。"
        val userPrompt = "/no_think\n${answer.structuredFactsForSlm}\n请用简洁中文直接回答用户："
        streamGenerate(systemPrompt, userPrompt, temperature = 0.3).collect { emit(it) }
    }.flowOn(Dispatchers.IO)

    suspend fun classifyUnknownMerchant(
        merchant: String,
        note: String,
        amountYuan: String,
        candidateCategories: List<String>,
    ): String? = withContext(Dispatchers.IO) {
        if (candidateCategories.isEmpty()) return@withContext null
        val systemPrompt = "你是账单自动分类器。只从给定的分类列表中选出最合适的一个分类名称并原样输出，不要输出任何标点或解释。"
        val userPrompt = buildString {
            appendLine("/no_think")
            appendLine("候选分类：${candidateCategories.joinToString("、")}")
            appendLine("商户：$merchant")
            if (note.isNotBlank()) appendLine("商品/备注：$note")
            appendLine("金额：¥$amountYuan")
            append("最合适的唯一分类名是：")
        }
        val sb = StringBuilder()
        streamGenerate(systemPrompt, userPrompt, temperature = 0.1).collect { chunk ->
            sb.append(chunk)
        }
        val cleaned = stripThinking(sb.toString()).trim()
        candidateCategories.firstOrNull { cleaned == it }
            ?: candidateCategories.firstOrNull { cleaned.contains(it) }
    }

    private fun streamGenerate(
        systemPrompt: String,
        userPrompt: String,
        temperature: Double,
    ): Flow<String> = flow {
        mutex.withLock {
            val activeEngine = ensureEngineLocked() ?: return@withLock
            idleUnloadJob?.cancel()
            try {
                val convConfig = ConversationConfig(
                    systemInstruction = Contents.of(systemPrompt),
                    samplerConfig = SamplerConfig(
                        topK = 20,
                        topP = 0.9,
                        temperature = temperature,
                    ),
                )
                activeEngine.createConversation(convConfig).use { conversation ->
                    val rawBuffer = StringBuilder()
                    var emittedLength = 0
                    conversation.sendMessageAsync(userPrompt).collect { partial ->
                        val token = partial.toString()
                        rawBuffer.append(token)
                        val visible = stripThinkingStreaming(rawBuffer.toString())
                        if (visible.length > emittedLength) {
                            emit(visible.substring(emittedLength))
                            emittedLength = visible.length
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.w(TAG, "SLM generation failed: ${t.message}")
                throw t
            } finally {
                scheduleIdleUnload()
            }
        }
    }

    companion object {
        private const val TAG = "AutoLedgerSLM"
        private const val IDLE_UNLOAD_MS = 45_000L

        internal fun stripThinking(text: String): String =
            text.replace(Regex("""<think>[\s\S]*?</think>"""), "").trim()

        internal fun stripThinkingStreaming(text: String): String {
            val closedRemoved = text.replace(Regex("""<think>[\s\S]*?</think>"""), "")
            val openIdx = closedRemoved.indexOf("<think>")
            return if (openIdx >= 0) {
                closedRemoved.substring(0, openIdx).trimStart()
            } else {
                closedRemoved.trimStart()
            }
        }
    }
}
