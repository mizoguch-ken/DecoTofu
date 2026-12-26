/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.decotofu;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import ken.mizoguch.webviewer.DesignWebController;
import javafx.application.Platform;

/**
 *
 * @author mizoguch-ken
 */
public class ShutdownHook extends Thread {

    private static final long CLEANUP_WAIT_SECONDS = 5;

    final DesignWebController controller_;

    /**
     *
     * @param controller
     */
    public ShutdownHook(DesignWebController controller) {
        controller_ = controller;
    }

    @Override
    public void run() {
        if ((controller_ == null) || controller_.isExit()) {
            return;
        }
        if (Platform.isFxApplicationThread()) {
            controller_.cleanUp();
        } else {
            CountDownLatch latch = new CountDownLatch(1);
            AtomicBoolean fxStarted = new AtomicBoolean(false);
            AtomicBoolean fallbackStarted = new AtomicBoolean(false);
            try {
                Platform.runLater(() -> {
                    try {
                        if (fallbackStarted.get()) {
                            return;
                        }
                        fxStarted.set(true);
                        controller_.cleanUp();
                    } finally {
                        latch.countDown();
                    }
                });
                latch.await(CLEANUP_WAIT_SECONDS, TimeUnit.SECONDS);
                if (!controller_.isExit() && !fxStarted.get() && fallbackStarted.compareAndSet(false, true)) {
                    // FX toolkit dropped runLater after exit or timed out before cleanUp() began
                    controller_.cleanUpNonUi();
                } else if (!controller_.isExit() && fallbackStarted.compareAndSet(false, true)) {
                    // cleanUp() started on FX thread but timed out (e.g. blocked in confirmation dialog)
                    controller_.cleanUpNonUi();
                }
            } catch (IllegalStateException ex) {
                // FX toolkit has already stopped
                if (fallbackStarted.compareAndSet(false, true)) {
                    controller_.cleanUpNonUi();
                }
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }
    }
}
