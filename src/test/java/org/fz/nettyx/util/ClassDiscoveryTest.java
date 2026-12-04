package org.fz.nettyx.util;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.objectweb.asm.ClassWriter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;
import java.util.Set;
import java.util.jar.JarEntry;
import java.util.jar.JarOutputStream;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.objectweb.asm.Opcodes.*;

public class ClassDiscoveryTest {

    private static final String PACKAGE = "fixture.discovery";
    private static final String DIRECTORY_CLASS = PACKAGE + ".Model$Nested";
    private static final String JAR_CLASS = PACKAGE + ".Packaged";
    private static final String OPTIONAL_CLASS = PACKAGE + ".OptionalType";
    private static final String OUTSIDE_CLASS = PACKAGE + "extra.Outside";

    @Rule
    public TemporaryFolder temp = new TemporaryFolder();

    @Test
    public void customLoaderDiscoversPackageResourcesWithoutInitializingClasses() throws Exception {
        Path directory = temp.newFolder("classes with spaces").toPath();
        Path nested = directory.resolve(classEntry(DIRECTORY_CLASS));
        Files.createDirectories(nested.getParent());
        Files.write(nested, classFile(DIRECTORY_CLASS, "java/lang/Object", true));

        Path jar = temp.newFile("models with spaces.jar").toPath();
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            putEntry(output, PACKAGE.replace('.', '/') + "/", new byte[0]);
            putEntry(output, classEntry(JAR_CLASS), classFile(JAR_CLASS, "java/lang/Object", false));
            putEntry(output, classEntry(OPTIONAL_CLASS), classFile(OPTIONAL_CLASS, "fixture/discovery/Missing", false));
            putEntry(output, classEntry(OUTSIDE_CLASS), classFile(OUTSIDE_CLASS, "java/lang/Object", false));
            putEntry(output, "META-INF/versions/21/" + classEntry(JAR_CLASS), classFile(JAR_CLASS, "java/lang/Object", false));
            putEntry(output, PACKAGE.replace('.', '/') + "/model.properties", new byte[0]);
        }

        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        URL jarRoot = URI.create("jar:" + jar.toUri() + "!/").toURL();
        try (URLClassLoader fixtures = new URLClassLoader(new URL[]{directory.toUri().toURL(), jar.toUri().toURL()}, null)) {
            // The context loader advertises package resources without advertising classpath URLs.
            ClassLoader loader = new ClassLoader(null) {
                @Override
                protected Enumeration<URL> findResources(String name) throws IOException {
                    if (name.isEmpty()) {
                        return Collections.enumeration(List.of(directory.toUri().toURL(), jarRoot));
                    }
                    return fixtures.findResources(name);
                }

                @Override
                protected Class<?> findClass(String name) throws ClassNotFoundException {
                    return fixtures.loadClass(name);
                }
            };
            thread.setContextClassLoader(loader);

            Class<?> nestedType = Class.forName(DIRECTORY_CLASS, false, loader);
            Class<?> packagedType = Class.forName(JAR_CLASS, false, loader);
            Class<?> outsideType = Class.forName(OUTSIDE_CLASS, false, loader);
            assertEquals(Set.of(nestedType, packagedType), ClassDiscovery.scan(PACKAGE + "."));
            assertEquals(Set.of(nestedType, packagedType, outsideType), ClassDiscovery.scan(""));
            assertThrows(NoClassDefFoundError.class, () -> Class.forName(OPTIONAL_CLASS, false, loader));
            assertThrows(ExceptionInInitializerError.class, () -> Class.forName(DIRECTORY_CLASS, true, loader));
        }
        finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Test
    public void fallsBackToTheDefiningLoaderForAnExactClassName() {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(null);
        try {
            assertEquals(Set.of(ClassDiscoveryTest.class), ClassDiscovery.scan(ClassDiscoveryTest.class.getName()));
            assertTrue(ClassDiscovery.scan("").contains(ClassDiscoveryTest.class));
        }
        finally {
            thread.setContextClassLoader(previous);
        }
    }

    @Test
    public void ignoresResourcesWithAnUnsupportedProtocol() throws IOException {
        assertTrue(scanResource(URI.create("jrt:/java.base/java/lang").toURL()).isEmpty());
    }

    @Test
    public void reportsAnUnavailableFileResourceWithItsCause() {
        Path missing = temp.getRoot().toPath().resolve("missing");
        UncheckedIOException error = assertThrows(UncheckedIOException.class,
                                                  () -> scanResource(missing.toUri().toURL()));
        assertTrue(error.getMessage().contains(PACKAGE));
        assertTrue(error.getCause() instanceof NoSuchFileException);
    }

    @Test
    public void discoversClassesBelowAnArchiveClassRoot() throws Exception {
        Path jar = temp.newFile("prefixed.jar").toPath();
        String classRoot = "APP-INF/classes/";
        String packageEntry = classRoot + PACKAGE.replace('.', '/') + "/";
        try (JarOutputStream output = new JarOutputStream(Files.newOutputStream(jar))) {
            putEntry(output, packageEntry, new byte[0]);
            putEntry(output, classRoot + classEntry(JAR_CLASS), classFile(JAR_CLASS, "java/lang/Object", false));
        }

        URL rootUrl = URI.create("jar:" + jar.toUri() + "!/" + classRoot).toURL();
        URL packageUrl = URI.create("jar:" + jar.toUri() + "!/" + packageEntry).toURL();
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        try (URLClassLoader fixtures = new URLClassLoader(new URL[]{rootUrl}, null)) {
            ClassLoader loader = new ClassLoader(null) {
                @Override
                protected Enumeration<URL> findResources(String name) {
                    return Collections.enumeration(List.of(packageUrl));
                }

                @Override
                protected Class<?> findClass(String name) throws ClassNotFoundException {
                    return fixtures.loadClass(name);
                }
            };
            thread.setContextClassLoader(loader);
            assertEquals(Set.of(Class.forName(JAR_CLASS, false, loader)), ClassDiscovery.scan(PACKAGE));
        }
        finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static Set<Class<?>> scanResource(URL resource) {
        Thread thread = Thread.currentThread();
        ClassLoader previous = thread.getContextClassLoader();
        thread.setContextClassLoader(new ClassLoader(null) {
            @Override
            protected Enumeration<URL> findResources(String name) {
                return Collections.enumeration(List.of(resource));
            }
        });
        try {
            return ClassDiscovery.scan(PACKAGE);
        }
        finally {
            thread.setContextClassLoader(previous);
        }
    }

    private static byte[] classFile(String name, String parent, boolean failOnInitialization) {
        ClassWriter writer = new ClassWriter(0);
        writer.visit(V21, ACC_PUBLIC | ACC_SUPER, name.replace('.', '/'), null, parent, null);
        if (failOnInitialization) {
            var initializer = writer.visitMethod(ACC_STATIC, "<clinit>", "()V", null, null);
            initializer.visitCode();
            initializer.visitTypeInsn(NEW, "java/lang/IllegalStateException");
            initializer.visitInsn(DUP);
            initializer.visitMethodInsn(INVOKESPECIAL, "java/lang/IllegalStateException", "<init>", "()V", false);
            initializer.visitInsn(ATHROW);
            initializer.visitMaxs(2, 0);
            initializer.visitEnd();
        }
        writer.visitEnd();
        return writer.toByteArray();
    }

    private static String classEntry(String name) {
        return name.replace('.', '/') + ".class";
    }

    private static void putEntry(JarOutputStream output, String name, byte[] bytes) throws IOException {
        output.putNextEntry(new JarEntry(name));
        output.write(bytes);
        output.closeEntry();
    }
}
