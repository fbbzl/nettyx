package org.fz.nettyx.util;

import com.google.common.base.CharMatcher;
import com.google.common.base.MoreObjects;
import com.google.common.reflect.ClassPath;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.JarURLConnection;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.jar.JarFile;

/** Finds serializer classes without initializing them. */
public final class ClassDiscovery
{
    private ClassDiscovery() { }

    public static Set<Class<?>> scan(String... basePackages)
    {
        ClassLoader loader = Thread.currentThread().getContextClassLoader();
        if (loader == null) loader = ClassDiscovery.class.getClassLoader();

        List<String> packages = Arrays.stream(basePackages)
                .map(name -> name.endsWith(".") ? name.substring(0, name.length() - 1) : name)
                .distinct()
                .toList();
        Set<String> names = new LinkedHashSet<>();
        try {
            for (ClassPath.ClassInfo candidate : ClassPath.from(loader).getAllClasses()) {
                String name = candidate.getName();
                if (packages.stream().anyMatch(base -> matches(name, base))) names.add(name);
            }
            // Some loaders expose package resources that are absent from their classpath URLs.
            for (String base : packages) addPackageResources(loader, base, names);
        } catch (IOException cause) {
            throw new UncheckedIOException("could not discover classes in " + packages, cause);
        }

        Set<Class<?>> classes = new HashSet<>();
        for (String name : names) {
            try {
                classes.add(Class.forName(name, false, loader));
            } catch (ClassNotFoundException | NoClassDefFoundError | UnsupportedClassVersionError ignored) {
                // Optional classes can be present in the discovery path without their dependencies.
            }
        }
        return classes;
    }

    private static boolean matches(String name, String base)
    {
        return base.isEmpty() || name.equals(base) || name.startsWith(base + ".");
    }

    private static void addPackageResources(ClassLoader loader, String base, Set<String> names) throws IOException
    {
        String resourceName = base.replace('.', '/');
        for (URL resource : Collections.list(loader.getResources(resourceName))) {
            switch (resource.getProtocol()) {
                case "file" -> addDirectory(resource, base, names);
                case "jar" -> addJar(resource, resourceName, names);
                default -> { }
            }
        }
    }

    private static void addDirectory(URL resource, String base, Set<String> names) throws IOException
    {
        Path directory = Path.of(java.net.URI.create(resource.toExternalForm()));

        try (var paths = Files.walk(directory)) {
            paths.filter(Files::isRegularFile).forEach(path -> {
                String relative = directory.relativize(path).toString().replace('\\', '/');
                addClassName(base.isEmpty() ? relative : base.replace('.', '/') + "/" + relative, names);
            });
        }
    }

    private static void addJar(URL resource, String localPackage, Set<String> names) throws IOException
    {
        JarURLConnection connection = (JarURLConnection) resource.openConnection();
        connection.setUseCaches(false);
        String entryName = CharMatcher.is('/').trimTrailingFrom(MoreObjects.firstNonNull(connection.getEntryName(), localPackage));
        String prefix = entryName.isEmpty() ? "" : entryName + "/";
        int classRootLength = Math.max(0, entryName.lastIndexOf(localPackage));
        try (JarFile jar = connection.getJarFile()) {
            jar.stream().filter(entry -> !entry.isDirectory() && entry.getName().startsWith(prefix))
               .forEach(entry -> addClassName(entry.getName().substring(classRootLength), names));
        }
    }

    private static void addClassName(String path, Set<String> names)
    {
        if (path.endsWith(".class") && !path.startsWith("META-INF/")) {
            names.add(path.substring(0, path.length() - ".class".length()).replace('/', '.'));
        }
    }
}
