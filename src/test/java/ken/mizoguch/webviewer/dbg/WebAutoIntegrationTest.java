package ken.mizoguch.webviewer.dbg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;
import java.util.stream.Collectors;
import ken.mizoguch.webviewer.plugin.WebAutoDebugBridge;
import org.junit.jupiter.api.Test;

/**
 * Unit/integration tests for {@link Dbg} wired with a {@link WebAutoDebugBridge} peer plug-in.
 */
class WebAutoIntegrationTest {

    @Test
    public void attachCommandForwardingDetachAndOpenForAutomationSessionWork() {
        Dbg plugin = new Dbg();
        try {
            assertFalse(plugin.webautoAvailable());
            assertTrue(plugin.attachWebAuto("s1").contains("\"ok\":false"));

            FakeWebAutoBridge fake = new FakeWebAutoBridge();
            plugin.setWebAutoBridgeForTest(fake);
            assertTrue(plugin.webautoAvailable());

            String attached = plugin.attachWebAuto("s1");
            assertTrue(attached.contains("\"attachedSession\":\"s1\""));
            assertEquals("s1", plugin.attachedSession());

            // cmd routes to attached WebAuto session without host WebEngine
            String cmdHead = plugin.cmd("selectors", "{\"id\":1}");
            assertTrue(cmdHead.contains("\"id\":\""));
            assertFalse(cmdHead.contains("\"unavailable\":true"));
            assertEquals("s1", fake.lastCmdSession_);
            assertEquals("selectors", fake.lastCmdName_);

            // Listener forwards agent messages through Bridge into Journal / panel
            fake.listener_.onAgentMessage("log",
                    "{\"level\":\"info\",\"time\":1,\"src\":\"page\",\"args\":[{\"t\":\"string\",\"v\":\"from session\"}]}");
            fake.listener_.onAgentMessage("record", "{\"action\":\"click\",\"target\":\"#ok\"}");
            fake.listener_.onAgentMessage("result", "{\"id\":\"1\",\"value\":{\"ok\":true}}");
            assertTrue(plugin.journal("console", "10").contains("from session"));

            fake.listener_.onPageNavigated("https://example.test/next", "Next Page");
            assertTrue(plugin.panelState().contains("\"page\":\"https://example.test/next\""));
            assertTrue(plugin.status().contains("\"attachedSession\":\"s1\""));

            // Detaching closes handle and restores host routing
            assertTrue(plugin.detachWebAuto());
            assertTrue(fake.handleClosed_.get());
            assertNull(plugin.attachedSession());
            assertTrue(plugin.cmd("page", "{}").contains("\"unavailable\":true"));

            // WebViewerDebugHost entry point attaches and sets initialTab without opening live FX window
            assertTrue(plugin.openForAutomationSession("s2", "webauto"));
            assertEquals("s2", plugin.attachedSession());
            String stateBeforePanel = plugin.panelState();
            assertTrue(stateBeforePanel.contains("\"initialTab\":\"webauto\""));
            assertTrue(stateBeforePanel.contains("\"attachedSession\":\"s2\""));
        } finally {
            plugin.close();
        }
    }

    @Test
    public void pageAndPanelFacadesExposeOnlyIntendedWebAutoMethods() {
        Dbg plugin = new Dbg();
        try {
            Set<String> pageMethods = Arrays.stream(plugin.jsApi().getClass().getMethods())
                    .filter(m -> m.getDeclaringClass() != Object.class)
                    .map(Method::getName)
                    .collect(Collectors.toSet());
            assertTrue(pageMethods.containsAll(Set.of("attachWebAuto", "detachWebAuto", "attachedSession")));
            for (String forbidden : Set.of("openForAutomationSession", "webautoRunWorkflow",
                    "exportWorkflow", "importWorkflow", "initialize", "close", "findPlugin")) {
                assertFalse(pageMethods.contains(forbidden), "PageJsApi leaked " + forbidden);
            }

            Set<String> panelMethods = Arrays.stream(plugin.panelApi().getClass().getMethods())
                    .filter(m -> m.getDeclaringClass() != Object.class)
                    .map(Method::getName)
                    .collect(Collectors.toSet());
            assertTrue(panelMethods.containsAll(Set.of(
                    "webautoAvailable", "webautoSessions", "webautoDetectBrowsers",
                    "webautoCreateSession", "webautoCloseSession", "webautoShowSession", "webautoHideSession",
                    "webautoAttach", "webautoNavigate", "webautoReload", "webautoBack", "webautoForward",
                    "webautoSetRecording", "webautoValidate", "webautoRunWorkflow", "webautoRunStep",
                    "webautoSnapshot", "webautoTestTarget", "webautoCancelTask", "webautoCancelSession",
                    "webautoConfirm", "webautoTaskStatus", "webautoTaskResult",
                    "exportWorkflow", "importWorkflow")));
            for (String forbidden : Set.of("openForAutomationSession", "initialize", "close",
                    "firebug", "findPlugin")) {
                assertFalse(panelMethods.contains(forbidden), "PanelJsApi leaked " + forbidden);
            }
        } finally {
            plugin.close();
        }
    }

    private static final class FakeWebAutoBridge implements WebAutoDebugBridge {

        volatile DebugEventListener listener_;
        volatile String lastCmdSession_;
        volatile String lastCmdName_;
        final AtomicBoolean handleClosed_ = new AtomicBoolean(false);
        final AtomicReference<Consumer<String>> eventListener_ = new AtomicReference<>();
        final List<String> recordedCalls_ = new ArrayList<>();

        @Override public String listSessionsJson() { return "[{\"sessionId\":\"s1\",\"engine\":\"webview\",\"visible\":false}]"; }
        @Override public String detectBrowsersJson() { return "[]"; }
        @Override public String createSessionAsync(String configJson) { return "t-create"; }
        @Override public boolean closeSession(String sessionId) { return true; }
        @Override public boolean showSession(String sessionId) { return true; }
        @Override public boolean hideSession(String sessionId) { return true; }
        @Override public String navigateSessionAsync(String sessionId, String url) { return "t-nav"; }
        @Override public String reloadSessionAsync(String sessionId) { return "t-reload"; }
        @Override public String backSessionAsync(String sessionId) { return "t-back"; }
        @Override public String forwardSessionAsync(String sessionId) { return "t-fwd"; }

        @Override
        public AutoCloseable attachDebugger(String sessionId, String agentSource, DebugEventListener listener) {
            assertNotNull(agentSource);
            listener_ = listener;
            handleClosed_.set(false);
            return () -> handleClosed_.set(true);
        }

        @Override
        public boolean dispatchAgentCommand(String sessionId, String id, String name, String argsJson) {
            lastCmdSession_ = sessionId;
            lastCmdName_ = name;
            return true;
        }

        @Override public boolean setSessionRecording(String sessionId, boolean active) {
            recordedCalls_.add(sessionId + ":" + active);
            return true;
        }

        @Override public String validateWorkflowJson(String workflowJson) { return "{\"valid\":true,\"stepCount\":1,\"errors\":[]}"; }
        @Override public String runWorkflowAsync(String sessionId, String workflowJson, String optionsJson) { return "t-wf"; }
        @Override public String runStepAsync(String sessionId, String stepJson, String varsJson) { return "t-step"; }
        @Override public String snapshotSessionAsync(String sessionId, String optionsJson) { return "t-snap"; }
        @Override public String testTargetAsync(String sessionId, String target, boolean highlight) { return "t-test"; }
        @Override public boolean cancelTask(String taskId) { return true; }
        @Override public int cancelSessionTasks(String sessionId) { return 1; }
        @Override public boolean confirmTask(String confirmId, boolean approved) { return true; }
        @Override public String taskStatusJson(String taskId) { return "{}"; }
        @Override public String taskResultJson(String taskId) { return "{}"; }

        @Override
        public AutoCloseable addWorkflowEventListener(Consumer<String> eventJsonListener) {
            eventListener_.set(eventJsonListener);
            return () -> eventListener_.set(null);
        }
    }
}
