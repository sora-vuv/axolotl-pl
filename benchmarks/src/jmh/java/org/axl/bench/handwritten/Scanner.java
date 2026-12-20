package org.axl.bench.handwritten;

import axl.lang.Err;
import axl.lang.Ok;
import axl.lang.Result;

public final class Scanner {

    record Parsed(long value, int next) {}

    private Scanner() {}

    private static Result<Parsed, String> number(String text, int start) {
        int pos = start;
        long value = 0;
        while (pos < text.length() && Character.isDigit(text.charAt(pos))) {
            value = value * 10 + (text.charAt(pos) - '0');
            pos++;
        }
        if (pos == start) {
            return new Err<>("number expected at " + start);
        }
        return new Ok<>(new Parsed(value, pos));
    }

    private static int skipSpaces(String text, int start) {
        int pos = start;
        while (pos < text.length() && text.charAt(pos) == ' ') {
            pos++;
        }
        return pos;
    }

    private static Result<Parsed, String> term(String text, int start) {
        Result<Parsed, String> head = number(text, start);
        if (head instanceof Err<Parsed, String>(var error)) {
            return new Err<>(error);
        }
        Parsed first = ((Ok<Parsed, String>) head).value();
        long value = first.value();
        int pos = skipSpaces(text, first.next());
        while (pos < text.length() && text.charAt(pos) == '*') {
            Result<Parsed, String> r = number(text, skipSpaces(text, pos + 1));
            if (r instanceof Err<Parsed, String>(var error)) {
                return new Err<>(error);
            }
            Parsed factor = ((Ok<Parsed, String>) r).value();
            value = value * factor.value() % 1000003;
            pos = skipSpaces(text, factor.next());
        }
        return new Ok<>(new Parsed(value, pos));
    }

    /** Evaluates statements such as {@code 12 + 3 * 45 - 6;} and folds their values into one number. */
    public static Result<Long, String> run(String text) {
        long total = 0;
        long acc = 0;
        long sign = 1;
        int pos = 0;
        while (pos < text.length()) {
            char c = text.charAt(pos);
            switch (c) {
                case ' ' -> pos++;
                case '+' -> {
                    sign = 1;
                    pos++;
                }
                case '-' -> {
                    sign = -1;
                    pos++;
                }
                case ';' -> {
                    total = total * 31 + acc;
                    acc = 0;
                    sign = 1;
                    pos++;
                }
                default -> {
                    Result<Parsed, String> r = term(text, pos);
                    if (r instanceof Err<Parsed, String>(var error)) {
                        return new Err<>(error);
                    }
                    Parsed t = ((Ok<Parsed, String>) r).value();
                    acc += sign * t.value();
                    pos = t.next();
                }
            }
        }
        return new Ok<>(total);
    }
}
