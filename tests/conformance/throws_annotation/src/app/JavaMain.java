package app;

import java.io.IOException;

public class JavaMain {
  public static void main(String[] args) {
    StringBuilder out = new StringBuilder();
    try {
      new Files.Writer().writeTo(out);
      new Files.Writer().pause(out);
      Files.flush(out);
      Files.Collecting sink = new Files.Collecting();
      sink.put("line");
      out.append("\n").append(sink.lines);
    } catch (IOException | InterruptedException e) {
      throw new AssertionError(e);
    }
    System.out.println(out);
  }
}
