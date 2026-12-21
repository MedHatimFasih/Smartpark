package ma.emsi.smartpark.common.api;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.json.Json;
import jakarta.json.JsonObject;
import jakarta.json.JsonString;
import jakarta.ws.rs.HeaderParam;
import jakarta.ws.rs.HttpMethod;
import jakarta.ws.rs.PathParam;
import jakarta.ws.rs.QueryParam;
import jakarta.ws.rs.core.Response;
import java.io.Reader;
import java.lang.annotation.Annotation;
import java.lang.reflect.Method;
import java.lang.reflect.Parameter;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import ma.emsi.smartpark.common.config.RestApplication;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** openapi.json (page Swagger) doit décrire exactement les classes de l'API : adresses, paramètres et champs. */
class OpenApiTest {

    private static final Path WEBAPP = Path.of("src/main/webapp");
    private static JsonObject doc;

    @BeforeAll
    static void read() throws Exception {
        try (Reader file = Files.newBufferedReader(WEBAPP.resolve("openapi.json"))) {
            doc = Json.createReader(file).readObject();
        }
    }

    @Test
    void chaqueOperationEstDecrite() throws Exception {
        Set<String> inCode = new TreeSet<>();
        for (Class<?> resource : resources()) {
            for (Method method : resource.getDeclaredMethods()) {
                String verb = verb(method);
                if (verb != null) {
                    String path = path(resource, method);
                    inCode.add(verb + " " + path);
                    JsonObject item = doc.getJsonObject("paths").getJsonObject(path);
                    assertTrue(item != null && item.containsKey(verb), "Absent de openapi.json : " + verb + " " + path);
                    check(verb + " " + path, method, item.getJsonObject(verb));
                }
            }
        }
        Set<String> inDoc = new TreeSet<>();
        doc.getJsonObject("paths").forEach((path, item) -> item.asJsonObject().keySet().forEach(verb -> inDoc.add(verb + " " + path)));
        assertEquals(inCode, inDoc);
    }

    @Test
    void lesFichiersDeLaPageExistent() throws Exception {
        Matcher files = Pattern.compile("webjars/[^\"]+").matcher(Files.readString(WEBAPP.resolve("api-docs.html")));
        int found = 0;
        for (; files.find(); found++) {
            assertNotNull(getClass().getResource("/META-INF/resources/" + files.group()), files.group());
        }
        assertEquals(2, found);
    }

    private static void check(String where, Method method, JsonObject operation) {
        Set<String> params = new TreeSet<>();
        for (Parameter p : method.getParameters()) {
            if (p.isAnnotationPresent(PathParam.class)) {
                params.add("path " + p.getAnnotation(PathParam.class).value());
            } else if (p.isAnnotationPresent(QueryParam.class)) {
                params.add("query " + p.getAnnotation(QueryParam.class).value());
            } else if (p.isAnnotationPresent(HeaderParam.class)) {
                params.add("header " + p.getAnnotation(HeaderParam.class).value());
            } else {
                assertTrue(operation.containsKey("requestBody"), where + " : corps absent");
                checkFields(where + " (envoyé)", p.getParameterizedType(), schema(operation.getJsonObject("requestBody")));
            }
        }
        Set<String> documented = !operation.containsKey("parameters") ? Set.of()
                : operation.getJsonArray("parameters").getValuesAs(JsonObject.class).stream()
                        .map(p -> p.getString("in") + " " + p.getString("name")).collect(Collectors.toSet());
        assertEquals(params, new TreeSet<>(documented), where);
        // Une méthode qui renvoie Response ne dit pas son contenu : seules les autres sont comparables
        if (method.getReturnType() != Response.class) {
            checkFields(where + " (reçu)", method.getGenericReturnType(),
                    schema(operation.getJsonObject("responses").getJsonObject("200")));
        }
    }

    private static JsonObject schema(JsonObject holder) {
        return holder.getJsonObject("content").getJsonObject("application/json").getJsonObject("schema");
    }

    /** Compare les champs des records et les valeurs des enums, y compris dans les listes et les records imbriqués. */
    private static void checkFields(String where, Type type, JsonObject schema) {
        JsonObject resolved = schema.containsKey("$ref")
                ? doc.getJsonObject("components").getJsonObject("schemas").getJsonObject(schema.getString("$ref").replaceAll(".*/", ""))
                : schema;
        Class<?> raw = type instanceof ParameterizedType p ? (Class<?>) p.getRawType() : type instanceof Class<?> c ? c : Object.class;
        if (Collection.class.isAssignableFrom(raw)) {
            checkFields(where, ((ParameterizedType) type).getActualTypeArguments()[0], resolved.getJsonObject("items"));
        } else if (raw.isEnum() && resolved.containsKey("enum")) {
            Set<String> known = Arrays.stream(raw.getEnumConstants()).map(e -> ((Enum<?>) e).name()).collect(Collectors.toSet());
            List<String> values = resolved.getJsonArray("enum").getValuesAs(JsonString::getString);
            // Le rôle d'un compte créé par l'administrateur est volontairement limité à deux valeurs
            assertTrue(where.contains("/api/users (envoyé)") ? known.containsAll(values) : known.equals(Set.copyOf(values)), where);
        } else if (raw.isRecord()) {
            JsonObject fields = resolved.getJsonObject("properties");
            assertEquals(Arrays.stream(raw.getRecordComponents()).map(RecordComponent::getName).collect(Collectors.toSet()),
                    fields.keySet(), where + " : " + raw.getSimpleName());
            for (RecordComponent field : raw.getRecordComponents()) {
                if (type instanceof Class<?>) {
                    checkFields(where, field.getGenericType(), fields.getJsonObject(field.getName()));
                }
            }
        }
    }

    private static String verb(Method method) {
        return Arrays.stream(method.getAnnotations()).map(Annotation::annotationType)
                .filter(a -> a.isAnnotationPresent(HttpMethod.class)).findFirst()
                .map(a -> a.getAnnotation(HttpMethod.class).value().toLowerCase()).orElse(null);
    }

    private static String path(Class<?> resource, Method method) {
        jakarta.ws.rs.Path own = method.getAnnotation(jakarta.ws.rs.Path.class);
        String path = "/api" + resource.getAnnotation(jakarta.ws.rs.Path.class).value() + (own == null ? "" : own.value());
        return path.replaceAll("\\{(\\w+):[^}]*}", "{$1}");
    }

    private static List<Class<?>> resources() throws Exception {
        Path root = Path.of(RestApplication.class.getProtectionDomain().getCodeSource().getLocation().toURI());
        try (Stream<Path> files = Files.walk(root)) {
            List<Class<?>> found = new java.util.ArrayList<>();
            for (Path file : files.filter(f -> f.toString().endsWith(".class") && !f.toString().contains("$")).toList()) {
                String name = root.relativize(file).toString().replaceAll("[/\\\\]", ".").replaceAll("\\.class$", "");
                Class<?> type = Class.forName(name, false, OpenApiTest.class.getClassLoader());
                if (type.isAnnotationPresent(jakarta.ws.rs.Path.class)) {
                    found.add(type);
                }
            }
            return found;
        }
    }
}
