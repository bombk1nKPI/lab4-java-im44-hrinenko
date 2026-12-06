package ua.kpi.comsys.vthreads;

/**
 * Client of an external rating agency. Calls are <b>blocking</b> I/O operations: the calling
 * thread waits for the agency response.
 */
public interface CreditAgency {

    /**
     * Agency name, copied into {@link RiskScore#agencyName()}.
     *
     * @return agency name
     */
    String name();

    /**
     * Requests the borrower's risk score. Blocks the calling thread until a response arrives.
     *
     * @param request validated credit application
     * @return agency response
     * @throws BureauUnavailableException if the agency could not be reached (I/O failure,
     *                                    timeout or interruption)
     */
    RiskScore assess(CreditRequest request);
}
