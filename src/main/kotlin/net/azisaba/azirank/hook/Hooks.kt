package net.azisaba.azirank.hook

import org.bukkit.Bukkit
import org.bukkit.entity.Player
import java.lang.reflect.Method
import java.util.UUID
import java.util.logging.Level
import java.util.logging.Logger

class McMMOHook(private val logger: Logger) {
    private var online: Method? = null
    private var offline: Method? = null

    val available get() = online != null

    fun init() {
        online = null
        offline = null
        if (Bukkit.getPluginManager().getPlugin("mcMMO")?.isEnabled != true) {
            logger.warning("mcMMO not found; mcmmo-power-level requirements will never be met")
            return
        }
        try {
            val api = Class.forName("com.gmail.nossr50.api.ExperienceAPI")
            online = api.getMethod("getPowerLevel", Player::class.java)
            offline = runCatching { api.getMethod("getPowerLevelOffline", UUID::class.java) }.getOrNull()
        } catch (e: Exception) {
            logger.log(Level.WARNING, "Failed to hook into mcMMO", e)
        }
    }

    fun getPowerLevel(player: Player): Long? = try {
        (online?.invoke(null, player) as? Number)?.toLong()
    } catch (e: Exception) {
        null
    }

    fun getPowerLevelOffline(uuid: UUID): Long? = try {
        (offline?.invoke(null, uuid) as? Number)?.toLong()
    } catch (e: Exception) {
        null
    }
}

class TaxOfficeHook(private val logger: Logger) {
    private class PointsReader(private val manager: Any) {
        private val method = manager.javaClass.getMethod("getPoints", UUID::class.java)

        fun getPoints(uuid: UUID): Long? = (method.invoke(manager, uuid) as? Number)?.toLong()
    }

    @Volatile
    private var taxPoints: PointsReader? = null

    @Volatile
    private var votePoints: PointsReader? = null

    val available get() = taxPoints != null

    fun init(useVotePoints: Boolean) {
        val plugin = Bukkit.getPluginManager().getPlugin("TaxOffice")?.takeIf { it.isEnabled }
        if (plugin == null) {
            taxPoints = null
            votePoints = null
            logger.warning("TaxOffice not found; taxoffice requirements will never be met")
            if (useVotePoints) logger.warning("TaxOffice not found; vote-points requirements will never be met")
            return
        }
        taxPoints = try {
            PointsReader(plugin.javaClass.getMethod("getPointsManager").invoke(plugin))
        } catch (e: Exception) {
            logger.log(Level.WARNING, "Failed to hook into TaxOffice", e)
            null
        }
        votePoints = try {
            PointsReader(plugin.javaClass.getMethod("getVotePointsManager").invoke(plugin))
        } catch (e: NoSuchMethodException) {
            if (useVotePoints) {
                logger.warning("TaxOffice does not expose getVotePointsManager; vote-points requires TaxOffice 1.2.0 or later")
            }
            null
        } catch (e: Exception) {
            logger.log(Level.WARNING, "Failed to hook into TaxOffice vote points", e)
            null
        }
    }

    fun getPoints(uuid: UUID): Long? = readPoints(taxPoints, uuid, "tax")

    fun getVotePoints(uuid: UUID): Long? = readPoints(votePoints, uuid, "vote")

    private fun readPoints(reader: PointsReader?, uuid: UUID, type: String): Long? = try {
        reader?.getPoints(uuid)
    } catch (e: Exception) {
        logger.log(Level.WARNING, "Failed to get TaxOffice $type points of $uuid", e)
        null
    }
}
