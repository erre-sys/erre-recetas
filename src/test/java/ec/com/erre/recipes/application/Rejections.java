package ec.com.erre.recipes.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;

/** Checks that a use case rejects a field with the message the user will read. */
final class Rejections {

    private Rejections() {}

    static void assertRejected(ThrowingCallable call, String messageKey) {
        assertThatThrownBy(call)
                .isInstanceOfSatisfying(
                        InvalidFieldException.class,
                        ex -> assertThat(ex.messageKey()).isEqualTo(messageKey));
    }
}
