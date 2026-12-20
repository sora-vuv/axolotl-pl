package com.github.difflib.unifieddiff;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;

/**
 * PORT: kept in Java (it was a package-private class in UnifiedDiffReader.java). It overrides
 * {@code readLine()} and calls {@code super.readLine()}, and Axolotl has no {@code super} calls.
 */
public class InternalUnifiedDiffReader extends BufferedReader {

		private String lastLine;

		public InternalUnifiedDiffReader(Reader reader) {
				super(reader);
		}

		@Override
		public String readLine() throws IOException {
				lastLine = super.readLine();
				return lastLine();
		}

		public String lastLine() {
				return lastLine;
		}
}
