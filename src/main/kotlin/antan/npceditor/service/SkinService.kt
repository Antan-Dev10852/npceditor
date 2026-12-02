package antan.npceditor.service

import antan.npceditor.NpcEditorMod
import antan.npceditor.config.ConfigManager
import com.google.gson.JsonParser
import net.minecraft.server.network.ServerPlayerEntity
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.util.Base64
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.imageio.ImageIO

object SkinService {
    class Result(val ok: Boolean, val message: String, val png: ByteArray?, val slim: Boolean, val source: String, val reference: String)

    private class Fetched(val png: ByteArray, val slim: Boolean)

    private val cfg get() = ConfigManager.config.skin
    private val playerName = Regex("[A-Za-z0-9_]{1,16}")
    private val skinPath = Regex("(?:https?:)?//[^\"'\\s>]*minecraftskins\\.com/uploads/skins/[^\"'\\s>]+?\\.png", RegexOption.IGNORE_CASE)
    private val relativeSkinPath = Regex("/uploads/skins/[^\"'\\s>]+?\\.png", RegexOption.IGNORE_CASE)
    private val lastFetch = ConcurrentHashMap<UUID, Long>()
    private val executor = Executors.newFixedThreadPool(2) { r -> Thread(r, "npceditor-skin").also { it.isDaemon = true } }

    private val http: HttpClient by lazy {
        HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(8)).build()
    }

    private fun hostOf(uri: URI): String = (uri.host ?: "").lowercase()

    private fun download(url: String, maxBytes: Int, hosts: Set<String>): ByteArray {
        var uri = URI.create(url.trim())
        repeat(4) {
            if (uri.scheme?.lowercase() != "https") throw IOException("Only https links are allowed.")
            if (hostOf(uri) !in hosts) throw IOException("The host ${hostOf(uri)} is not allowed.")
            val request = HttpRequest.newBuilder(uri)
                .timeout(Duration.ofSeconds(cfg.fetchTimeoutSeconds.toLong().coerceAtLeast(2)))
                .header("User-Agent", cfg.userAgent)
                .GET().build()
            val response = http.send(request, HttpResponse.BodyHandlers.ofInputStream())
            val code = response.statusCode()
            if (code in 300..399) {
                val location = response.headers().firstValue("location").orElseThrow { IOException("Bad redirect.") }
                response.body().close()
                uri = uri.resolve(location)
                return@repeat
            }
            if (code != 200) {
                response.body().close()
                throw IOException("The server answered with HTTP $code.")
            }
            response.body().use { stream ->
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(8192)
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > maxBytes) throw IOException("The download is too large.")
                }
                return out.toByteArray()
            }
        }
        throw IOException("Too many redirects.")
    }

    private fun skinHosts(): Set<String> = cfg.allowedHosts.map { it.lowercase() }.toSet()

    private fun legacyCopy(img: BufferedImage, x: Int, y: Int, offX: Int, offY: Int, w: Int, h: Int) {
        for (i in 0 until w) {
            for (j in 0 until h) {
                val m = w - 1 - i
                img.setRGB(x + offX + m, y + offY + j, img.getRGB(x + i, y + j))
            }
        }
    }

    fun normalize(bytes: ByteArray): ByteArray? {
        if (bytes.isEmpty() || bytes.size > cfg.maxDownloadKb * 1024) return null
        val source = try {
            ImageIO.read(ByteArrayInputStream(bytes))
        } catch (e: Exception) {
            null
        } ?: return null
        if (source.width != 64 || (source.height != 64 && source.height != 32)) return null
        val image = BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB)
        val g = image.createGraphics()
        g.drawImage(source, 0, 0, null)
        g.dispose()
        if (source.height == 32) {
            legacyCopy(image, 4, 16, 16, 32, 4, 4)
            legacyCopy(image, 8, 16, 16, 32, 4, 4)
            legacyCopy(image, 0, 20, 24, 32, 4, 12)
            legacyCopy(image, 4, 20, 16, 32, 4, 12)
            legacyCopy(image, 8, 20, 8, 32, 4, 12)
            legacyCopy(image, 12, 20, 16, 32, 4, 12)
            legacyCopy(image, 44, 16, -8, 32, 4, 4)
            legacyCopy(image, 48, 16, -8, 32, 4, 4)
            legacyCopy(image, 40, 20, 0, 32, 4, 12)
            legacyCopy(image, 44, 20, -8, 32, 4, 12)
            legacyCopy(image, 48, 20, -16, 32, 4, 12)
            legacyCopy(image, 52, 20, -8, 32, 4, 12)
        }
        val out = ByteArrayOutputStream()
        if (!ImageIO.write(image, "png", out)) return null
        val result = out.toByteArray()
        return if (result.size > cfg.maxStoredKb * 1024) null else result
    }

    private fun looksSlim(png: ByteArray): Boolean {
        val image = runCatching { ImageIO.read(ByteArrayInputStream(png)) }.getOrNull() ?: return false
        if (image.width != 64 || image.height < 64) return false
        for (x in 54..55) for (y in 20..31) if ((image.getRGB(x, y) ushr 24) != 0) return false
        return true
    }

    private fun fromPlayer(name: String): Fetched {
        if (!cfg.allowPlayerLookup) throw IOException("Player name lookups are disabled.")
        if (!playerName.matches(name)) throw IOException("That is not a valid player name.")
        val profileHosts = setOf("api.mojang.com", "sessionserver.mojang.com")
        val lookup = JsonParser.parseString(String(download("https://api.mojang.com/users/profiles/minecraft/$name", 4096, profileHosts), Charsets.UTF_8)).asJsonObject
        val id = lookup.get("id")?.asString ?: throw IOException("Player '$name' was not found.")
        val profile = JsonParser.parseString(String(download("https://sessionserver.mojang.com/session/minecraft/profile/$id", 65536, profileHosts), Charsets.UTF_8)).asJsonObject
        val value = profile.getAsJsonArray("properties").map { it.asJsonObject }.firstOrNull { it.get("name")?.asString == "textures" }
            ?.get("value")?.asString ?: throw IOException("That player has no skin data.")
        val textures = JsonParser.parseString(String(Base64.getDecoder().decode(value), Charsets.UTF_8)).asJsonObject.getAsJsonObject("textures")
        val skin = textures?.getAsJsonObject("SKIN") ?: throw IOException("That player uses the default skin.")
        val url = skin.get("url").asString.replaceFirst("http://", "https://")
        val slim = skin.getAsJsonObject("metadata")?.get("model")?.asString == "slim"
        val png = download(url, cfg.maxDownloadKb * 1024, setOf("textures.minecraft.net"))
        return Fetched(png, slim)
    }

    private fun fromUrl(url: String): Fetched {
        if (!cfg.allowDirectUrl) throw IOException("Direct image links are disabled.")
        val png = download(url, cfg.maxDownloadKb * 1024, skinHosts())
        return Fetched(png, looksSlim(png))
    }

    private fun fromSkindex(input: String): Fetched {
        if (!cfg.allowSkindex) throw IOException("Skindex imports are disabled.")
        val text = input.trim()
        val pageUrl = if (text.all { it.isDigit() } && text.isNotEmpty()) "https://www.minecraftskins.com/skin/$text/" else text
        if (pageUrl.lowercase().endsWith(".png")) {
            val png = download(pageUrl, cfg.maxDownloadKb * 1024, skinHosts())
            return Fetched(png, looksSlim(png))
        }
        val html = String(download(pageUrl, cfg.maxPageKb * 1024, skinHosts()), Charsets.UTF_8)
        val absolute = skinPath.find(html)?.value
        val imageUrl = when {
            absolute != null -> if (absolute.startsWith("//")) "https:$absolute" else absolute.replaceFirst("http://", "https://")
            else -> relativeSkinPath.find(html)?.value?.let { "https://www.minecraftskins.com$it" }
        }
        if (imageUrl != null) {
            val png = download(imageUrl, cfg.maxDownloadKb * 1024, skinHosts())
            return Fetched(png, looksSlim(png))
        }
        val id = Regex("/skin/(\\d+)").find(pageUrl)?.groupValues?.get(1)
            ?: throw IOException("Could not find the skin image on that page. Paste the direct image link instead.")
        val png = download("https://www.minecraftskins.com/skin/download/$id", cfg.maxDownloadKb * 1024, skinHosts())
        return Fetched(png, looksSlim(png))
    }

    fun request(player: ServerPlayerEntity, source: String, value: String): String? {
        if (!cfg.enabled) return "Player skins are disabled on this server."
        val trimmed = value.trim()
        if (trimmed.isEmpty() || trimmed.length > 300) return "Enter a player name or a link first."
        if (source !in setOf("player", "skindex", "url")) return "Unknown skin source."
        val now = System.currentTimeMillis()
        val last = lastFetch[player.uuid] ?: 0L
        val wait = cfg.fetchCooldownSeconds * 1000L - (now - last)
        if (wait > 0) return "Please wait ${wait / 1000 + 1}s before fetching again."
        lastFetch[player.uuid] = now
        val server = player.server
        val uuid = player.uuid
        executor.execute {
            val result = try {
                val fetched = when (source) {
                    "player" -> fromPlayer(trimmed)
                    "skindex" -> fromSkindex(trimmed)
                    else -> fromUrl(trimmed)
                }
                val normalized = normalize(fetched.png)
                if (normalized == null) {
                    Result(false, "That image is not a valid 64x64 or 64x32 skin.", null, false, source, trimmed)
                } else {
                    Result(true, "Skin loaded. Save the NPC to apply it.", normalized, fetched.slim, source, trimmed)
                }
            } catch (e: Exception) {
                NpcEditorMod.LOGGER.warn("Skin fetch failed: ${e.message}")
                Result(false, "Skin fetch failed: ${e.message ?: "unknown error"}", null, false, source, trimmed)
            }
            server.execute {
                val target = server.playerManager.getPlayer(uuid) ?: return@execute
                NpcService.sendSkin(target, result)
            }
        }
        return null
    }
}
