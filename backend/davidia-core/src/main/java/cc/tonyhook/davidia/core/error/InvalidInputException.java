package cc.tonyhook.davidia.core.error;

public class InvalidInputException extends RuntimeException {
    public static void require(boolean valid) {
        if (!valid) {
            throw new InvalidInputException();
        }
    }
}
