package com.smartbill.exception;

/** Base checked exception for all billing problems. */
public class BillingException extends Exception {
    public BillingException(String message) { super(message); }
}
