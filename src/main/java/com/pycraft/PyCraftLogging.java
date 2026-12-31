package com.pycraft;

import java.nio.charset.StandardCharsets;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.Logger;
import org.apache.logging.log4j.core.LoggerContext;
import org.apache.logging.log4j.core.appender.RollingRandomAccessFileAppender;
import org.apache.logging.log4j.core.appender.rolling.DefaultRolloverStrategy;
import org.apache.logging.log4j.core.appender.rolling.TimeBasedTriggeringPolicy;
import org.apache.logging.log4j.core.config.Configuration;
import org.apache.logging.log4j.core.layout.PatternLayout;

final class PyCraftLogging {
    private static final String APPENDER_NAME = "PyCraftFile";
    private static final String LOGGER_NAME = "pycraft";
    private static final String LOG_FILE = "logs/pycraft.log";
    private static final String ARCHIVE_PATTERN = "logs/pycraft-%d{yyyy-MM-dd}-%i.log.gz";
    private static final String PATTERN =
            "[%d{yyyy-MM-dd HH:mm:ss.SSS}] [%t/%level] [%c{1.}]: %msg{nolookups}%n%xEx";

    static void install() {
        try {
            LoggerContext context = (LoggerContext) LogManager.getContext(false);
            Configuration configuration = context.getConfiguration();
            if (configuration.getAppender(APPENDER_NAME) != null) {
                return;
            }

            PatternLayout layout = PatternLayout.newBuilder()
                    .withConfiguration(configuration)
                    .withCharset(StandardCharsets.UTF_8)
                    .withPattern(PATTERN)
                    .withAlwaysWriteExceptions(true)
                    .withDisableAnsi(true)
                    .build();
            TimeBasedTriggeringPolicy policy = TimeBasedTriggeringPolicy.newBuilder()
                    .withInterval(1)
                    .withModulate(true)
                    .build();
            DefaultRolloverStrategy strategy = DefaultRolloverStrategy.newBuilder()
                    .withConfig(configuration)
                    .withMax("10")
                    .withFileIndex("min")
                    .build();
            RollingRandomAccessFileAppender appender =
                    RollingRandomAccessFileAppender.newBuilder()
                            .setName(APPENDER_NAME)
                            .setConfiguration(configuration)
                            .setLayout(layout)
                            .setIgnoreExceptions(true)
                            .withFileName(LOG_FILE)
                            .withFilePattern(ARCHIVE_PATTERN)
                            .withAppend(true)
                            .withAdvertise(false)
                            .withBufferedIo(true)
                            .withBufferSize(8_192)
                            .withImmediateFlush(true)
                            .withPolicy(policy)
                            .withStrategy(strategy)
                            .build();
            appender.start();
            configuration.addAppender(appender);

            Logger logger = context.getLogger(LOGGER_NAME);
            logger.setAdditive(false);
            logger.setLevel(Level.ALL);
            logger.addAppender(appender);
        } catch (RuntimeException | LinkageError ignored) {
            // Logging setup must never prevent the mod from loading.
        }
    }

    private PyCraftLogging() {
    }
}
