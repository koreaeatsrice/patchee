package gtPlusPlus.core.container;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * TEST FIXTURE ONLY — not shipped code.
 *
 * <p>
 * A type-use marker with runtime retention, put on the fixture's shift-click
 * return type so the compiled method carries a {@code RuntimeVisibleTypeAnnotations}
 * entry. Real GT++ methods carry type annotations too, and the transformer must
 * drop them along with the rest of the old body; without this marker the test
 * could not tell a cleared method from one that was never annotated.
 */
@Target(ElementType.TYPE_USE)
@Retention(RetentionPolicy.RUNTIME)
public @interface Marker {}
