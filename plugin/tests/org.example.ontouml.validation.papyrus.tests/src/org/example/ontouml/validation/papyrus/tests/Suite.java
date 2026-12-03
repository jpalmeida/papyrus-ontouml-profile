package org.example.ontouml.validation.papyrus.tests;

/** A set of acceptance tests: methods annotated with {@link AcceptanceTests.Test}. */
interface Suite {
    void setUp() throws Exception;

    void tearDown();

    /** Observations recorded by the last test, for the report. */
    String notes();
}
