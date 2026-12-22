package javabot

import com.antwerkz.sofia.Sofia
import io.quarkus.runtime.Quarkus
import jakarta.inject.Inject
import jakarta.inject.Singleton
import java.time.Instant
import java.time.LocalDateTime
import java.util.Locale
import java.util.SortedMap
import java.util.TreeMap
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentSkipListSet
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import javabot.commands.AdminCommand
import javabot.dao.AdminDao
import javabot.dao.ChannelDao
import javabot.dao.ConfigDao
import javabot.dao.LogsDao
import javabot.dao.ShunDao
import javabot.model.AdminEvent
import javabot.model.Channel
import javabot.model.EventInjector
import javabot.model.JavabotUser
import javabot.model.Logs
import javabot.model.Logs.Type
import javabot.model.State
import javabot.operations.BotOperation
import javabot.operations.OperationComparator
import javabot.operations.StandardOperation
import javabot.operations.throttle.Throttler
import org.aeonbits.owner.ConfigFactory
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@Singleton
open class Javabot
@Inject
constructor(
    var eventInjector: EventInjector,
    var configDao: ConfigDao,
    var channelDao: ChannelDao,
    var logsDao: LogsDao,
    var shunDao: ShunDao,
    var throttler: Throttler,
    var adapter: IrcAdapter,
    var adminDao: AdminDao,
    var javabotConfig: JavabotConfig,
) {

    companion object {
        val LOG: Logger = LoggerFactory.getLogger(Javabot::class.java)
        const val STAY_AWAY_SECONDS = 15 * 60L

        @JvmStatic
        fun main(args: Array<String>) {
            Sofia.javabotStart()
            // Quarkus owns the process lifecycle from here; the bot itself is started from
            // JavabotApplication's StartupEvent observer once Arc has booted.
            if (!ConfigFactory.create(JavabotConfig::class.java).startWebApp()) {
                // IRC only: no port to open and no login to set up
                System.setProperty("quarkus.http.host-enabled", "false")
                System.setProperty("quarkus.oidc.tenant-enabled", "false")
            }
            Quarkus.run(*args)
        }
    }

    private var allOperationsMap = TreeMap<String, BotOperation>()

    // not cached: an admin can change it while the bot runs
    val startString: String
        get() = configDao.get().trigger

    // cached: this is the nick of the current connection, a new one applies after a restart
    open val nick: String by lazy { configDao.get().nick }

    val executors =
        ThreadPoolExecutor(
            5,
            10,
            5L,
            TimeUnit.MINUTES,
            ArrayBlockingQueue(50),
            JavabotThreadFactory(true, "javabot-handler-thread-"),
        )

    private val eventHandler =
        Executors.newScheduledThreadPool(1, JavabotThreadFactory(true, "javabot-event-handler"))

    private val eventExecutor =
        Executors.newSingleThreadExecutor(JavabotThreadFactory(true, "javabot-event-dispatch"))

    private val awayUntil = ConcurrentHashMap<String, Instant>()

    // both are read by every handler thread while admins change them
    private val ignores = ConcurrentHashMap.newKeySet<String>()

    val activeOperations = ConcurrentSkipListSet(OperationComparator())

    @Volatile private var running = true

    init {
        val hook = Thread { this.shutdown() }
        hook.isDaemon = false
        Runtime.getRuntime().addShutdownHook(hook)
    }

    open fun start() {
        enableOperations()
        setUpThreads()
        connect()
        startWebApp()
    }

    fun setUpThreads() {
        eventHandler.scheduleAtFixedRate(
            {
                // the scheduler cancels a job that throws
                try {
                    joinChannels()
                } catch (e: InterruptedException) {
                    throw e
                } catch (e: Exception) {
                    LOG.error(e.message, e)
                }
            },
            1,
            5,
            TimeUnit.SECONDS,
        )
    }

    fun submitEvent(event: AdminEvent) {
        eventExecutor.execute {
            try {
                event.state = State.PROCESSING
                eventInjector.inject(event)
                event.handle()
                event.state = State.COMPLETED
            } catch (e: Exception) {
                event.state = State.FAILED
                LOG.error(e.message, e)
            }
            event.completed = LocalDateTime.now()
        }
    }

    open fun joinChannels() {
        if (adapter.isConnected()) {
            // a sequence, so that isAway() is checked right before each join
            channelDao
                .getChannels(true)
                .asSequence()
                .filter { channel -> !isAway(channel) && !adapter.isBotOnChannel(channel.name) }
                .forEach { channel ->
                    joinChannel(channel)
                    Thread.sleep(250L)
                }
        }
    }

    fun shutdown() {
        if (!executors.isShutdown) {
            executors.shutdown()
            eventExecutor.shutdown()
            try {
                executors.awaitTermination(10, TimeUnit.SECONDS)
                eventExecutor.awaitTermination(10, TimeUnit.SECONDS)
            } catch (e: InterruptedException) {
                LOG.error(e.message, e)
            }

            running = false
        }
    }

    fun isRunning(): Boolean {
        return running
    }

    fun connect() {
        try {
            val thread = Thread {
                try {
                    adapter.startBot()
                } catch (e: Exception) {
                    e.printStackTrace(System.out)
                }
            }
            thread.start()
        } catch (ex: Exception) {
            ex.printStackTrace(System.out)
        }
    }

    fun startWebApp() {
        if (javabotConfig.startWebApp()) {
            Sofia.logWebappStarting()
        } else {
            Sofia.logWebappNotStarting()
        }
    }

    fun getAllOperations(): SortedMap<String, BotOperation> {
        for (op in configDao.listOperations()) {
            allOperationsMap.put(op.getName(), op)
        }
        return allOperationsMap
    }

    fun enableOperations() {
        try {
            val allOperations = getAllOperations()
            configDao.get().operations.forEach { klass ->
                val get = allOperations[klass]
                if (get != null) {
                    activeOperations.add(get)
                }
            }
        } catch (e: Exception) {
            LOG.error(e.message, e)
            throw RuntimeException(e.message, e)
        }
    }

    fun disableOperation(name: String?): Boolean {
        var disabled = false
        val operation = getAllOperations()[name]
        if (operation != null && operation !is AdminCommand && operation !is StandardOperation) {
            activeOperations.remove(operation)
            val config = configDao.get()
            config.operations.remove(name)
            configDao.save(config)
            disabled = true
        }
        return disabled
    }

    fun enableOperation(name: String): Boolean {
        val op = getAllOperations()[name] ?: return false
        val config = configDao.get()
        config.operations.add(name)
        activeOperations.add(op)
        configDao.save(config)
        return true
    }

    fun processMessage(message: Message) {
        val sender = message.user
        val responses = arrayListOf<Message>()
        logMessage(message.channel, sender, message.value)

        if (
            !ignores.contains(sender.nick) &&
                !shunDao.isShunned(sender.nick) &&
                (message.channel != null || isOnCommonChannel(message.user))
        ) {
            if (message.triggered) {
                if (throttler.isThrottled(message.user) && !adminDao.isAdmin(message.user)) {
                    privateMessageUser(sender, Sofia.throttledUser())
                } else {
                    responses.addAll(getResponses(message))
                }
            }
            if (responses.isEmpty()) {
                responses.addAll(getChannelResponses(message))
            }
            responses.forEach { postMessage(it) }
        } else {
            if (LOG.isInfoEnabled) {
                LOG.info("ignoring " + sender)
            }
        }
    }

    /**
     * Handles [raw] on a worker thread. When they are all busy, e.g. in a flood, the message gets
     * no answer but is still logged.
     */
    fun submit(channel: Channel?, user: JavabotUser, raw: String, parse: () -> Message) {
        try {
            executors.execute { processMessage(parse()) }
        } catch (e: RejectedExecutionException) {
            LOG.warn("too busy to answer ${user.nick}")
            logMessage(channel, user, raw)
        }
    }

    fun addIgnore(sender: String) {
        ignores.add(sender)
    }

    private fun postMessage(event: Message) {
        when {
            event is NoOperationMessage -> {}
            event is Action -> postAction(event.channel!!, event.value)
            event.channel != null -> {
                logMessage(event.channel, JavabotUser(nick), event.massageTell())
                adapter.send(event.channel, event.massageTell())
            }
            else -> {
                LOG.debug("channel is null.  sending directly to user: $event")
                privateMessageUser(event.user, event.massageTell())
            }
        }
    }

    fun privateMessageUser(user: JavabotUser, message: String) {
        logMessage(null, JavabotUser(nick), message)
        adapter.send(user, message)
    }

    private fun postAction(channel: Channel, message: String) {
        if (channel.name != nick) {
            logsDao.logMessage(Type.ACTION, channel, JavabotUser(nick), message)
        }
        adapter.action(channel, message)
    }

    internal fun logMessage(channel: Channel?, user: JavabotUser?, message: String) {
        if (channel?.name != nick) {
            logsDao.logMessage(Logs.Type.MESSAGE, channel, user, message)
        }
    }

    fun getResponses(message: Message): List<Message> {
        val iterator = activeOperations.iterator()
        val responses = arrayListOf<Message>()
        while (iterator.hasNext() && responses.isEmpty()) {
            val next = iterator.next()
            try {
                responses.addAll(next.handleMessage(message))
            } catch (e: Exception) {
                LOG.error("NPE: message = [$message], requester = [${message.user}]", e)
            }
        }

        if (
            responses.isEmpty() &&
                (!message.value
                    .lowercase(Locale.getDefault())
                    .startsWith("${nick}'s".lowercase(Locale.getDefault())))
        ) {
            val reply =
                if (!message.tell && message.value.startsWith("tell "))
                    Sofia.factoidTellSyntax(message.user.nick)
                else Sofia.unhandledMessage(message.user.nick)
            responses.add(Message(message.channel, message.user, reply))
        }
        return responses
    }

    private fun getChannelResponses(event: Message): List<Message> {
        val iterator = activeOperations.iterator()
        val responses = arrayListOf<Message>()
        while (iterator.hasNext() && responses.isEmpty()) {
            responses.addAll(iterator.next().handleChannelMessage(event))
        }
        return responses
    }

    open fun isOnCommonChannel(user: JavabotUser): Boolean {
        return adapter.isOnCommonChannel(user)
    }

    fun joinChannel(channel: Channel) {
        adapter.joinChannel(channel)
    }

    fun leaveChannel(chan: Channel, user: JavabotUser) {
        adapter.leave(chan, user)
    }

    /** Leaves the channel and lets [joinChannels] join it again after [seconds]. */
    fun leaveForAWhile(channel: Channel, user: JavabotUser, seconds: Long = STAY_AWAY_SECONDS) {
        stayAway(channel.name, seconds)
        leaveChannel(channel, user)
    }

    /** Keeps [joinChannels] from joining [channel] for [seconds], e.g. after a kick or ban. */
    fun stayAway(channel: String, seconds: Long = STAY_AWAY_SECONDS) {
        awayUntil[channel.lowercase(Locale.ROOT)] = Instant.now().plusSeconds(seconds)
    }

    private fun isAway(channel: Channel) =
        awayUntil[channel.name.lowercase(Locale.ROOT)]?.isAfter(Instant.now()) ?: false

    fun message(target: String, message: String) {
        adapter.message(target, message)
    }

    open fun getUser(nick: String): JavabotUser {
        return adapter.getUser(nick)
    }
}
