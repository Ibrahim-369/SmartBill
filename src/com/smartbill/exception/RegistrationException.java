package com.smartbill.exception;

/** The sign-up details were not acceptable. */
public class RegistrationException extends BillingException {
    public RegistrationException(String message) { super(message); }
}
