package service;

import model.AllotmentResult;
import model.Application;

/**
 * Core service interface for the allotment engine.
 */
public interface AllotmentService {

    /**
     * Process an application for allotment.
     *
     * @param application the user's application to subscribe
     * @return result indicating success, rejection, or rate-limiting
     */
    public AllotmentResult apply(Application application);
}
