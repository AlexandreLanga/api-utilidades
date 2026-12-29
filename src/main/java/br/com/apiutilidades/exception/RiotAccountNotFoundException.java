package br.com.apiutilidades.exception;

public class RiotAccountNotFoundException extends RuntimeException {
    public RiotAccountNotFoundException(String message) {
        super(message);
    }
}
