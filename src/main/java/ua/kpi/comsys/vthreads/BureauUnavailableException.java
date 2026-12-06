package ua.kpi.comsys.vthreads;

import java.io.Serial;

/**
 * I/O failure while calling a rating agency: connection error, read timeout or an
 * interrupted call. The original low-level exception is kept as the cause.
 */
public class BureauUnavailableException extends RuntimeException {

    /** Serialization version. */
    @Serial
    private static final long serialVersionUID = 1L;

    /** Name of the agency that could not be reached (serializable state). */
    private final String agencyName;

    /**
     * Creates the exception.
     *
     * @param agencyName name of the unavailable agency
     * @param message    failure description
     * @param cause      original exception (for example {@link java.net.SocketTimeoutException})
     */
    public BureauUnavailableException(String agencyName, String message, Throwable cause) {
        super("[" + agencyName + "] " + message, cause);
        this.agencyName = agencyName;
    }

    /**
     * Name of the agency that failed.
     *
     * @return agency name
     */
    public String agencyName() {
        return agencyName;
    }
}
