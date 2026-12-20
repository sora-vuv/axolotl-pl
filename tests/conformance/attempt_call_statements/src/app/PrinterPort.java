package app;

import java.io.IOException;
import java.util.Arrays;

public final class PrinterPort {
    public void write(String[] words) throws IOException {
        if (words.length == 0) {
            throw new IOException("empty line");
        }
        System.out.println(Arrays.toString(words));
    }
}
