package gal.usc.etse.es.shitRun.exception;

import lombok.Getter;

@Getter
public class InvalidRefreshTokenException extends Exception {
    private final String token;

    public InvalidRefreshTokenException(String token) {
        super("Invalid refresh token ");
        this.token = token;
    }
}
