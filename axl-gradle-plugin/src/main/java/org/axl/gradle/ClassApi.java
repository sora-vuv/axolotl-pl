package org.axl.gradle;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.gradle.api.file.FileType;
import org.gradle.work.ChangeType;
import org.gradle.work.FileChange;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.FieldVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.RecordComponentVisitor;
import org.objectweb.asm.TypePath;

/**
 * What the translation reads of a class on the classpath: its declarations, annotations and parameter names, not
 * its code, line numbers, source file or SMAP. A task keeps the digests of the classes in the class directories of
 * its classpath, such as the main classes that the tests are translated against, next to its output, so that a build
 * that changed only code in them translates the same files as the build before.
 */
final class ClassApi {

    /** In the output directory of the task, for the classes the output was translated against. */
    static final String STATE = ".axl-classpath-api";

    // Anonymous and local classes: `Outer$1`, `Outer$1Local`; no code names them.
    private static final Pattern UNNAMED = Pattern.compile(".*\\$\\d.*");

    private static final int KEPT = 50_000;
    private static final Map<String, Seen> SEEN = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Seen> eldest) {
            return size() > KEPT;
        }
    };

    private record Seen(List<Object> file, String digest) {}

    private ClassApi() {}

    /** Whether the file is a class that code can name, as opposed to an anonymous or a local one. */
    static boolean isNamedClass(String fileName) {
        return fileName.endsWith(".class") && !UNNAMED.matcher(fileName).matches();
    }

    /** The digest of a class file, which is read again only when its size, time or identity changed. */
    static String digest(Path classFile, BasicFileAttributes attributes) throws IOException {
        List<Object> file = List.of(attributes.size(), attributes.lastModifiedTime(), String.valueOf(attributes.fileKey()));
        String key = classFile.toString();
        synchronized (SEEN) {
            Seen seen = SEEN.get(key);
            if (seen != null && seen.file().equals(file)) {
                return seen.digest();
            }
        }
        String digest = digest(classFile);
        synchronized (SEEN) {
            SEEN.put(key, new Seen(file, digest));
        }
        return digest;
    }

    /** The digests of the class files in the directories among these classpath entries, by path. */
    static Map<String, String> of(Iterable<Path> classpath) throws IOException {
        Map<String, String> result = new TreeMap<>();
        for (Path entry : classpath) {
            if (Files.isDirectory(entry)) {
                try (Stream<Path> files = Files.walk(entry)) {
                    for (Path file : files.filter(f -> isNamedClass(f.getFileName().toString()) && Files.isRegularFile(f)).toList()) {
                        result.put(file.toString(), digest(file));
                    }
                } catch (UncheckedIOException e) {
                    throw e.getCause();
                }
            }
        }
        return result;
    }

    /**
     * Applies the changes of a classpath to the digests, which are those of the build before.
     *
     * @return whether no class changed in what the translation reads; a jar always has
     */
    static boolean apply(Iterable<FileChange> changes, Map<String, String> digests) {
        boolean same = true;
        for (FileChange change : changes) {
            String name = change.getFile().getName();
            if (change.getFileType() == FileType.DIRECTORY) {
                continue;
            }
            if (name.endsWith(".jar") || name.endsWith(".zip") || name.endsWith(".jmod")) {
                same = false;
            } else if (isNamedClass(name)) {
                String path = change.getFile().getPath();
                if (change.getChangeType() == ChangeType.REMOVED) {
                    same &= digests.remove(path) == null;
                    continue;
                }
                try {
                    String digest = digest(change.getFile().toPath());
                    same &= digest.equals(digests.put(path, digest));
                } catch (IOException | RuntimeException e) {
                    // Not a class file that can be read; the next build reads the whole classpath again.
                    digests.remove(path);
                    same = false;
                }
            }
        }
        return same;
    }

    static Map<String, String> read(Path file) {
        Map<String, String> result = new HashMap<>();
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                int tab = line.lastIndexOf('\t');
                result.put(line.substring(0, tab), line.substring(tab + 1));
            }
        } catch (IOException | RuntimeException e) {
            return null;
        }
        return result;
    }

    static void write(Path file, Map<String, String> digests) throws IOException {
        List<String> lines = new TreeMap<>(digests).entrySet().stream().map(e -> e.getKey() + "\t" + e.getValue()).toList();
        Files.write(file, lines, StandardCharsets.UTF_8);
    }

    static String digest(Path classFile) throws IOException {
        StringBuilder text = new StringBuilder();
        new ClassReader(Files.readAllBytes(classFile)).accept(new Declarations(text), ClassReader.SKIP_CODE | ClassReader.SKIP_FRAMES);
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8)), 0, 16);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean hidden(int access) {
        return (access & (Opcodes.ACC_PRIVATE | Opcodes.ACC_SYNTHETIC)) != 0;
    }

    /** Writes down what is declared, leaving out private and synthetic members and the classes nobody can name. */
    private static final class Declarations extends ClassVisitor {

        private final StringBuilder text;

        Declarations(StringBuilder text) {
            super(Opcodes.ASM9);
            this.text = text;
        }

        @Override
        public void visit(int version, int access, String name, String signature, String superName, String[] interfaces) {
            text.append("class ").append(version).append(' ').append(access).append(' ').append(name).append(' ').append(signature)
                    .append(' ').append(superName).append(' ').append(interfaces == null ? "" : String.join(",", interfaces)).append('\n');
        }

        @Override
        public void visitNestHost(String nestHost) {
            text.append("host ").append(nestHost).append('\n');
        }

        @Override
        public void visitNestMember(String nestMember) {
            if (!UNNAMED.matcher(nestMember).matches()) {
                text.append("member ").append(nestMember).append('\n');
            }
        }

        @Override
        public void visitPermittedSubclass(String permittedSubclass) {
            text.append("permits ").append(permittedSubclass).append('\n');
        }

        @Override
        public void visitInnerClass(String name, String outerName, String innerName, int access) {
            if (outerName != null && innerName != null && (access & Opcodes.ACC_PRIVATE) == 0) {
                text.append("inner ").append(name).append(' ').append(outerName).append(' ').append(innerName).append(' ').append(access).append('\n');
            }
        }

        @Override
        public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
            return new Annotation(text, "annotation " + visible + ' ' + descriptor);
        }

        @Override
        public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
            return new Annotation(text, "type annotation " + typeRef + ' ' + typePath + ' ' + visible + ' ' + descriptor);
        }

        @Override
        public RecordComponentVisitor visitRecordComponent(String name, String descriptor, String signature) {
            text.append("component ").append(name).append(' ').append(descriptor).append(' ').append(signature).append('\n');
            return new RecordComponentVisitor(Opcodes.ASM9) {
                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    return new Annotation(text, "annotation " + visible + ' ' + descriptor);
                }

                @Override
                public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
                    return new Annotation(text, "type annotation " + typeRef + ' ' + typePath + ' ' + visible + ' ' + descriptor);
                }
            };
        }

        @Override
        public FieldVisitor visitField(int access, String name, String descriptor, String signature, Object value) {
            if (hidden(access)) {
                return null;
            }
            text.append("field ").append(access).append(' ').append(name).append(' ').append(descriptor).append(' ').append(signature)
                    .append(' ').append(value).append('\n');
            return new FieldVisitor(Opcodes.ASM9) {
                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    return new Annotation(text, "annotation " + visible + ' ' + descriptor);
                }

                @Override
                public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
                    return new Annotation(text, "type annotation " + typeRef + ' ' + typePath + ' ' + visible + ' ' + descriptor);
                }
            };
        }

        @Override
        public MethodVisitor visitMethod(int access, String name, String descriptor, String signature, String[] exceptions) {
            if (hidden(access)) {
                return null;
            }
            text.append("method ").append(access).append(' ').append(name).append(' ').append(descriptor).append(' ').append(signature)
                    .append(' ').append(exceptions == null ? "" : String.join(",", exceptions)).append('\n');
            return new MethodVisitor(Opcodes.ASM9) {
                @Override
                public void visitParameter(String name, int access) {
                    text.append("parameter ").append(name).append(' ').append(access).append('\n');
                }

                @Override
                public AnnotationVisitor visitAnnotationDefault() {
                    return new Annotation(text, "default");
                }

                @Override
                public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
                    return new Annotation(text, "annotation " + visible + ' ' + descriptor);
                }

                @Override
                public AnnotationVisitor visitTypeAnnotation(int typeRef, TypePath typePath, String descriptor, boolean visible) {
                    return new Annotation(text, "type annotation " + typeRef + ' ' + typePath + ' ' + visible + ' ' + descriptor);
                }

                @Override
                public AnnotationVisitor visitParameterAnnotation(int parameter, String descriptor, boolean visible) {
                    return new Annotation(text, "parameter annotation " + parameter + ' ' + visible + ' ' + descriptor);
                }
            };
        }
    }

    private static final class Annotation extends AnnotationVisitor {

        private final StringBuilder text;

        Annotation(StringBuilder text, String head) {
            super(Opcodes.ASM9);
            this.text = text;
            text.append(head).append('(');
        }

        @Override
        public void visit(String name, Object value) {
            text.append(name).append('=').append(value.getClass().isArray() ? arrayText(value) : value)
                    .append(',');
        }

        @Override
        public void visitEnum(String name, String descriptor, String value) {
            text.append(name).append('=').append(descriptor).append('.').append(value).append(',');
        }

        @Override
        public AnnotationVisitor visitAnnotation(String name, String descriptor) {
            return new Annotation(text, name + "=@" + descriptor);
        }

        @Override
        public AnnotationVisitor visitArray(String name) {
            return new Annotation(text, name + "=[");
        }

        @Override
        public void visitEnd() {
            text.append(")\n");
        }

        private static String arrayText(Object array) {
            StringBuilder result = new StringBuilder("[");
            for (int i = 0; i < java.lang.reflect.Array.getLength(array); i++) {
                result.append(java.lang.reflect.Array.get(array, i)).append(',');
            }
            return result.append(']').toString();
        }
    }
}
