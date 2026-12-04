package pe.gob.saip.backend.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.TreeMap;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

/** Versiones Flyway leídas de las carpetas que la prueba declara, en orden de aplicación. */
public final class InventarioFlywayEsperado {

    private static final Pattern VERSION = Pattern.compile("^V(\\d+)__.+\\.sql$");

    private InventarioFlywayEsperado() {}

    public static List<String> versiones(String... carpetas) {
        TreeMap<Integer, String> encontradas = new TreeMap<>();
        PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
        try {
            for (String carpeta : carpetas) {
                for (Resource recurso : resolver.getResources("classpath*:" + carpeta + "/V*.sql")) {
                    String nombre = recurso.getFilename();
                    Matcher matcher = VERSION.matcher(nombre == null ? "" : nombre);
                    if (!matcher.matches()) {
                        continue;
                    }
                    int version = Integer.parseInt(matcher.group(1));
                    String previa = encontradas.putIfAbsent(version, nombre);
                    if (previa != null && !previa.equals(nombre)) {
                        throw new IllegalStateException("La versión " + version + " está repetida");
                    }
                }
            }
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
        if (encontradas.isEmpty()) {
            throw new IllegalStateException("No hay scripts Flyway en las carpetas declaradas");
        }
        return encontradas.keySet().stream().map(version -> Integer.toString(version)).toList();
    }
}
