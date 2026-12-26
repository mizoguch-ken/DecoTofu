/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.console;

import java.io.IOException;
import java.io.PrintStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 *
 * @author mizoguch-ken
 */
public class Console {

    /**
     * Captured console log entry stored in the in-memory ring buffer.
     */
    public record LogEntry(long seq, String timestamp, String loggerName, String message, boolean error) {

        public String formatLine() {
            return error
                    ? timestamp + " :: " + loggerName + " Error :: " + message
                    : timestamp + " :: " + loggerName + " :: " + message;
        }
    }

    private static final int MAX_BUFFER_ENTRIES = 1000;
    private static final DateTimeFormatter DATE_FORMAT
            = DateTimeFormatter.ofPattern("yyyy'/'MM'/'dd' 'HH':'mm':'ss");
    private static final Object STREAM_LOCK = new Object();
    private static final AtomicLong SEQ = new AtomicLong();
    private static final Deque<LogEntry> BUFFER = new ArrayDeque<>(MAX_BUFFER_ENTRIES);
    private static final CopyOnWriteArrayList<Consumer<LogEntry>> LISTENERS = new CopyOnWriteArrayList<>();
    private static volatile PrintStream printStream_ = null;

    public static List<LogEntry> getRecentEntries() {
        synchronized (STREAM_LOCK) {
            return List.copyOf(BUFFER);
        }
    }

    public static void clearEntries() {
        synchronized (STREAM_LOCK) {
            BUFFER.clear();
        }
    }

    public static void addListener(Consumer<LogEntry> listener) {
        if (listener != null) {
            LISTENERS.addIfAbsent(listener);
        }
    }

    public static void removeListener(Consumer<LogEntry> listener) {
        if (listener != null) {
            LISTENERS.remove(listener);
        }
    }

    private static LogEntry appendEntryLocked(String timestamp, String loggerName, String message, boolean error) {
        LogEntry entry = new LogEntry(SEQ.incrementAndGet(), timestamp, loggerName,
                (message != null) ? message : "", error);
        BUFFER.addLast(entry);
        while (BUFFER.size() > MAX_BUFFER_ENTRIES) {
            BUFFER.removeFirst();
        }
        return entry;
    }

    private static void notifyListeners(LogEntry entry) {
        for (Consumer<LogEntry> listener : LISTENERS) {
            try {
                listener.accept(entry);
            } catch (RuntimeException ignored) {
            }
        }
    }

    /**
     *
     * @param file
     * @return
     */
    public static boolean setPrintStream(Path file) {
        synchronized (STREAM_LOCK) {
            if (file == null) {
                if (printStream_ != null) {
                    printStream_.close();
                    printStream_ = null;
                }
            } else {
                Path parent = file.getParent();
                if ((parent != null) && Files.exists(parent)) {
                    try {
                        PrintStream printStream = new PrintStream(
                                Files.newOutputStream(file,
                                        StandardOpenOption.CREATE,
                                        StandardOpenOption.APPEND,
                                        StandardOpenOption.WRITE),
                                true,
                                StandardCharsets.UTF_8);
                        if (printStream_ != null) {
                            printStream_.close();
                        }
                        printStream_ = printStream;
                        return true;
                    } catch (IOException ex) {
                        Logger.getLogger(Console.class.getName()).log(Level.SEVERE, null, ex);
                    }
                }
            }
            return false;
        }
    }

    /**
     *
     */
    public static void close() {
        setPrintStream(null);
    }

    /**
     *
     * @param name
     * @param throwable
     */
    public static void writeStackTrace(final String name, final Throwable throwable) {
        if (throwable == null) {
            return;
        }
        String loggerName = (name != null) ? name : Console.class.getName();
        String timestamp = LocalDateTime.now().format(DATE_FORMAT);
        StringWriter traceBody = new StringWriter();
        throwable.printStackTrace(new PrintWriter(traceBody, true));
        String traceText = traceBody.getBuffer().toString().trim();

        LogEntry entry;
        PrintStream activeStream;
        synchronized (STREAM_LOCK) {
            entry = appendEntryLocked(timestamp, loggerName, traceText, true);
            activeStream = printStream_;
            if (activeStream != null) {
                StringBuilder header = new StringBuilder();
                String methodName = null;
                for (StackTraceElement ste : throwable.getStackTrace()) {
                    if (ste.getClassName().equals(loggerName)) {
                        methodName = ste.getMethodName();
                        break;
                    }
                }
                header.append(timestamp).append(' ').append(loggerName);
                if (methodName != null) {
                    header.append(' ').append(methodName);
                }
                activeStream.println(header + System.lineSeparator() + traceBody.getBuffer());
            }
        }
        if (activeStream == null) {
            Logger.getLogger(loggerName).log(Level.SEVERE, null, throwable);
        }
        notifyListeners(entry);
    }

    /**
     *
     * @param name
     * @param msg
     * @param err
     */
    public static void write(final String name, String msg, final boolean err) {
        String loggerName = (name != null) ? name : Console.class.getName();
        String timestamp = LocalDateTime.now().format(DATE_FORMAT);

        LogEntry entry;
        PrintStream activeStream;
        synchronized (STREAM_LOCK) {
            entry = appendEntryLocked(timestamp, loggerName, msg, err);
            activeStream = printStream_;
            if (activeStream != null) {
                activeStream.println(err ? timestamp + " :: " + loggerName + " Error :: " + msg
                        : timestamp + " :: " + loggerName + " :: " + msg);
            }
        }
        if (activeStream == null) {
            if (err) {
                Logger.getLogger(loggerName).log(Level.WARNING, msg);
            } else {
                Logger.getLogger(loggerName).log(Level.INFO, msg);
            }
        }
        notifyListeners(entry);
    }
}
