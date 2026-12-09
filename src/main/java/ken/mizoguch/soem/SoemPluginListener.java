/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package ken.mizoguch.soem;

import java.util.EventListener;

/**
 *
 * @author mizoguch-ken
 */
public interface SoemPluginListener extends EventListener {

    /**
     *
     * @param slave
     */
    public void errorSafeOpErrorSoemEcatCheck(int slave);

    /**
     * Called when a slave enters SAFE-OP + ERROR, before the ACK bit is written
     * (so {@code alStatusCode} still reflects the latched ESC AL Status Code).
     *
     * @param slave 1-based slave index
     * @param alStatusCode raw AL Status Code captured prior to ACK
     * @param alStatusText human-readable AL Status Code description
     */
    public default void errorSafeOpErrorSoemEcatCheck(int slave, int alStatusCode, String alStatusText) {
        errorSafeOpErrorSoemEcatCheck(slave);
    }

    /**
     *
     * @param slave
     */
    public void errorLostSoemEcatCheck(int slave);

    /**
     *
     * @param slave
     */
    public void warningSafeOpSoemEcatCheck(int slave);

    /**
     *
     * @param slave
     */
    public void messageReconfiguredSoemEcatCheck(int slave);

    /**
     *
     * @param slave
     */
    public void messageRecoveredSoemEcatCheck(int slave);

    /**
     *
     * @param slave
     */
    public void messageFoundSoemEcatCheck(int slave);

    /**
     *
     */
    public void messageAllSlavesResumedOperationalSoemEcatCheck();
}
