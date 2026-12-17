package com.clientm.compat;

import java.util.Map;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Appender;
import org.apache.logging.log4j.core.LogEvent;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.AbstractAppender;
import org.apache.logging.log4j.core.config.AppenderRef;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.config.LoggerConfig;

import com.clientm.ClientM;

/**
 * The game writes every log line (chat too) to its log files from the thread that draws, and waits for the disk each
 * time. While a recording keeps the disk busy, one line can take a quarter of a second. {@link #background} hands the
 * lines to a thread of their own for that time. Otherwise they are written at once, so a crash loses none.
 */
public final class BackgroundLog extends AbstractAppender {

    private static volatile boolean background;
    private static boolean installed;
    /** Lines not written yet, with the log file they go to. */
    private static final LinkedBlockingQueue<Object[]> LINES = new LinkedBlockingQueue<>();

    private final Appender file;
    private final AtomicInteger waiting = new AtomicInteger();

    private BackgroundLog(Appender file) {
        super(file.getName(), null, file.getLayout());
        this.file = file;
    }

    public static void background(boolean on) {
        if (on && !installed) {
            installed = true;
            try {
                install();
            } catch (Throwable t) {
                ClientM.LOG.warn("Log files stay on the game's own thread", t);
            }
        }
        background = on;
    }

    private static void install() {
        Configuration config = ((LoggerContext) LogManager.getContext(false)).getConfiguration();
        Thread t = new Thread(BackgroundLog::writeLines, "ClientM log files");
        t.setDaemon(true);
        t.start();
        for (LoggerConfig logger : config.getLoggers()
            .values()) {
            for (Map.Entry<String, Appender> e : logger.getAppenders()
                .entrySet()) {
                // Forge's own log file is behind a "Routing" appender.
                String type = e.getValue()
                    .getClass()
                    .getSimpleName();
                if (!type.contains("File") && !type.contains("Routing")) continue;
                AppenderRef how = null;
                for (AppenderRef ref : logger.getAppenderRefs()) if (ref.getRef()
                    .equals(e.getKey())) how = ref;
                BackgroundLog own = new BackgroundLog(e.getValue());
                own.start();
                logger.removeAppender(e.getKey());
                logger.addAppender(own, how == null ? null : how.getLevel(), how == null ? null : how.getFilter());
            }
        }
    }

    private static void writeLines() {
        while (true) {
            try {
                Object[] line = LINES.take();
                BackgroundLog to = (BackgroundLog) line[0];
                try {
                    to.file.append((LogEvent) line[1]);
                } finally {
                    to.waiting.decrementAndGet();
                }
            } catch (Throwable ignored) {
                // A line that cannot be written must not end the log.
            }
        }
    }

    @Override
    public void append(LogEvent event) {
        // Lines still waiting go first, to keep the order.
        if (!background && waiting.get() == 0) {
            file.append(event);
            return;
        }
        // The text is put together now: what it shows may change later.
        event.getMessage()
            .getFormattedMessage();
        waiting.incrementAndGet();
        LINES.add(new Object[] { this, event });
    }
}
