package com.localingo.ai

// ModelRegistry.kt
//
// What this file does: it knows what can run, and what it takes to make it run. It knows the catalog (the files the app
// can download) and which of them are installed (checked by size and SHA-256), the learner's keys (through the app's
// Keys), the online providers, the model on the phone (a port the app fills) and the small model. It lists every model
// with the reason one cannot run, and it opens a model when a step starts.
//
// How it fits: the facade (AiReadWrite.kt) makes one registry and passes the setup and Settings questions on to it; it
// also asks it to open a step's model. The registry decides nothing about which model a step uses: that is the app's
// choice (AiReadWrite.setModel). It sends nothing except the one small request that checks a key when the learner
// connects it, and it downloads nothing.

import com.localingo.ai.bert.BertUnderstander
import com.localingo.ai.bert.Pack
import com.localingo.ai.bert.TransformerEncoder
import com.localingo.ai.bert.UnderstandingData
import com.localingo.ai.bert.Workers
import com.localingo.ai.framework.AiFiles
import com.localingo.ai.framework.Catalog
import com.localingo.ai.framework.CatalogEntry
import com.localingo.ai.framework.Check
import com.localingo.ai.framework.DownloadKind
import com.localingo.ai.framework.KeyCheck
import com.localingo.ai.framework.Keys
import com.localingo.ai.framework.ModelException
import com.localingo.ai.framework.ModelId
import com.localingo.ai.framework.ModelInfo
import com.localingo.ai.framework.ModelKind
import com.localingo.ai.framework.ModelPlace
import com.localingo.ai.framework.OpenedModel
import com.localingo.ai.framework.ProblemKind
import com.localingo.ai.framework.StepId
import com.localingo.ai.framework.checkKeyShape
import com.localingo.ai.llm.DemoWriter
import com.localingo.ai.llm.OnlineWriter
import com.localingo.ai.llm.PROVIDERS
import com.localingo.ai.llm.PhoneWriterFactory
import com.localingo.ai.llm.Provider
import com.localingo.ai.llm.ProviderId
import com.localingo.ai.llm.UrlTransport
import com.localingo.ai.llm.Writer
import com.localingo.ai.llm.askProviderAboutKey
import com.localingo.ai.llm.providerOf
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

/**
 * Whether a downloadable model can run now ([canRun]), and when it cannot, the [reason] in plain words.
 */
private class Readiness(val canRun: Boolean, val reason: String?)

/** The bytes in a megabyte as the catalog and the phone count it (1024 x 1024). */
private const val BYTES_PER_MB: Double = 1_048_576.0

/**
 * The registry:
 * - [files]: where the downloaded models and the small model's data are.
 * - [keys]: the learner's keys (the app's encrypted store).
 * - [phone]: opens a language model file on the phone (null: this build cannot).
 * - [catalog]: the files the app can download.
 * - [deviceMemoryMb]: the phone's memory in megabytes (it gives null when that is not known: then memory does not stop
 *   a model).
 * - [demo]: the folder of the Demo's scripted replies (null: the Demo is not offered; only a debug build sets it).
 * - [wrapDemo]: wraps the Demo's writer when it is opened. A debug build uses it to make the Demo slow or fail on
 *   purpose (Developer options); it is never given to a real model.
 */
class ModelRegistry(
    private val files: AiFiles,
    private val keys: Keys,
    private val phone: PhoneWriterFactory?,
    val catalog: Catalog,
    private val deviceMemoryMb: () -> Long?,
    private val demo: File?,
    private val wrapDemo: (Writer) -> Writer,
) : AutoCloseable {

    // Sends the one request that checks a key when the learner connects it.
    private val transport: UrlTransport = UrlTransport()

    // What was opened, by model: opening a model on the phone takes seconds and memory, so it is done once. The map may
    // be used by several threads at once, which a ConcurrentHashMap allows.
    private val opened: ConcurrentHashMap<ModelId, OpenedModel> = ConcurrentHashMap()

    // The threads the small model computes with, made the first time the small model is opened (null until then).
    private var workers: Workers? = null
    private val workersLock = Any()

    // ----- The downloads -----

    /** Where the file of [entry] is kept: the app downloads into this file (or anywhere, and registers it). */
    fun modelFileFor(entry: CatalogEntry): File {
        return File(files.models, entry.fileName)
    }

    // The note written beside a file that was checked: its checksum and size. A file without the note, or one that
    // changed since, is not installed.
    private fun noteFileFor(entry: CatalogEntry): File {
        return File(files.models, entry.fileName + ".verified")
    }

    /** True when the file of [entry] is there and was checked by registerDownloaded (and has not changed since). */
    fun isInstalled(entry: CatalogEntry): Boolean {
        val file = modelFileFor(entry)
        val note = noteFileFor(entry)
        if (!file.isFile || file.length() != entry.sizeBytes || !note.isFile) {
            return false
        }
        return note.readText(Charsets.UTF_8).trim() == "${entry.sha256} ${entry.sizeBytes}"
    }

    /**
     * Checks a [file] the app downloaded for [entry] and, when it is the one the catalog names, moves it to where the
     * module reads it (modelFileFor) and marks it installed. The size is checked first (quick), then the SHA-256 of the
     * whole file, which takes seconds for a large model, so call this away from the main thread. [progress] hears the
     * number of bytes read so far. A file that is not right is refused with the reason and left where it is. Never
     * downloads anything.
     */
    fun registerDownloaded(entry: CatalogEntry, file: File, progress: (Long) -> Unit): Check {
        if (catalog.entry(entry.id) != entry) {
            return Check.refused("${entry.name} is not in the catalog")
        }
        if (!file.isFile) {
            return Check.refused("the file ${file.name} is not there")
        }
        if (file.length() != entry.sizeBytes) {
            return Check.refused(
                "the file has ${file.length()} bytes but ${entry.name} has ${entry.sizeBytes}: " +
                    "the download is not complete or not the right file. Download it again",
            )
        }
        if (sha256Of(file, progress) != entry.sha256) {
            return Check.refused("the file is not the one of ${entry.name} (its checksum differs). Download it again")
        }
        val target = modelFileFor(entry)
        val folder = target.parentFile
        if (folder != null) {
            folder.mkdirs()
        }
        if (file.canonicalFile != target.canonicalFile) {
            // A move is instant on the same disk; a copy is the way across disks.
            try {
                Files.move(file.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } catch (problem: IOException) {
                file.copyTo(target, overwrite = true)
                file.delete()
            }
        }
        noteFileFor(entry).writeText("${entry.sha256} ${entry.sizeBytes}\n", Charsets.UTF_8)
        // A model opened from an older file is forgotten, so the next step opens the new one.
        opened.remove(entry.modelId)
        return Check.ok("${entry.name} is ready")
    }

    /** Removes the file of [entry] and its note, and forgets the model if it was opened. True when a file was removed. */
    fun uninstall(entry: CatalogEntry): Boolean {
        opened.remove(entry.modelId)
        noteFileFor(entry).delete()
        return modelFileFor(entry).delete()
    }

    // ----- The keys -----

    /** The providers of the providers table. */
    fun providers(): List<Provider> {
        return PROVIDERS
    }

    /** True when the learner has connected [provider] (a key is stored). */
    fun isConnected(provider: ProviderId): Boolean {
        val key = keys.get(provider.key)
        return key != null && key.isNotBlank()
    }

    /**
     * Connects the learner's own [key] for [provider]: its shape is checked, then the provider is asked once whether it
     * accepts it (one request to the provider's check address, with nothing about the learner), and only a key the
     * provider accepted is kept, through the app's Keys. It waits for the network (at most 10 seconds), so call it away
     * from the main thread. The key is never logged or written anywhere else.
     */
    fun connect(provider: ProviderId, key: String): KeyCheck {
        val shape = checkKeyShape(key)
        if (!shape.ok) {
            return shape
        }
        val trimmed = key.trim()
        val answer = askProviderAboutKey(providerOf(provider), trimmed, transport)
        if (!answer.ok) {
            return answer
        }
        keys.put(provider.key, trimmed)
        forgetWritersOf(provider)
        return KeyCheck.ok("${providerOf(provider).name} is connected")
    }

    /** Forgets the key of [provider] (and the writers made with it). */
    fun disconnect(provider: ProviderId) {
        keys.remove(provider.key)
        forgetWritersOf(provider)
    }

    // Drops the writers made with the old key of [provider], so the next step makes one with the new key.
    private fun forgetWritersOf(provider: ProviderId) {
        val iterator = opened.keys.iterator()
        while (iterator.hasNext()) {
            val model = iterator.next()
            if (model is ModelId.Online && model.provider == provider.key) {
                iterator.remove()
            }
        }
    }

    // ----- What can run -----

    /** Every model the app may choose, with whether it can run now and, when not, why in plain words. */
    fun models(): List<ModelInfo> {
        // A writer may be set for every step.
        val allSteps = StepId.entries.toList()
        val result = ArrayList<ModelInfo>()

        // The downloadable models: the small model (understanding only) and the phone's language models.
        for (entry in catalog.entries) {
            val readiness = readinessOf(entry)
            if (entry.kind == DownloadKind.BERT_PACK) {
                result.add(ModelInfo(entry.modelId, entry.name, ModelKind.UNDERSTANDING, ModelPlace.PHONE,
                    readiness.canRun, readiness.reason, entry.sizeBytes, listOf(StepId.UNDERSTAND), entry))
            } else {
                result.add(ModelInfo(entry.modelId, entry.name, ModelKind.WRITER, ModelPlace.PHONE,
                    readiness.canRun, readiness.reason, entry.sizeBytes, allSteps, entry))
            }
        }

        // The online models: each model of each provider, which can run once the learner has connected a key.
        for (provider in PROVIDERS) {
            for (model in provider.models) {
                val connected = isConnected(provider.id)
                var reason: String? = null
                if (!connected) {
                    reason = "needs your own free ${provider.name} key (make one at ${provider.keyUrl})"
                }
                result.add(ModelInfo(ModelId.Online(provider.id.key, model), "${provider.name}: $model",
                    ModelKind.WRITER, ModelPlace.ONLINE, connected, reason, null, allSteps))
            }
        }

        // The Demo, only when this build has its scripted replies.
        if (demo != null) {
            result.add(ModelInfo(ModelId.Demo, "Demo (scripted replies)", ModelKind.WRITER, ModelPlace.DEMO, true,
                null, null, allSteps))
        }
        return result
    }

    // Whether the downloadable model of [entry] can run now, and the reason when it cannot. The order of the checks is
    // the order in which the learner can fix them.
    private fun readinessOf(entry: CatalogEntry): Readiness {
        var size = "${entry.megabytes} MB"
        if (entry.gigabytes >= 1) {
            size = String.format("%.1f GB", entry.gigabytes)
        }
        val installed = isInstalled(entry)
        // A phone with less memory than the model declares it needs (CatalogEntry.memoryNeededMb) is told at once,
        // before any download is offered.
        if (hasTooLittleMemory(entry)) {
            var memory = deviceMemoryMb()
            if (memory == null) {
                memory = 0
            }
            // In gigabytes of 1,000,000,000 bytes, the unit the setup page shows sizes and memory in.
            val reason = String.format("needs about %.1f GB of memory; this phone has %.1f GB",
                entry.memoryNeededMb * BYTES_PER_MB / 1_000_000_000.0, memory * BYTES_PER_MB / 1_000_000_000.0)
            return Readiness(false, reason)
        }
        // The address matters only for a download: a file that is installed (copied to the phone by hand, for
        // example) runs whatever its address says.
        if (!installed && !entry.addressIsSet) {
            return Readiness(false, "its download address is not set yet")
        }
        if (!installed && modelFileFor(entry).isFile) {
            return Readiness(false, "downloaded, but not checked yet")
        }
        if (!installed) {
            return Readiness(false, "not downloaded yet ($size)")
        }
        if (entry.kind == DownloadKind.PHONE_MODEL && phone == null) {
            return Readiness(false, "this build cannot run a model on the phone")
        }
        return Readiness(true, null)
    }

    // True when the phone's memory is known and is less than the model of [entry] declares it needs.
    private fun hasTooLittleMemory(entry: CatalogEntry): Boolean {
        val memory = deviceMemoryMb()
        if (memory == null) {
            return false
        }
        return memory < entry.memoryNeededMb
    }

    /** True when [model] can run now (see models()). */
    fun canRun(model: ModelId): Boolean {
        val info = infoOf(model)
        return info != null && info.canRun
    }

    /**
     * Opens [model] and gives back the writer or the understander it becomes. It is opened once and kept. Throws
     * ModelException (NOT_READY) saying what is missing, for a model the app does not have or one that cannot run.
     */
    fun open(model: ModelId): OpenedModel {
        val info = infoOf(model)
        if (info == null) {
            throw ModelException("${model.text} is not a model of this app", null, ProblemKind.NOT_READY)
        }
        if (!info.canRun) {
            throw ModelException("${info.name} cannot run: ${info.reason}", null, ProblemKind.NOT_READY)
        }
        // Only the worker thread opens models, one at a time, so looking first and storing after is safe.
        val earlier = opened[model]
        if (earlier != null) {
            return earlier
        }
        val made = openNow(model, info)
        opened[model] = made
        return made
    }

    // The ModelInfo of [model] in the list of models, or null when the app has no such model.
    private fun infoOf(model: ModelId): ModelInfo? {
        for (info in models()) {
            if (info.id == model) {
                return info
            }
        }
        return null
    }

    // Makes the model [model] (described by [info]): reads a pack, opens a file on the phone, or builds an online
    // writer with the learner's key, or the Demo. A pack or a data file that cannot be read, or a provider that is
    // refused, becomes a ModelException in plain words, naming the model.
    private fun openNow(model: ModelId, info: ModelInfo): OpenedModel {
        try {
            if (model is ModelId.Bert) {
                val pack = Pack.open(modelFileFor(entryOf(info)))
                val encoder = TransformerEncoder(pack, smallModelWorkers())
                val data = UnderstandingData.load(files.understanding)
                return OpenedModel(null, BertUnderstander(encoder, data))
            }
            if (model is ModelId.Phone) {
                val phoneFactory = phone
                if (phoneFactory == null) {
                    throw IllegalStateException("this build cannot run a model on the phone")
                }
                return OpenedModel(phoneFactory.open(modelFileFor(entryOf(info))), null)
            }
            if (model is ModelId.Online) {
                val providerId = ProviderId.fromKey(model.provider)
                if (providerId == null) {
                    throw IllegalStateException("there is no provider \"${model.provider}\"")
                }
                val key = keys.get(model.provider)
                if (key == null) {
                    throw IllegalStateException("no key is stored for ${model.provider}")
                }
                return OpenedModel(OnlineWriter(providerOf(providerId), model.model, key), null)
            }
            // The only kind left is the Demo.
            val demoFolder = demo
            if (demoFolder == null) {
                throw IllegalStateException("this build has no Demo")
            }
            return OpenedModel(wrapDemo(DemoWriter(demoFolder)), null)
        } catch (problem: ModelException) {
            throw problem
        } catch (problem: IllegalArgumentException) {
            throw ModelException("${info.name} cannot be opened: ${problem.message}", null, ProblemKind.NOT_READY)
        }
    }

    // The catalog entry of a downloadable model's [info].
    private fun entryOf(info: ModelInfo): CatalogEntry {
        val entry = info.entry
        if (entry == null) {
            throw IllegalStateException("${info.name} has no catalog entry")
        }
        return entry
    }

    // The small model's threads: at most 4, and never more than the phone has processors. Made once.
    private fun smallModelWorkers(): Workers {
        synchronized(workersLock) {
            val existing = workers
            if (existing != null) {
                return existing
            }
            val made = Workers(minOf(4, Runtime.getRuntime().availableProcessors()))
            workers = made
            return made
        }
    }

    /** Stops using the models that were opened, and ends the small model's threads. */
    override fun close() {
        opened.clear()
        synchronized(workersLock) {
            val existing = workers
            if (existing != null) {
                existing.close()
            }
        }
    }

    // The SHA-256 checksum of [file], as 64 lower-case hexadecimal digits. The file is read in pieces of one megabyte,
    // so a large model is never held in memory; [progress] hears the number of bytes read so far.
    private fun sha256Of(file: File, progress: (Long) -> Unit): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val buffer = ByteArray(1024 * 1024)
        var total = 0L
        val input = file.inputStream()
        try {
            while (true) {
                // read gives the number of bytes it read, or -1 at the end of the file.
                val count = input.read(buffer)
                if (count < 0) {
                    break
                }
                digest.update(buffer, 0, count)
                total = total + count
                progress(total)
            }
        } finally {
            input.close()
        }
        // Each byte of the checksum becomes two hexadecimal digits ("%02x"; a negative byte counts as 128 to 255).
        val hex = StringBuilder()
        for (byte in digest.digest()) {
            hex.append(String.format("%02x", byte))
        }
        return hex.toString()
    }
}
