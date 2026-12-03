import java.io.File;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;
import java.util.jar.JarEntry;
import java.util.jar.JarFile;

/** Links every class in a jar (getDeclaredMethods forces HotSpot to link, which runs the verifier). */
public class VerifyJar {
    public static void main(String[] args) throws Exception {
        File jar = new File(args[0]);
        List<String> verifyErrors = new ArrayList<>();
        int checked = 0, unresolved = 0;
        try (URLClassLoader loader = new URLClassLoader(new URL[] {jar.toURI().toURL()}, ClassLoader.getPlatformClassLoader());
             JarFile file = new JarFile(jar)) {
            for (JarEntry entry : java.util.Collections.list(file.entries())) {
                String name = entry.getName();
                if (!name.endsWith(".class") || name.contains("module-info") || name.startsWith("META-INF/")) continue;
                String className = name.substring(0, name.length() - 6).replace('/', '.');
                checked++;
                try {
                    Class<?> type = Class.forName(className, false, loader);
                    type.getDeclaredMethods();
                } catch (VerifyError error) {
                    verifyErrors.add(className + ": " + error.getMessage().lines().findFirst().orElse(""));
                } catch (LinkageError | ClassNotFoundException | SecurityException error) {
                    unresolved++;
                }
            }
        }
        System.out.println("checked " + checked + " classes, unresolved (optional deps) " + unresolved + ", VerifyError " + verifyErrors.size());
        verifyErrors.stream().limit(30).forEach(System.out::println);
        System.exit(verifyErrors.isEmpty() ? 0 : 1);
    }
}
