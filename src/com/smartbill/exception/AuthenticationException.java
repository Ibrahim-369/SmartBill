package com.smartbill.exception;

/** Wrong credentials, locked account, or no valid session. */
public class AuthenticationException extends BillingException {
    public AuthenticationException(String message) { super(message); }
}
