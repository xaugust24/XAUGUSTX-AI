package com.xaugustx.ai

import com.xaugustx.ai.agent.AgentGovernor
import com.xaugustx.ai.agent.AgentProcessor
import com.xaugustx.ai.agent.AgentTask
import com.xaugustx.ai.agent.EmbeddedFuentesMcpClient
import com.xaugustx.ai.agent.GovernorInput
import com.xaugustx.ai.agent.SourceValidator
import com.xaugustx.ai.agent.TaskStatus
import com.xaugustx.ai.data.BogotaSources
import com.xaugustx.ai.oracle.OciSigner
import com.xaugustx.ai.oracle.OracleConfig
import com.xaugustx.ai.oracle.OracleConfigCheck
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.interfaces.RSAPrivateCrtKey
import java.security.interfaces.RSAPublicKey
import java.util.Base64

class BogotaSourcesTest {

    @Test
    fun registryIntegrityIsClean() {
        assertEquals(emptyList<String>(), BogotaSources.integrityErrors())
        assertTrue(BogotaSources.all.size >= 1)
    }

    @Test
    fun everySourceHasOfficialGovCoUrlAndDate() {
        for (s in BogotaSources.all) {
            assertTrue(s.id.isNotBlank())
            assertTrue(s.url.startsWith("https://"))
            assertTrue("${s.id} host=${s.url}", s.url.contains(".gov.co"))
            assertEquals("2026-12-12", s.verifiedDate)
            assertTrue(s.checklist.isNotEmpty())
        }
    }

    @Test
    fun buscarFindsSisbenSdpFirstForDemoQuery() {
        val hits = BogotaSources.buscar(BogotaSources.DEMO_QUERY)
        assertTrue(hits.isNotEmpty())
        assertTrue(hits.any { it.id == "sisben-sdp-metodologia-4" })
        assertEquals(hits.first(), BogotaSources.obtener(hits.first().id))
    }

    @Test
    fun obtenerUnknownReturnsNull() {
        assertEquals(null, BogotaSources.obtener("no-existe"))
        assertEquals(null, BogotaSources.byId("no-existe"))
    }
}

class SourceValidatorTest {

    private val id = "sisben-sdp-metodologia-4"

    @Test
    fun validCitationVerifies() {
        val answer = "Lleva el recibo ${SourceValidator.citationFor(id)} a la visita."
        val v = SourceValidator.validate(answer, listOf(id))
        assertTrue(v.verified)
        assertEquals(listOf(id), v.citedIds)
    }

    @Test
    fun noCitationIsNoVerificado() {
        val v = SourceValidator.validate("La encuesta se pide el 3 de mayo en la sede de Chapinero con cedula y recibo.", listOf(id))
        assertFalse(v.verified)
        assertTrue(v.reason.contains("NO VERIFICADO"))
    }

    @Test
    fun unknownCitationIsNoVerificado() {
        val v = SourceValidator.validate("Texto [fuente-inventada · verif. 2026-12-12]", listOf(id))
        assertFalse(v.verified)
        assertTrue(v.reason.contains("fuera del registro"))
    }

    @Test
    fun citationNotUsedByTaskIsNoVerificado() {
        val other = "sisben-sol-sdp-registro"
        val v = SourceValidator.validate("Texto ${SourceValidator.citationFor(other)}", listOf(id))
        assertFalse(v.verified)
        assertTrue(v.reason.contains("no usadas"))
    }
}

class AgentGovernorTest {

    private val gb = 1024L * 1024 * 1024

    @Test
    fun lowFreeRamDefersEverything() {
        val d = AgentGovernor.decide(
            GovernorInput(freeRamBytes = 100 * 1024 * 1024, totalRamBytes = 2 * gb, pendingCount = 1)
        )
        assertTrue(d.defer)
        assertFalse(d.canRunLocalLlm)
        assertFalse(d.canRunOfflineTemplate)
        assertTrue(d.reason.contains("RAM libre muy baja"))
    }

    @Test
    fun llamaDoesNotFitFallsBackToTemplateWithoutForcing() {
        // Qwen3-4B Q4_K_M ~2,5 GB de pesos: estimado > RAM libre en gama baja de 2 GB.
        val d = AgentGovernor.decide(
            GovernorInput(
                freeRamBytes = 900 * 1024 * 1024, totalRamBytes = 2 * gb,
                modelSizeBytes = 2_497_280_256L, modelLoaded = true, pendingCount = 2,
            )
        )
        assertFalse(d.canRunLocalLlm)
        assertTrue(d.canRunOfflineTemplate)
        assertFalse(d.defer)
        assertTrue(d.reason.contains("no se fuerza"))
    }

    @Test
    fun enoughRamAllowsLocalLlmSerially() {
        val d = AgentGovernor.decide(
            GovernorInput(
                freeRamBytes = 6 * gb, totalRamBytes = 8 * gb,
                modelSizeBytes = 1_117_320_736L, modelLoaded = true,
            )
        )
        assertTrue(d.canRunLocalLlm)
        assertTrue(d.reason.contains("1 tarea a la vez"))
    }

    @Test
    fun noModelUsesOfflineTemplate() {
        val d = AgentGovernor.decide(
            GovernorInput(freeRamBytes = 1 * gb, totalRamBytes = 2 * gb, modelLoaded = false)
        )
        assertFalse(d.canRunLocalLlm)
        assertTrue(d.canRunOfflineTemplate)
        assertTrue(d.reason.contains("Sin modelo local"))
    }

    @Test
    fun thermalAndLowBatteryAreHonest() {
        val hot = AgentGovernor.decide(
            GovernorInput(freeRamBytes = 4 * gb, totalRamBytes = 8 * gb, thermalStatus = "severe")
        )
        assertTrue(hot.defer)
        assertTrue(hot.reason.contains("termico"))

        val lowBatt = AgentGovernor.decide(
            GovernorInput(
                freeRamBytes = 6 * gb, totalRamBytes = 8 * gb,
                modelSizeBytes = 1_117_320_736L, modelLoaded = true, batteryPercent = 10,
            )
        )
        assertFalse(lowBatt.canRunLocalLlm)
        assertTrue(lowBatt.canRunOfflineTemplate)
        assertTrue(lowBatt.reason.contains("Bateria baja"))
    }
}

class OciSignerTest {

    private fun fakeKeyPair(): Triple<BigInteger, BigInteger, BigInteger> {
        // (n, d, e) de una clave RSA real generada en el test (solo existe aqui).
        val gen = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val pair = gen.generateKeyPair()
        val priv = pair.private as RSAPrivateCrtKey
        val pub = pair.public as RSAPublicKey
        return Triple(pub.modulus, priv.privateExponent, pub.publicExponent)
    }

    @Test
    fun deterministicSignatureVerifiesByPublicExponentReconstruction() {
        val (n, d, e) = fakeKeyPair()
        val message = ("get /20160918/instances/ocid1.instance.oc1..fake\n" +
            "host: iaas.eu-frankfurt-1.oraclecloud.com\n" +
            "date: Fri, 11 Dec 2026 00:00:00 GMT").toByteArray(Charsets.UTF_8)
        val sig = OciSigner.rsaSignPkcs1V15Sha256(message, n, d)
        val sig2 = OciSigner.rsaSignPkcs1V15Sha256(message, n, d)
        assertTrue(sig.contentEquals(sig2)) // determinista PKCS#1 v1.5
        val k = (n.bitLength() + 7) / 8
        assertEquals(k, sig.size)
        val em = BigInteger(1, sig).modPow(e, n).toByteArray()
        val emPadded = if (em.size < k) ByteArray(k - em.size) + em else em
        assertEquals(0, emPadded[0].toInt())
        assertEquals(1, emPadded[1].toInt())
        // DigestInfo SHA-256 (prefijo 19 bytes + digest 32) al final del bloque EMSA.
        val tStart = emPadded.size - 51
        assertTrue(emPadded.copyOfRange(tStart, tStart + 19).contentEquals(
            byteArrayOf(0x30, 0x31, 0x30, 0x0d, 0x06, 0x09, 0x60, 0x86.toByte(), 0x48, 0x01, 0x65, 0x03, 0x04, 0x02, 0x01, 0x05, 0x00, 0x04, 0x20)))
    }

    @Test
    fun signingStringAndAuthorizationHeaderFormat() {
        val host = "iaas.eu-frankfurt-1.oraclecloud.com"
        val date = "Fri, 11 Dec 2026 00:00:00 GMT"
        val signing = OciSigner.buildSigningString("GET", "GET /20160918/instances/ocid1.instance.oc1..fake", host, date)
        assertEquals(
            "get /20160918/instances/ocid1.instance.oc1..fake\nhost: $host\ndate: $date",
            signing,
        )
        val (n, d, _) = fakeKeyPair()
        val auth = OciSigner.buildAuthorizationHeader(
            method = "GET", requestTarget = "/20160918/instances/ocid1.instance.oc1..fake",
            host = host, date = date, userOcid = "ocid1.user.oc1..fake",
            fingerprint = "aa:bb:cc:dd", n = n, d = d,
        )
        assertTrue(auth.startsWith("Signature version=\"1\",keyId=\"ocid1.user.oc1..fake/aa:bb:cc:dd\""))
        assertTrue(auth.contains("algorithm=\"rsa-sha256\""))
        assertTrue(auth.contains("headers=\"(request-target) host date\""))
    }

    @Test
    fun pemPkcs8RoundTripExtractsSameModulusAndExponent() {
        val gen = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }
        val pair = gen.generateKeyPair()
        val priv = pair.private as RSAPrivateCrtKey
        val b64 = Base64.getMimeEncoder(64, "\n".toByteArray()).encodeToString(priv.encoded)
        val pem = "-----BEGIN PRIVATE KEY-----\n$b64\n-----END PRIVATE KEY-----\n"
        val (n, d) = OciSigner.loadRsaPrivateKey(pem)
        assertEquals(priv.modulus, n)
        assertEquals(priv.privateExponent, d)
    }

    @Test
    fun configCheckWithoutNetworkListsMissingSinConfigurar() {
        val empty = OracleConfigCheck.check(OracleConfig(), keyExists = false)
        assertFalse(empty.ok)
        assertEquals("sin_configurar", empty.status)
        assertEquals(5, empty.missingFields.size)
        assertTrue(empty.message.contains("Sin configurar"))

        val full = OracleConfig(
            tenancyOcid = "ocid1.tenancy.oc1..fake", userOcid = "ocid1.user.oc1..fake",
            region = "eu-frankfurt-1", fingerprint = "aa:bb", privateKeyRef = "oci_private_key.pem",
        )
        assertEquals("configurado", OracleConfigCheck.check(full, keyExists = true).status)
        val noKey = OracleConfigCheck.check(full, keyExists = false)
        assertEquals("sin_configurar", noKey.status)
        assertEquals(listOf("private_key_path"), noKey.missingFields)
    }
}

class AgentProcessorTest {

    private val gb = 1024L * 1024 * 1024

    private fun gamaBaja() = GovernorInput(
        freeRamBytes = 700 * 1024 * 1024, totalRamBytes = 2 * gb,
        modelSizeBytes = 0L, modelLoaded = false, batteryPercent = 80, thermalStatus = "none",
    )

    @Test
    fun demoLocalOfflineCompletesWithCitationsChecklistMcpAndReminder() {
        val task = AgentTask(title = "Demo", query = BogotaSources.DEMO_QUERY, isDemo = true)
        val result = AgentProcessor.process(task, gamaBaja(), EmbeddedFuentesMcpClient())
        assertEquals(TaskStatus.DONE.name, result.status)
        assertEquals("LOCAL", result.route)
        assertEquals("plantilla-offline", result.answerKind)
        assertEquals("VERIFICADO", result.validatorVerdict)
        assertTrue(result.citedSourceIds.isNotEmpty())
        assertTrue(result.checklist.any { it.contains("Documento de identidad") })
        assertTrue(result.nextStep.isNotBlank())
        assertTrue(result.reminderText.isNotBlank())
        assertTrue(result.reminderCreated)
        // MCP usado de verdad: buscar_fuentes + al menos un obtener_fuente embebido.
        assertTrue(result.mcpCalls.any { it.tool == "buscar_fuentes" && it.mode == "embebido" })
        assertTrue(result.mcpCalls.any { it.tool == "obtener_fuente" && it.mode == "embebido" })
        assertFalse(result.answer.contains("celebrara") || result.answer.contains("ganaste"))
    }

    @Test
    fun oracleToggleWithoutEndpointStaysPendingNodeWithExactReason() {
        val task = AgentTask(title = "Oracle demo", query = BogotaSources.DEMO_QUERY, sendToOracle = true)
        val result = AgentProcessor.process(task, gamaBaja(), EmbeddedFuentesMcpClient())
        assertEquals(TaskStatus.PENDING_NODE.name, result.status)
        assertEquals("ORACLE", result.route)
        assertTrue(result.answer.contains("Pendiente-de-nodo"))
        assertTrue(result.answer.contains("no se inventa ninguno"))
        assertEquals("NO APLICA", result.validatorVerdict)
    }

    @Test
    fun localLlmWithoutCitationsGetsRevisionAppendedThenVerifies() {
        val task = AgentTask(title = "LLM demo", query = BogotaSources.DEMO_QUERY)
        val input = GovernorInput(
            freeRamBytes = 6 * gb, totalRamBytes = 8 * gb,
            modelSizeBytes = 1_117_320_736L, modelLoaded = true, thermalStatus = "none",
        )
        val result = AgentProcessor.process(task, input, EmbeddedFuentesMcpClient(), localLlm = {
            "Debes llevar tu documento de identidad y un recibo de servicio publico a la Red CADE; la solicitud tambien puede ser virtual."
        })
        assertEquals("llm-local", result.answerKind)
        assertTrue(result.revisionNote.contains("Revision aplicada"))
        assertEquals("VERIFICADO", result.validatorVerdict)
    }

    @Test
    fun deferWhenRamCriticalDoesNotCallMcp() {
        val task = AgentTask(title = "D", query = BogotaSources.DEMO_QUERY)
        val input = GovernorInput(freeRamBytes = 50 * 1024 * 1024, totalRamBytes = 2 * gb)
        val result = AgentProcessor.process(task, input, EmbeddedFuentesMcpClient())
        assertEquals(TaskStatus.DEFERRED.name, result.status)
        assertTrue(result.mcpCalls.isEmpty())
        assertTrue(result.governorReason.contains("RAM libre muy baja"))
    }
}
