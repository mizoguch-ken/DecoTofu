package ken.mizoguch.webviewer.dbg;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import javafx.scene.web.WebEngine;

/**
 * the agent of the page : the plug-in writes its javascript in the page, where it reads the
 * messages of the console of the page, the errors of the page and the requests of the page, and
 * where it answers the works the panel of the plug-in asks for.<br>
 * The javascript of the agent is kept in the archive of the application, so the page needs no network.
 * The agent is written again when the page is loaded again, because a new page knows nothing of
 * the agent of the page before it.
 *
 * @author mizoguch-ken
 */
final class Agent {

    /**
     * the file of the archive which holds the javascript of the agent of the page
     */
    static final String AGENT_FILE = "/dbg/agent.js";

    private static volatile String cachedSource_;

    private final Dbg host_;

    /**
     * the agent of the page of the plug-in
     *
     * @param host the plug-in of the page
     */
    Agent(Dbg host) {
        host_ = host;
    }

    /**
     * the javascript of the agent of the page, read from classpath resources
     *
     * @return the javascript of the agent
     * @throws java.io.IOException when the resource holds no agent
     */
    String source() throws IOException {
        String cached = cachedSource_;
        if (cached == null) {
            try (InputStream in = Agent.class.getResourceAsStream(AGENT_FILE)) {
                if (in == null) {
                    throw new IOException(DbgSupport.msg(host_, "dbg.agent.notFound", AGENT_FILE));
                }
                cached = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                cachedSource_ = cached;
            }
        }
        return cached;
    }

    /**
     * read the messages of the page : the agent is written in the page and hooks the console, the
     * errors and the requests of the page
     */
    void install() {
        write("__dbg.hook(true);");
    }

    /**
     * stop reading the messages of the page : the agent keeps the functions of the page it holds
     */
    void remove() {
        WebEngine page = host_.pageEngine();
        if (page != null) {
            host_.runScript(page, "if (window.__dbg && window.__dbg.hook) { window.__dbg.hook(false); }");
        }
    }

    /**
     * write the javascript of the agent of the page and the command of the plug-in in the page
     * via a transient closure-scoped bridge so untrusted origins never receive {@code window.dbg}
     *
     * @param command command of the plug-in for the agent
     */
    private void write(String command) {
        WebEngine page = host_.pageEngine();
        if (page == null) {
            return;
        }
        try {
            host_.runAgentScript(page, source(), command);
        } catch (IOException ex) {
            host_.writeStackTrace(host_.functionName(), ex);
        }
    }
}
