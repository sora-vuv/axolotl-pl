package foreign;
import org.jspecify.annotations.*;
import axl.lang.Nulls.Typed;
import axl.lang.Nulls.Inferred;
@NullUnmarked public class Probe<T extends @Nullable Object> {
 public static @NonNull String @NonNull [] strict = new String[]{"safe"};
 public static @NonNull String @NonNull [] source = new String[]{"safe"};
 public static String @NonNull [] unknown = new String[]{null};
 public static String @NonNull [] unknownSafe = new String[]{"safe"};
 public static @Nullable String @NonNull [] nullable = new String[]{null};
 public static @Nullable String @NonNull [] nullableSource = new String[]{null};
 public static @NonNull String @Nullable [] nullableRoot = new String[]{"safe"};
 public static @Nullable @NonNull String @NonNull [] conflict = new String[]{null};
 public static @Nullable @NonNull String @NonNull [] conflictSource = new String[]{null};
 public static @NonNull Object @NonNull [] objects = new Object[]{"safe"};
 public static @NonNull Object @NonNull [] @NonNull [] strictDeep = new Object[][]{{"safe"}};
 public static @Nullable String @NonNull [] @NonNull [] nullableDeep = new String[][]{{null}};
 public static @Nullable String @NonNull [] @NonNull [] deepSource = new String[][]{{null}};
 public static @NonNull String @NonNull [] @Nullable [] nullableRows = new String[][]{null};
 public static @NonNull String @NonNull [] @Nullable [] rowSource = new String[][]{null};
 public static int @NonNull [] primitiveSource = new int[]{1};
 public static @Nullable @NonNull int @NonNull [] primitiveMisuse = new int[]{1};
 public static int @NonNull [] @NonNull [] strictInts = new int[][]{{1}};
 public static int @NonNull [] @NonNull [] sourceInts = new int[][]{{1}};
 public static int @NonNull [] @Nullable [] nullableIntSource = new int[][]{null};
 public static int @NonNull [] @Nullable [] nullableIntTarget = new int[][]{null};
 public @NonNull T @NonNull [] item;
 public @Nullable T @NonNull [] maybe;
 public Probe(@NonNull T[] safe, @Nullable T[] nullable) { item = safe; maybe = nullable; }
 public static @NonNull Probe<@Nullable String> box() { return new Probe<>(new String[]{"safe"}, new String[]{null}); }
 @NullMarked public static class Validated { public String[] value() { return new String[]{"safe"}; } }
 public static @NonNull Validated typed(String[] ignored) { return new Validated(); }
 public static class RuntimeLookalike {
  public static @NonNull Typed<@NonNull String @NonNull []> typed(String[] ignored) {
   return axl.lang.Nulls.typed(new String[]{"safe"});
  }
 }
 public static class RootLookalike {
  public static @NonNull Typed<@NonNull String @NonNull []> requireNonNull(Typed<?> ignored) {
   return axl.lang.Nulls.typed(new String[]{"safe"});
  }
  public static @NonNull Inferred<@NonNull String @NonNull []> sure(Inferred<?> ignored) {
   return axl.lang.Nulls.inferred(new String[]{"safe"});
  }
 }
 @NullMarked public static class Marked {
  public @NonNull String[] item = new String[]{"safe"};
  public @Nullable String[] maybe = new String[]{null};
 }
}
