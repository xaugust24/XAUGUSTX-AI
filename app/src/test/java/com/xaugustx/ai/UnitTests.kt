package com.xaugustx.ai

import com.xaugustx.ai.data.ChatMessage
import com.xaugustx.ai.data.ChatTemplate
import com.xaugustx.ai.data.CompatibilityEvaluator
import com.xaugustx.ai.data.CompatibilityLevel
import com.xaugustx.ai.data.ConversationMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.xaugustx.ai.data.AppSettings
import com.xaugustx.ai.data.AppTheme
import com.xaugustx.ai.data.CrisisSignals
import com.xaugustx.ai.data.DiscoveryOrigin
import com.xaugustx.ai.data.ExistingGguf
import com.xaugustx.ai.data.FoundGguf
import com.xaugustx.ai.data.GgufCopyStream
import com.xaugustx.ai.data.GgufDiscovery
import com.xaugustx.ai.data.GgufTransfer
import com.xaugustx.ai.data.GgufTransferException
import com.xaugustx.ai.data.GgufTransferMode
import com.xaugustx.ai.data.ModelCatalog
import com.xaugustx.ai.data.RegistrationKind
import com.xaugustx.ai.data.Sha256
import com.xaugustx.ai.ui.MsnPalette
import com.xaugustx.ai.ui.MsnPalettes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class CompatibilityTest {

    private val gb = 1024L * 1024 * 1024

    @Test
    fun blocksModelThatCannotFitTotalRam() {
        // 7B Q4_K_M ~4,68 GB de pesos: estimado ~6,16 GB (pesos+20%+KV 2048)
        // supera 5 GiB de RAM total -> BLOCKED. (Con 6 GiB seria WARNING.)
        val v = CompatibilityEvaluator.evaluateLoad(
            modelSizeBytes = 4_683_073_632L,
            totalRamBytes = 5 * gb,
            availableRamBytes = 3 * gb,
        )
        assertEquals(CompatibilityLevel.BLOCKED, v.level)
        assertTrue(v.message.contains("imposible"))
    }

    @Test
    fun okWhenRamIsEnough() {
        val v = CompatibilityEvaluator.evaluateLoad(
            modelSizeBytes = 1_117_320_736L, // Qwen2.5 1.5B Q4_K_M
            totalRamBytes = 6 * gb,
            availableRamBytes = 4 * gb,
        )
        assertEquals(CompatibilityLevel.OK, v.level)
    }

    @Test
    fun warnsWhenAvailableRamLow() {
        val v = CompatibilityEvaluator.evaluateLoad(
            modelSizeBytes = 2_497_280_256L, // Qwen3 4B Q4_K_M
            totalRamBytes = 8 * gb,
            availableRamBytes = 1 * gb,
        )
        assertEquals(CompatibilityLevel.WARNING.name, v.level.name)
    }

    @Test
    fun downloadBlockedWithoutSpace() {
        val v = CompatibilityEvaluator.evaluateDownload(
            neededBytes = 4_683_073_632L,
            freeStorageBytes = 1 * gb,
        )
        assertEquals(CompatibilityLevel.BLOCKED, v.level)
    }

    @Test
    fun downloadOkWithSpace() {
        val v = CompatibilityEvaluator.evaluateDownload(
            neededBytes = 1_117_320_736L,
            freeStorageBytes = 10 * gb,
        )
        assertEquals(CompatibilityLevel.OK, v.level)
    }
}

class CatalogTest {

    @Test
    fun primaryQwen3EntryIsPinned() {
        val e = ModelCatalog.byId("qwen3-4b-q4_k_m")!!
        assertEquals("Qwen/Qwen3-4B-GGUF", e.repo)
        assertEquals("Qwen3-4B-Q4_K_M.gguf", e.files.single().fileName)
        assertEquals(2_497_280_256L, e.files.single().sizeBytes)
        assertEquals(
            "7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5",
            e.files.single().sha256
        )
        assertTrue(e.downloadable)
    }

    @Test
    fun everyDownloadableFileHasHttpsAndRealSha() {
        for (entry in ModelCatalog.entries.filter { it.downloadable }) {
            assertTrue(entry.files.isNotEmpty())
            for (f in entry.files) {
                assertTrue(f.url.startsWith("https://huggingface.co/"))
                assertTrue(Sha256.isHex64(f.sha256))
                assertTrue(f.sizeBytes > 0)
                assertTrue(f.fileName.endsWith(".gguf"))
            }
        }
    }

    @Test
    fun nonDownloadableEntriesExplainWhyAndHaveNoInventedUrl() {
        for (entry in ModelCatalog.entries.filter { !it.downloadable }) {
            assertTrue(entry.files.isEmpty())
            assertTrue(!entry.notOfferedReason.isNullOrBlank())
        }
    }

    @Test
    fun allowedHostsAreOnlyHuggingFace() {
        // Allowlist: huggingface.co y subdominios CDN de HF (*.hf.co).
        assertTrue(ModelCatalog.allowedDownloadHosts.all {
            it == "huggingface.co" || it.endsWith(".huggingface.co") || it.endsWith(".hf.co")
        })
    }
}

class ChatTemplateTest {

    @Test
    fun formatsQwenChatMl() {
        val out = ChatTemplate.formatQwenChatMl(
            "System prompt",
            listOf(
                ChatMessage("user", "Hola"),
                ChatMessage("assistant", "Que tal"),
                ChatMessage("user", "Otra pregunta"),
            )
        )
        assertTrue(out.startsWith("<|im_start|>system\nSystem prompt<|im_end|>\n"))
        assertTrue(out.contains("<|im_start|>user\nHola<|im_end|>\n"))
        assertTrue(out.endsWith("<|im_start|>assistant\n"))
    }

    @Test
    fun sha256KnownVector() {
        val f = Files.createTempFile("xaugustx-sha", ".txt").toFile()
        try {
            f.writeText("abc")
            // SHA-256("abc") vector conocido.
            assertEquals(
                "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
                Sha256.ofFile(f)
            )
        } finally {
            f.delete()
        }
    }

    @Test
    fun sha256HexValidation() {
        assertTrue(Sha256.isHex64("a".repeat(64)))
        assertFalse(Sha256.isHex64("xyz"))
        assertFalse(Sha256.isHex64("A".repeat(64)))
    }
}

class ConversationModeTest {

    @Test
    fun friendModeNeverClaimsToBeHuman() {
        val p = ConversationMode.AMIGO.defaultSystemPrompt
        assertTrue(p.contains("NUNCA afirmes ser humano"))
        assertTrue(p.contains("programa de IA"))
    }

    @Test
    fun psychologistModeHasVisibleLimits() {
        val p = ConversationMode.PSICOLOGO.defaultSystemPrompt
        assertTrue(p.contains("NO un psicologo colegiado"))
        assertTrue(p.contains("No hagas diagnosticos"))
        assertTrue(p.contains("No des consejo medico"))
        assertTrue(p.contains("emergencias"))
        assertTrue(ConversationMode.psychologistUiLimits.any { it.contains("colegiado") })
        assertTrue(ConversationMode.psychologistUiLimits.any { it.contains("123") })
    }

    @Test
    fun crisisDetectorCatchesRiskPhrases() {
        assertTrue(CrisisSignals.detectsRisk("a veces pienso en quitarme la vida"))
        assertTrue(CrisisSignals.detectsRisk("quiero morir, no aguanto"))
        assertTrue(CrisisSignals.detectsRisk("esto ya no tiene sentido a mi vida"))
        assertTrue(CrisisSignals.detectsRisk("he pensado en hacerme dano"))
    }

    @Test
    fun crisisDetectorIgnoresNeutralText() {
        assertFalse(CrisisSignals.detectsRisk("hola, cuentame un chiste de programadores"))
        assertFalse(CrisisSignals.detectsRisk("la vida en el campo es tranquila"))
        assertFalse(CrisisSignals.detectsRisk("esto tiene mucho sentido, gracias"))
    }

    @Test
    fun modeParsingDefaultsToNormal() {
        assertEquals(ConversationMode.NORMAL, ConversationMode.fromName(null))
        assertEquals(ConversationMode.AMIGO, ConversationMode.fromName("amigo"))
        assertEquals(ConversationMode.PSICOLOGO, ConversationMode.fromName("PSICOLOGO"))
    }
}

class GgufDiscoveryTest {

    // SHA/tamano reales fijados del Qwen3-4B Q4_K_M del catalogo (ver CatalogTest).
    private val qwenSha = "7485fe6f11af29433bc51cab58009521f205840f5b4ae3a32fa7f92e8534fdf5"
    private val qwenSize = 2_497_280_256L
    private val otherSha = "a".repeat(64)

    private fun found(
        path: String = "/storage/emulated/0/Download/Qwen3-4B-Q4_K_M.gguf",
        fileName: String = "Qwen3-4B-Q4_K_M.gguf",
        size: Long = qwenSize,
        sha: String = qwenSha,
        origin: DiscoveryOrigin = DiscoveryOrigin.MEDIASTORE,
    ) = FoundGguf(path, fileName, size, sha, origin)

    @Test
    fun catalogMatchByShaAndSizeIsVerifiedWithoutDownload() {
        val d = GgufDiscovery.decide(found(), emptyList())
        assertEquals(RegistrationKind.REGISTER_VERIFIED, d.kind)
        assertEquals("qwen3-4b-q4_k_m", d.catalogId)
        assertEquals("Qwen3-4B-Q4_K_M.gguf", d.catalogFileName)
    }

    @Test
    fun sameShaButWrongSizeIsNotVerified() {
        val d = GgufDiscovery.decide(found(size = qwenSize - 1), emptyList())
        assertEquals(RegistrationKind.REGISTER_IMPORTED, d.kind)
        assertEquals(null, d.catalogId)
    }

    @Test
    fun unknownShaRegistersAsImportedNeverVerified() {
        val d = GgufDiscovery.decide(
            found(fileName = "mi-modelo.gguf", size = 123_456L, sha = otherSha),
            emptyList()
        )
        assertEquals(RegistrationKind.REGISTER_IMPORTED, d.kind)
        assertEquals(null, d.catalogId)
    }

    @Test
    fun duplicateByShaDifferentPathIsSkipped() {
        val existing = listOf(
            ExistingGguf("/data/data/com.xaugustx.ai/files/models/Qwen3-4B-Q4_K_M.gguf", qwenSha, qwenSize)
        )
        val d = GgufDiscovery.decide(found(), existing)
        assertEquals(RegistrationKind.SKIP_DUPLICATE, d.kind)
        assertTrue(d.duplicateOfPath!!.contains("files/models"))
    }

    @Test
    fun duplicateByPathAndShaIsSkipped() {
        val path = "/storage/emulated/0/Download/Qwen3-4B-Q4_K_M.gguf"
        val d = GgufDiscovery.decide(found(path = path), listOf(ExistingGguf(path, qwenSha, qwenSize)))
        assertEquals(RegistrationKind.SKIP_DUPLICATE, d.kind)
    }

    @Test
    fun samePathWithoutRecordedShaRegistersAndVerifiesInPlace() {
        val path = "/data/data/com.xaugustx.ai/files/models/Qwen3-4B-Q4_K_M.gguf"
        val d = GgufDiscovery.decide(
            found(path = path, origin = DiscoveryOrigin.OWN_PRIVATE),
            listOf(ExistingGguf(path, null, qwenSize))
        )
        assertEquals(RegistrationKind.REGISTER_VERIFIED, d.kind)
        assertEquals("qwen3-4b-q4_k_m", d.catalogId)
    }

    @Test
    fun planDeduplicatesWithinTheSameScan() {
        val first = found(path = "/storage/emulated/0/Download/a.gguf", fileName = "a.gguf")
        val secondCopy = found(
            path = "/storage/emulated/0/Download/copia-renombrada.gguf",
            fileName = "copia-renombrada.gguf"
        )
        val unknown = found(
            path = "/storage/emulated/0/Download/otro.gguf",
            fileName = "otro.gguf", size = 999L, sha = otherSha,
            origin = DiscoveryOrigin.OWN_EXTERNAL
        )
        val plan = GgufDiscovery.plan(listOf(first, secondCopy, unknown), emptyList())
        assertEquals(RegistrationKind.REGISTER_VERIFIED, plan[0].second.kind)
        assertEquals(RegistrationKind.SKIP_DUPLICATE, plan[1].second.kind)
        assertEquals(RegistrationKind.REGISTER_IMPORTED, plan[2].second.kind)
    }

    @Test
    fun storagePermissionOnlyUpToApi32() {
        assertTrue(GgufDiscovery.needsStoragePermissionForMediaStore(28))
        assertTrue(GgufDiscovery.needsStoragePermissionForMediaStore(32))
        assertFalse(GgufDiscovery.needsStoragePermissionForMediaStore(33))
        assertFalse(GgufDiscovery.needsStoragePermissionForMediaStore(35))
    }

    @Test
    fun ggufNameMatchingIsCaseInsensitiveAndExact() {
        assertTrue(GgufDiscovery.isGgufName("Modelo.GGUF"))
        assertTrue(GgufDiscovery.isGgufName("Qwen3-4B-Q4_K_M.gguf"))
        assertFalse(GgufDiscovery.isGgufName("modelo.gguf.json"))
        assertFalse(GgufDiscovery.isGgufName("modelo.txt"))
    }
}

class GgufTransferTest {

    private fun setup(): Triple<File, File, File> {
        val root = Files.createTempDirectory("xaugustx-transfer").toFile()
        val srcDir = File(root, "origen").apply { mkdirs() }
        val dstDir = File(root, "destino").apply { mkdirs() }
        val source = File(srcDir, "modelo.gguf")
        source.writeText("contenido-gguf-de-prueba-".repeat(4096))
        return Triple(root, source, File(dstDir, "modelo.gguf"))
    }

    @Test
    fun moveDeletesOriginalOnlyAfterVerifiedCopyExists() {
        val (root, source, dest) = setup()
        try {
            var destExistedWhenDeleting = false
            var deleteCalls = 0
            val outcome = GgufTransfer.execute(
                source = source,
                destFile = dest,
                sourceSha256 = Sha256.ofFile(source),
                mode = GgufTransferMode.MOVE,
                deleteSource = { f ->
                    deleteCalls++
                    destExistedWhenDeleting = dest.isFile
                    f.delete()
                },
            )
            assertTrue(outcome.moved)
            assertTrue(outcome.sourceDeleted)
            assertEquals(1, deleteCalls)
            assertTrue("el destino debia existir antes de borrar el origen", destExistedWhenDeleting)
            assertFalse(source.exists())
            assertEquals(Sha256.ofFile(dest), outcome.sha256)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun shaMismatchKeepsOriginalDeletesPartAndNeverDeletes() {
        val (root, source, dest) = setup()
        try {
            var deleteCalls = 0
            val corrupting = GgufCopyStream { _, part ->
                part.writeText("bytes-alterados-no-valen")
                part.length() to Sha256.ofFile(part)
            }
            assertThrows(GgufTransferException::class.java) {
                GgufTransfer.execute(
                    source = source,
                    destFile = dest,
                    sourceSha256 = Sha256.ofFile(source),
                    mode = GgufTransferMode.MOVE,
                    deleteSource = { deleteCalls++; true },
                    copyStream = corrupting,
                )
            }
            assertEquals(0, deleteCalls)
            assertTrue(source.isFile)
            assertTrue(source.readText().startsWith("contenido-gguf-de-prueba-"))
            assertFalse(dest.exists())
            assertFalse(File(dest.parentFile, dest.name + ".part").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun deleteFailureKeepsOriginalAndVerifiedCopy() {
        val (root, source, dest) = setup()
        try {
            val outcome = GgufTransfer.execute(
                source = source,
                destFile = dest,
                sourceSha256 = Sha256.ofFile(source),
                mode = GgufTransferMode.MOVE,
                deleteSource = { false },
            )
            assertTrue(outcome.copied)
            assertFalse(outcome.moved)
            assertEquals("delete_failed", outcome.retainedReason)
            assertTrue(source.isFile)
            assertTrue(dest.isFile)
            assertEquals(Sha256.ofFile(source), Sha256.ofFile(dest))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun copyModeNeverDeletesOriginal() {
        val (root, source, dest) = setup()
        try {
            var deleteCalls = 0
            val outcome = GgufTransfer.execute(
                source = source,
                destFile = dest,
                sourceSha256 = Sha256.ofFile(source),
                mode = GgufTransferMode.COPY,
                deleteSource = { deleteCalls++; it.delete() },
            )
            assertTrue(outcome.copied)
            assertFalse(outcome.moved)
            assertEquals(0, deleteCalls)
            assertTrue(source.isFile && dest.isFile)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun alreadyInDestinationNeitherCopiesNorDeletes() {
        val (root, source, dest) = setup()
        try {
            val destDir = source.parentFile!!
            val sameFile = File(destDir, source.name)
            var copyCalls = 0
            var deleteCalls = 0
            val counting = GgufCopyStream { s, p ->
                copyCalls++
                GgufTransfer.defaultCopyStream.copy(s, p)
            }
            val outcome = GgufTransfer.execute(
                source = source,
                destFile = sameFile,
                sourceSha256 = Sha256.ofFile(source),
                mode = GgufTransferMode.MOVE,
                deleteSource = { deleteCalls++; true },
                copyStream = counting,
            )
            assertFalse(outcome.copied)
            assertFalse(outcome.moved)
            assertEquals("already_in_dest", outcome.retainedReason)
            assertEquals(0, copyCalls)
            assertEquals(0, deleteCalls)
            assertTrue(source.isFile)
            assertTrue(destDir.listFiles()!!.none { it.name.endsWith(".part") })
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun transferModeDefaultsToMove() {
        assertEquals(GgufTransferMode.MOVE, GgufTransferMode.fromName(null))
        assertEquals(GgufTransferMode.MOVE, GgufTransferMode.fromName(""))
        assertEquals(GgufTransferMode.MOVE, GgufTransferMode.fromName("basura"))
        assertEquals(GgufTransferMode.MOVE, GgufTransferMode.fromName("MOVE"))
        assertEquals(GgufTransferMode.COPY, GgufTransferMode.fromName("copy"))
        assertEquals(GgufTransferMode.MOVE, AppSettings().transferMode)
    }
}

class ThemeSelectionTest {

    @Test
    fun themeDefaultsToMsn2003WhenNeverChosen() {
        assertEquals(AppTheme.MSN2003, AppTheme.fromName(null))
        assertEquals(AppTheme.MSN2003, AppTheme.fromName(""))
        assertEquals(AppTheme.MSN2003, AppTheme.fromName("no-existe"))
        assertEquals(AppTheme.MSN2003, AppSettings().appTheme)
        assertEquals(AppTheme.VISTA_DARK, AppTheme.fromName("VISTA_DARK"))
        assertEquals(AppTheme.VISTA_DARK, AppTheme.fromName("vista_dark"))
    }

    @Test
    fun themeSelectionPersistsThroughSettingsNames() {
        val vista = AppSettings(theme = AppTheme.VISTA_DARK.name, ggufTransferMode = GgufTransferMode.COPY.name)
        assertEquals(AppTheme.VISTA_DARK, vista.appTheme)
        assertEquals(GgufTransferMode.COPY, vista.transferMode)
        val classic = AppSettings(theme = AppTheme.MSN2003.name)
        assertEquals(AppTheme.MSN2003, classic.appTheme)
        assertEquals(MsnPalettes.Msn2003, MsnPalettes.forTheme(classic.appTheme))
        assertEquals(MsnPalettes.VistaDark, MsnPalettes.forTheme(vista.appTheme))
    }

    private fun ratio(fg: Color, bg: Color): Float {
        val a = fg.luminance()
        val b = bg.luminance()
        return (maxOf(a, b) + 0.05f) / (minOf(a, b) + 0.05f)
    }

    private fun assertContrast(palette: MsnPalette, fg: Color, bg: Color, what: String, min: Float = 4.5f) {
        val r = ratio(fg, bg)
        assertTrue("$what (${palette.dark}) ratio=$r < $min", r >= min)
    }

    @Test
    fun bothPalettesMeetNormalTextContrast() {
        for (palette in listOf(MsnPalettes.Msn2003, MsnPalettes.VistaDark)) {
            assertContrast(palette, palette.textMain, palette.card, "textMain/card")
            assertContrast(palette, palette.textMain, palette.paneBackground, "textMain/pane")
            assertContrast(palette, palette.textMain, palette.cardPale, "textMain/cardPale")
            assertContrast(palette, palette.textMain, palette.inputBackground, "textMain/input")
            assertContrast(palette, palette.textMain, palette.userBubble, "textMain/userBubble")
            assertContrast(palette, palette.textMuted, palette.card, "textMuted/card")
            assertContrast(palette, palette.textMuted, palette.paneBackground, "textMuted/pane")
            assertContrast(palette, palette.primaryDark, palette.paneBackground, "primaryDark/pane")
            assertContrast(palette, palette.primaryDark, palette.card, "primaryDark/card")
            assertContrast(palette, palette.warnText, palette.warnBackground, "warnText/warnBg")
            assertContrast(palette, palette.nickAssistant, palette.cardPale, "nickAssistant/cardPale")
            assertContrast(palette, palette.presenceGreenDark, palette.userBubble, "nickUser/userBubble")
            assertContrast(palette, palette.presenceGreenDark, palette.card, "presenceText/card")
            for (bg in palette.glossPrimary) {
                assertContrast(palette, palette.onPrimary, bg, "onPrimary/glossPrimary")
            }
            for (bg in palette.glossSecondary) {
                assertContrast(palette, palette.glossSecondaryText, bg, "glossSecondaryText/glossSecondary")
            }
            for (bg in palette.dangerGloss) {
                assertContrast(palette, Color.White, bg, "white/dangerGloss")
            }
            for (bg in listOf(palette.titleDark, palette.titleMid, palette.titleLight)) {
                assertContrast(palette, palette.onTitle, bg, "onTitle/title")
                assertContrast(palette, palette.titleSubtitle, bg, "titleSubtitle/title")
            }
            // Avatar: texto grande en negrita (18sp) -> umbral 3:1.
            for (bg in palette.avatarGradient) {
                assertContrast(palette, Color.White, bg, "white/avatar", min = 3.0f)
            }
        }
    }
}
