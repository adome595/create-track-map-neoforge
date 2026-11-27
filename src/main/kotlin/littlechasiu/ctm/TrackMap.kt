package littlechasiu.ctm

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream
import littlechasiu.ctm.model.Config
import net.minecraft.commands.Commands
import net.neoforged.fml.loading.FMLPaths
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.neoforge.event.RegisterCommandsEvent
import net.neoforged.neoforge.event.server.ServerStartedEvent
import net.neoforged.neoforge.event.server.ServerStoppingEvent
import org.apache.logging.log4j.LogManager
import org.apache.logging.log4j.Logger
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import kotlin.time.Duration.Companion.seconds

object TrackMap {
  // NeoForge mod ids cannot contain '-', so the id differs from the config file name.
  const val MODID: String = "create_track_map"

  private const val configFileName = "create-track-map.json"

  @OptIn(ExperimentalSerializationApi::class)
  private val JSON = Json {
    isLenient = true
    ignoreUnknownKeys = true
    prettyPrint = true
    prettyPrintIndent = "  "
  }

  val LOGGER: Logger = LogManager.getLogger(MODID)

  private var config = Config()
  val watcher = TrackWatcher()
  private val server = Server()

  val network get() = watcher.network
  val signals get() = watcher.signalStatus
  val blocks get() = watcher.blockStatus
  val trains get() = watcher.trainStatus

  private val scope = CoroutineScope(context = Dispatchers.IO)
  private val <T> Channel<T>.flow: SharedFlow<T>
    get() = consumeAsFlow().distinctUntilChanged()
      .shareIn(scope, SharingStarted.Eagerly)
  val networkFlow = watcher.networkChannel.flow
  val signalFlow = watcher.signalChannel.flow
  val blockFlow = watcher.blockChannel.flow
  val trainFlow = watcher.trainChannel.flow

  @OptIn(ExperimentalSerializationApi::class)
  private fun loadConfig() {
    try {
      val configFile = FMLPaths.CONFIGDIR.get().resolve(configFileName)

      if (Files.exists(configFile)) {
        config = Files.newInputStream(configFile).use { JSON.decodeFromStream(it) }
      } else {
        LOGGER.warn("Create Track Map config does not exist, writing defaults to $configFileName")
        config = Config()
        Files.newOutputStream(
          configFile,
          StandardOpenOption.CREATE,
          StandardOpenOption.TRUNCATE_EXISTING,
          StandardOpenOption.WRITE,
        ).use { JSON.encodeToStream(config, it) }
      }
    } catch (e: Exception) {
      LOGGER.error("Error loading Create Track Map config, using defaults")
      e.printStackTrace()
      config = Config()
    }

    watcher.enable = config.enable
    server.enable = config.enable
    watcher.watchInterval = config.watchIntervalSeconds.seconds
    server.port = config.serverPort
    server.mapStyle = config.mapStyle
    server.mapView = config.mapView
    server.dimensions = config.dimensions
    server.layers = config.layers
  }

  private fun reload() {
    watcher.stop()
    server.stop()

    loadConfig()

    watcher.start()
    server.start()
  }

  fun init() {
    loadConfig()

    NeoForge.EVENT_BUS.addListener<RegisterCommandsEvent> { event ->
      event.dispatcher.register(
        Commands.literal("ctm").then(
          Commands.literal("reload")
            .requires { src -> src.hasPermission(4) }.executes { _ ->
              reload()
              1
            })
      )
    }

    NeoForge.EVENT_BUS.addListener<ServerStartedEvent> {
      watcher.start()
      server.start()
    }
    NeoForge.EVENT_BUS.addListener<ServerStoppingEvent> {
      watcher.stop()
      server.stop()
    }
  }
}
