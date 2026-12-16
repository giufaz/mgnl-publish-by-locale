package com.giufaz.magnolia.localepublishing;

/** A publication or unpublication by locale refused: the message is for editors, and nothing was written. */
public class PublishByLocaleException extends RuntimeException {

    public PublishByLocaleException(String message) {
        super(message);
    }

    public PublishByLocaleException(String message, Throwable cause) {
        super(message, cause);
    }
}
