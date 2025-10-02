package com.atakmap.android.vans.tflite;

public class TFLiteException extends RuntimeException {
    public TFLiteException(String message, Throwable cause) {
        super(message, cause);
    }

    public TFLiteException(String message) {
        super(message, new Throwable());
    }
}