package app;

public class JavaMain {
  public static void main(String[] args) {
    Main.Names names = new Main.Names();
    try { names.plain(null); } catch (NullPointerException e) { System.out.println("plain: " + e.getMessage()); }
    try { names.withVararg(null); } catch (NullPointerException e) { System.out.println("vararg: " + e.getMessage()); }
    try { names.withoutValues(null); } catch (NullPointerException e) { System.out.println("none: " + e.getMessage()); }
  }
}
