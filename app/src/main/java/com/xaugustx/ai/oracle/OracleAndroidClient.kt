package com.xaugustx.ai.oracle

import android.content.Context
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Lado Android del chequeo Oracle (item 30), portado de AgentHub
 * (`nodes.py` check_oracle/oci_api_get): (a) config SIN red estilo
 * `sin_configurar` con faltantes; (b) solo si hay credenciales reales,
 * GET firmado de solo lectura a iaas.{region}.oraclecloud.com para listar
 * instancias del compartment (tenancy). JAMAS aprovisiona ni modifica.
 *
 * La clave .pem se referencia/importa a `files/oci_private_key.pem`
 * (almacenamiento interno privado, allowBackup=false): su contenido solo
 * se lee en memoria para firmar y nunca va a logs, UI ni al repo.
 * Limite documentado: una clave generada en Android Keystore no es
 * exportable y por tanto no puede firmar como clave OCI registrada; por
 * eso la referencia segura aqui es el fichero privado de la app.
 */
object OracleAndroidClient {

    const val PRIVATE_KEY_FILE_NAME: String = "oci_private_key.pem"

    fun privateKeyFile(context: Context, config: OracleConfig): File {
        val ref = config.privateKeyRef.trim()
        if (ref.isEmpty()) return File(context.filesDir, PRIVATE_KEY_FILE_NAME)
        val f = File(ref)
        return if (f.isAbsolute) f else File(context.filesDir, f.name)
    }

    fun keyExists(context: Context, config: OracleConfig): Boolean =
        config.privateKeyRef.isNotBlank() && privateKeyFile(context, config).isFile

    fun configCheck(context: Context, config: OracleConfig): OracleCheckResult =
        OracleConfigCheck.check(config, keyExists(context, config))

    data class OciGetResult(val ok: Boolean, val status: String, val message: String)

    /** GET firmado de solo lectura (listar instancias del tenancy). Llamar fuera del hilo principal. */
    fun getInstancesReadOnly(context: Context, config: OracleConfig): OciGetResult {
        val check = configCheck(context, config)
        if (!check.ok) return OciGetResult(false, check.status, check.message)
        val region = config.region.trim()
        val host = "iaas.$region.oraclecloud.com"
        val compartment = URLEncoder.encode(config.tenancyOcid.trim(), "UTF-8")
        val path = "/20160918/instances?compartmentId=$compartment"
        val dateFmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
        }
        val date = dateFmt.format(Date())
        val pem = try {
            privateKeyFile(context, config).readText(Charsets.UTF_8)
        } catch (e: Exception) {
            return OciGetResult(false, "error", "No se pudo leer la clave OCI referenciada.")
        }
        val (n, d) = try {
            OciSigner.loadRsaPrivateKey(pem)
        } catch (e: Exception) {
            return OciGetResult(false, "error", "Clave OCI invalida: ${e.message}")
        }
        val auth = OciSigner.buildAuthorizationHeader(
            method = "GET", requestTarget = path, host = host, date = date,
            userOcid = config.userOcid.trim(), fingerprint = config.fingerprint.trim(), n = n, d = d,
        )
        val conn = (URL("https://$host$path").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 15_000
            readTimeout = 15_000
            setRequestProperty("Authorization", auth)
            setRequestProperty("date", date)
            setRequestProperty("Accept", "application/json")
        }
        return try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader(Charsets.UTF_8)?.readText().orEmpty()
            if (code in 200..299) {
                OciGetResult(true, "ok", "OCI GET $code en $host (solo lectura): listado de instancias recibido.")
            } else {
                OciGetResult(false, "error", "OCI HTTP $code en $path: ${body.take(300)}")
            }
        } catch (e: Exception) {
            OciGetResult(false, "error", "Error OCI en $path: ${e.message}")
        } finally {
            conn.disconnect()
        }
    }
}
