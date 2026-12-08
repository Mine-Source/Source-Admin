package com.sourceadmin.api;

/** Signals that an external addon's lifecycle callback failed. */
public final class AddonLifecycleException extends RuntimeException {
    public AddonLifecycleException(String message, Throwable cause) {
        super(message, cause);
    }
}
