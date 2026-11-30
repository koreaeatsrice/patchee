package gtPlusPlus.core.container;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * TEST FIXTURE ONLY — not shipped code.
 *
 * <p>
 * The CLASS-retention twin of {@link Marker}: a type-use marker that the compiler
 * records in {@code RuntimeInvisibleTypeAnnotations}. The fixture puts it on the
 * shift-click return type and on a local variable's type, so the compiled method
 * carries invisible type annotations at both {@code METHOD_RETURN} and
 * {@code LOCAL_VARIABLE}. The transformer must drop them with the rest of the old
 * body.
 */
@Target(ElementType.TYPE_USE)
@Retention(RetentionPolicy.CLASS)
public @interface MarkerClass {}
