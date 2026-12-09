package ken.mizoguch.soem;

import java.util.List;

/**
 * Immutable telemetry and hardware diagnostic snapshots exposed by {@link Soem}.
 */
public final class SoemDiagnostics {

    private SoemDiagnostics() {
    }

    public record SoemSlaveSnapshot(
            int index,
            String name,
            int state,
            int alStatusCode,
            String alStatusText,
            boolean lost,
            int configAddress,
            int aliasAddress,
            long eepMan,
            long eepId,
            long eepRev,
            int outputBits,
            int inputBits,
            boolean hasDc,
            int propagationDelay,
            int parent,
            int parentPort,
            int activePorts,
            int ebusCurrent,
            int mailboxProtocols) {
    }

    public record SoemBusSnapshot(
            boolean loaded,
            boolean running,
            String version,
            String primaryInterface,
            String secondaryInterface,
            int masterState,
            int slaveCount,
            int wkc,
            int expectedWkc,
            long cycleTimeNs,
            long dcTimeNs,
            long rxFrameCount,
            boolean hasError,
            boolean doCheckState,
            boolean overlappedMode,
            boolean packedMode,
            boolean busHasDc,
            int totalOutputBytes,
            int totalInputBytes,
            int totalEbusCurrent,
            List<SoemSlaveSnapshot> slaves) {

        public SoemBusSnapshot {
            slaves = (slaves != null) ? List.copyOf(slaves) : List.of();
        }
    }

    public record SoemEscErrorCounters(
            int slave,
            String name,
            int configAddress,
            boolean readOk,
            int invalidP0,
            int rxErrP0,
            int invalidP1,
            int rxErrP1,
            int invalidP2,
            int rxErrP2,
            int invalidP3,
            int rxErrP3,
            int fwdErrP0,
            int fwdErrP1,
            int fwdErrP2,
            int fwdErrP3,
            int pueErr,
            int pdiErr,
            int lostLinkP0,
            int lostLinkP1,
            int lostLinkP2,
            int lostLinkP3) {

        public int portErrors(int port) {
            return switch (port) {
                case 0 -> invalidP0 + rxErrP0;
                case 1 -> invalidP1 + rxErrP1;
                case 2 -> invalidP2 + rxErrP2;
                case 3 -> invalidP3 + rxErrP3;
                default -> 0;
            };
        }

        public int totalInvalidFrames() {
            return invalidP0 + invalidP1 + invalidP2 + invalidP3;
        }

        public int totalRxErrors() {
            return rxErrP0 + rxErrP1 + rxErrP2 + rxErrP3;
        }

        public int totalForwardedErrors() {
            return fwdErrP0 + fwdErrP1 + fwdErrP2 + fwdErrP3;
        }

        public int totalLostLinks() {
            return lostLinkP0 + lostLinkP1 + lostLinkP2 + lostLinkP3;
        }

        public int totalErrors() {
            return totalInvalidFrames() + totalRxErrors() + totalForwardedErrors()
                    + pueErr + pdiErr + totalLostLinks();
        }
    }

    public record SoemAdapterProbeResult(
            String ifname,
            boolean initOk,
            int configInitResult,
            List<SoemSlaveSnapshot> discoveredSlaves) {

        public SoemAdapterProbeResult {
            discoveredSlaves = (discoveredSlaves != null) ? List.copyOf(discoveredSlaves) : List.of();
        }
    }

    public record SoemEscRegisterSnapshot(
            int slave,
            int configAddress,
            int regAddress,
            boolean readOk,
            int wkc,
            byte[] data) {

        public SoemEscRegisterSnapshot {
            data = (data != null) ? data.clone() : new byte[0];
        }

        @Override
        public byte[] data() {
            return data.clone();
        }
    }

    public record SoemOdEntry(
            int index,
            int subIndex,
            int dataType,
            int bitLength,
            int objectAccess,
            String dataTypeName,
            String accessType,
            String objectName,
            String entryName) {
    }
}
