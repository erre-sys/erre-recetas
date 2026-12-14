package ec.com.erre.recipes.application;

/**
 * A field that is valid on its own but not with the rest, such as a repeated name. The REST adapter
 * answers 400 with the field and the message under {@code messageKey}.
 *
 * @param field as in the request body: {@code indirectCosts[2].name}
 */
public class InvalidFieldException extends RuntimeException {

    private final String field;
    private final String messageKey;

    public InvalidFieldException(String field, String messageKey) {
        super("Invalid field " + field + ": " + messageKey);
        this.field = field;
        this.messageKey = messageKey;
    }

    public String field() {
        return field;
    }

    public String messageKey() {
        return messageKey;
    }
}
