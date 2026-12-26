/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the file in the editor.
 */
package ken.mizoguch.ladders;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.StringReader;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.Deque;
import java.util.List;
import java.util.function.Consumer;
import javafx.stage.FileChooser;
import ken.mizoguch.console.Console;
import ken.mizoguch.decotofu.I18n;
import ken.mizoguch.decotofu.JavaLibrary;

/**
 * the file of the ladders : the path of the ladder which the editor shows, the json representation
 * read from and written to a file, and the chooser of the file the user selects.
 *
 * the json skema is holded by LadderJson, so only this class knows how a ladder is written to a
 * file and how a file is read
 *
 * @author mizoguch-ken
 */
class LadderFileStore {

    private static final long MAX_JSON_FILE_BYTES = 64L * 1024L * 1024L;

    private final Gson gson_;
    private final Consumer<String> errorListener_;
    private final String newLineCharacter_ = "\r\n";

    private Path filePath_;

    LadderFileStore() {
        this(new GsonBuilder().setPrettyPrinting().create(), null);
    }

    LadderFileStore(Consumer<String> errorListener) {
        this(new GsonBuilder().setPrettyPrinting().create(), errorListener);
    }

    LadderFileStore(Gson gson) {
        this(gson, null);
    }

    LadderFileStore(Gson gson, Consumer<String> errorListener) {
        gson_ = gson;
        errorListener_ = errorListener;
    }

    /**
     *
     * @return the file of the ladder which the editor shows, null when the ladder is not saved
     */
    Path getFilePath() {
        return filePath_;
    }

    /**
     *
     * @param filePath the file of the ladder which the editor shows
     */
    void setFilePath(Path filePath) {
        filePath_ = filePath;
    }

    /**
     *
     * @return the name of the file of the ladder, null when the ladder is not saved
     */
    String getFileName() {
        if ((filePath_ == null) || Files.isDirectory(filePath_)) {
            return null;
        }
        Path fileName = filePath_.getFileName();
        return (fileName != null) ? fileName.toString() : null;
    }

    /**
     *
     * @return the directory of the ladder, an empty string when no directory is given
     */
    String getWorkFilePath() {
        if (filePath_ == null) {
            return "";
        } else {
            return filePath_.toString();
        }
    }

    /**
     * the directory of the ladder : a file gives the directory which holds it
     *
     * @param workFilePath a directory or a file, nothing when the parameter is not given
     */
    void setWorkFilePath(String workFilePath) {
        if (workFilePath != null) {
            if (workFilePath.isEmpty()) {
                filePath_ = null;
            } else {
                try {
                    Path path = Paths.get(workFilePath);
                    if (!Files.isDirectory(path)) {
                        path = path.getParent();
                    }
                    filePath_ = path;
                } catch (InvalidPathException ex) {
                    writeLog(I18n.get("log.properties.invalidWorkFilePath", workFilePath), true);
                }
            }
        }
    }

    /**
     * the name of the file of the ladder without its extension : a chooser of a file shows it as
     * the name of the file to create
     *
     * @return the name without the extension, null when no file of the ladder is a file
     */
    String getFileBaseName() {
        if ((filePath_ == null) || Files.isDirectory(filePath_)) {
            return null;
        }
        Path fileName = filePath_.getFileName();
        return (fileName != null) ? JavaLibrary.removeFileExtension(fileName) : null;
    }

    /**
     * the json representation of a ladder file : the caller keeps the current ladder when the
     * answer is null
     *
     * @param file
     * @return the ladder of the file, null when the file is not a readable ladder json
     */
    LadderJson readJson(Path file) {
        if (file != null) {
            if (Files.isRegularFile(file) && Files.isReadable(file)) {
                try {
                    if (Files.size(file) > MAX_JSON_FILE_BYTES) {
                        writeLog(I18n.get("log.ladder.jsonParseError", file.getFileName()), true);
                        return null;
                    }
                    LadderJson json = gson_.fromJson(Files.readString(file, StandardCharsets.UTF_8), LadderJson.class);
                    if (json == null) {
                        writeLog(I18n.get("log.ladder.jsonParseError", file.getFileName()), true);
                    }
                    return json;
                } catch (JsonParseException ex) {
                    // the file is not a valid ladder json : the caller keeps the current ladder
                    writeLog(I18n.get("log.ladder.jsonParseError", file.getFileName()), true);
                    Console.writeStackTrace(Ladders.class.getName(), ex);
                } catch (IOException ex) {
                    writeLog(I18n.get("log.ladder.loadFailed", file.getFileName())
                            + " (" + LadderStatusTracker.formatThrowable(ex) + ")", true);
                    Console.writeStackTrace(Ladders.class.getName(), ex);
                }
            }
        }
        return null;
    }

    /**
     * write the json representation of the ladders of the editor to a file : the lines of the
     * answer of the json library are written with the new line character of the application
     *
     * @param file
     * @param ladderJson
     * @return true when the file is written
     */
    boolean writeJson(Path file, LadderJson ladderJson) {
        if ((file != null) && (ladderJson != null)) {
            Path target = file.toAbsolutePath().normalize();
            Path parent = target.getParent();
            if ((parent == null) || !Files.isDirectory(parent)) {
                return false;
            }
            Path tmp = null;
            try {
                String serialized = gson_.toJson(ladderJson);
                if (serialized == null) {
                    return false;
                }
                StringBuilder formatted = new StringBuilder(serialized.length());
                try (BufferedReader bufferedReader = new BufferedReader(new StringReader(serialized))) {
                    String line;
                    while ((line = bufferedReader.readLine()) != null) {
                        formatted.append(line);
                        if (bufferedReader.ready()) {
                            formatted.append(newLineCharacter_);
                        }
                    }
                }
                tmp = Files.createTempFile(parent, ".ladder-", ".tmp");
                try (OutputStreamWriter outputStreamWriter = new OutputStreamWriter(
                        Files.newOutputStream(tmp), StandardCharsets.UTF_8)) {
                    outputStreamWriter.write(formatted.toString());
                    outputStreamWriter.flush();
                }
                try (FileChannel channel = FileChannel.open(tmp, StandardOpenOption.WRITE)) {
                    channel.force(true);
                } catch (IOException ignored) {
                    // Best-effort fsync on filesystems that support it
                }
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (AtomicMoveNotSupportedException ex) {
                    Console.write(Ladders.class.getName(),
                            "Atomic move not supported for " + target + "; falling back to replace move.", false);
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
                }
                tmp = null;
                return true;
            } catch (IOException | RuntimeException ex) {
                writeLog(I18n.get("log.ladder.saveFailed")
                        + " (" + LadderStatusTracker.formatThrowable(ex) + ")", true);
                Console.writeStackTrace(Ladders.class.getName(), ex);
            } finally {
                if (tmp != null) {
                    try {
                        Files.deleteIfExists(tmp);
                    } catch (IOException ignored) {
                    }
                }
            }
        }
        return false;
    }

    /**
     * a chooser of a json or a pdf file, opened in the directory of the ladder of the editor
     *
     * @param description description of the filter of the extension
     * @param extension extension of the files shown by the chooser, with its star
     * @param fileName name shown for the file to create, null when the chooser only opens a file
     * @return the chooser of the file
     */
    FileChooser getFileChooser(String description, String extension, String fileName) {
        FileChooser fileChooser = new FileChooser();

        if (filePath_ != null) {
            Path initialDir = Files.isDirectory(filePath_) ? filePath_ : filePath_.getParent();
            if ((initialDir != null) && Files.isDirectory(initialDir)) {
                fileChooser.setInitialDirectory(initialDir.toFile());
            }
        }
        if (fileName != null) {
            fileChooser.setInitialFileName(fileName);
        }
        fileChooser.getExtensionFilters().add(new FileChooser.ExtensionFilter(description, extension));
        return fileChooser;
    }

    /**
     * number of the blocks which hold a script in a ladder json
     *
     * @param ladderJson
     * @return
     */
    private static int countScripts(LadderJsonLadder ladder) {
        if (ladder == null) {
            return 0;
        }
        List<LadderJsonBlock> blocks = ladder.getBlocks();
        if (blocks == null) {
            return 0;
        }
        int count = 0;
        for (LadderJsonBlock block : blocks) {
            if ((block != null) && block.hasScript()) {
                count++;
            }
        }
        return count;
    }

    private static int countScripts(Deque<LadderHistory> histories) {
        if (histories == null) {
            return 0;
        }
        int count = 0;
        for (LadderHistory history : histories) {
            if (history != null) {
                count += countScripts(history.getOriginal());
                count += countScripts(history.getRevised());
            }
        }
        return count;
    }

    private static int removeScripts(LadderJsonLadder ladder) {
        if (ladder == null) {
            return 0;
        }
        List<LadderJsonBlock> blocks = ladder.getBlocks();
        if (blocks == null) {
            return 0;
        }
        int count = 0;
        for (LadderJsonBlock block : blocks) {
            if ((block != null) && block.hasScript()) {
                block.removeScript();
                count++;
            }
        }
        return count;
    }

    private static int removeScripts(Deque<LadderHistory> histories) {
        if (histories == null) {
            return 0;
        }
        int count = 0;
        for (LadderHistory history : histories) {
            if (history != null) {
                count += removeScripts(history.getOriginal());
                count += removeScripts(history.getRevised());
            }
        }
        return count;
    }

    static int countScripts(LadderJson ladderJson) {
        int count = 0;

        if (ladderJson == null) {
            return 0;
        }
        List<LadderJsonLadder> ladders = ladderJson.getLadders();
        if (ladders != null) {
            for (LadderJsonLadder ladder : ladders) {
                count += countScripts(ladder);
            }
        }
        LadderHistoryManager historyManager = ladderJson.getHistoryManager();
        if (historyManager != null) {
            count += countScripts(historyManager.getPasts());
            count += countScripts(historyManager.getFutures());
        }
        return count;
    }

    /**
     * remove the scripts of a ladder json, so that a ladder loaded from a file is used
     * without the javascript of its script blocks
     *
     * @param ladderJson
     * @return the number of the removed scripts
     */
    static int removeScripts(LadderJson ladderJson) {
        int count = 0;

        if (ladderJson == null) {
            return 0;
        }
        List<LadderJsonLadder> ladders = ladderJson.getLadders();
        if (ladders != null) {
            for (LadderJsonLadder ladder : ladders) {
                count += removeScripts(ladder);
            }
        }
        LadderHistoryManager historyManager = ladderJson.getHistoryManager();
        if (historyManager != null) {
            count += removeScripts(historyManager.getPasts());
            count += removeScripts(historyManager.getFutures());
        }
        return count;
    }

    private void writeLog(final String msg, final boolean err) {
        Console.write(Ladders.class.getName(), msg, err);
        if (err && (errorListener_ != null)) {
            errorListener_.accept(msg);
        }
    }
}
