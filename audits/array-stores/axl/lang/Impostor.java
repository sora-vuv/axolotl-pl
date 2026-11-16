package axl.lang;
import org.jspecify.annotations.*;
import axl.lang.Nulls.Typed;
import axl.lang.Nulls.Inferred;
@NullMarked public class Impostor {
 public static String[] box(String[] ignored) { return new String[]{"safe"}; }
 public static @NonNull Typed<@NonNull String @NonNull []> requireNonNull(Typed<?> ignored) {
  return Nulls.typed(new String[]{"safe"});
 }
 public static @NonNull Inferred<@NonNull String @NonNull []> sure(Inferred<?> ignored) {
  return Nulls.inferred(new String[]{"safe"});
 }
}
