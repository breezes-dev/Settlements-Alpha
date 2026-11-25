package dev.breezes.settlements.application.ai.inference;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.harrel.jsonschema.SchemaResolver;
import dev.harrel.jsonschema.Validator;
import dev.harrel.jsonschema.ValidatorFactory;
import dev.harrel.jsonschema.providers.GsonNode;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * What every inference capability's contract test shares: validating a document against the contract's JSON Schemas,
 * and discovering and reading a capability's fixtures from the test classpath, where {@code docs/contracts} is a
 * resource root.
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class InferenceContractTestSupport {

    private static final String CONTRACTS_RESOURCE_DIRECTORY = "inference";
    private static final String SCHEMA_ID_PREFIX = "https://settlements.example/contracts/inference/";
    private static final String METASCHEMA_ID = "https://json-schema.org/draft/2020-12/schema";

    private static final Validator SCHEMAS = new ValidatorFactory()
            .withJsonNodeFactory(new GsonNode.Factory())
            .withSchemaResolver(InferenceContractTestSupport::resolveContractSchema)
            .createValidator();

    /**
     * Validates the JSON text against the contract schema at the given path, relative to the inference contracts
     * folder, such as {@code plan/request.schema.json}.
     */
    public static Validator.Result validateAgainstSchema(String schemaPath, String json) {
        return SCHEMAS.validate(URI.create(SCHEMA_ID_PREFIX + schemaPath), json);
    }

    /**
     * Asserts that every schema at the given paths is itself a valid JSON Schema draft 2020-12 document.
     */
    public static void assertEverySchemaIsAValid2020_12Schema(List<String> schemaPaths) {
        for (String schemaPath : schemaPaths) {
            Validator.Result result = SCHEMAS.validate(URI.create(METASCHEMA_ID), schemaText(schemaPath));
            assertTrue(result.isValid(), () -> schemaPath + " breaks the metaschema: " + result.getErrors());
        }
    }

    /**
     * Gathers, per property name, the string values the schemas at the given paths allow through enum or const,
     * looking through an array property's items.
     */
    public static Map<String, Set<String>> closedValuesBySchemaMemberName(List<String> schemaPaths) {
        Map<String, Set<String>> valuesByMemberName = new HashMap<>();
        for (String schemaPath : schemaPaths) {
            collectClosedValuesByMemberName(JsonParser.parseString(schemaText(schemaPath)), valuesByMemberName);
        }
        return valuesByMemberName;
    }

    /**
     * Gathers, per member name, every string that a fixture under one of the given directories holds in that member,
     * directly or as an element of an array.
     */
    public static Map<String, Set<String>> stringsByMemberName(String capabilityFolder, List<String> fixtureDirectories) {
        Map<String, Set<String>> stringsByMemberName = new HashMap<>();
        for (String fixturePath : discoverFixturePaths(capabilityFolder)) {
            if (fixtureDirectories.stream().anyMatch(fixturePath::startsWith)) {
                collectStringsByMemberName(JsonParser.parseString(readFixture(capabilityFolder, fixturePath)), stringsByMemberName);
            }
        }
        return stringsByMemberName;
    }

    /**
     * Returns the path, relative to the capability's fixtures folder, of every file in it. Fails when the folder holds
     * a file that is not a JSON fixture.
     */
    public static Set<String> discoverFixturePaths(String capabilityFolder) {
        Path corpusRoot = corpusRoot(capabilityFolder);
        try (Stream<Path> files = Files.walk(corpusRoot)) {
            Set<String> fixturePaths = new TreeSet<>();
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                String relativePath = corpusRoot.relativize(file).toString().replace('\\', '/');
                if (!relativePath.endsWith(".json")) {
                    fail("The corpus holds a file that is not a JSON fixture: " + relativePath);
                }
                fixturePaths.add(relativePath);
            }
            return fixturePaths;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static String readFixture(String capabilityFolder, String fixturePath) {
        try {
            return Files.readString(corpusRoot(capabilityFolder).resolve(fixturePath), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static Set<String> constantNames(Class<? extends Enum<?>> enumType) {
        return Arrays.stream(enumType.getEnumConstants()).map(Enum::name).collect(Collectors.toSet());
    }

    /**
     * Returns the text of the contract schema at the given path, relative to the inference contracts folder.
     */
    private static String schemaText(String schemaPath) {
        String resource = CONTRACTS_RESOURCE_DIRECTORY + "/" + schemaPath;
        try (InputStream stream = InferenceContractTestSupport.class.getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(stream, "The schema " + resource + " is not on the test classpath");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /**
     * Resolves a contract schema's id to its text on the test classpath, and leaves every other id, such as a
     * metaschema's, to the validator's bundled schemas.
     */
    private static SchemaResolver.Result resolveContractSchema(String schemaId) {
        if (!schemaId.startsWith(SCHEMA_ID_PREFIX)) {
            return SchemaResolver.Result.empty();
        }
        // A reference into another schema reaches the resolver with its fragment, which names no file
        String schemaPath = schemaId.substring(SCHEMA_ID_PREFIX.length()).split("#", 2)[0];
        return SchemaResolver.Result.fromString(schemaText(schemaPath));
    }

    private static void collectClosedValuesByMemberName(JsonElement schemaNode, Map<String, Set<String>> valuesByMemberName) {
        if (schemaNode.isJsonArray()) {
            schemaNode.getAsJsonArray().forEach(element -> collectClosedValuesByMemberName(element, valuesByMemberName));
            return;
        }
        if (!schemaNode.isJsonObject()) {
            return;
        }
        JsonObject schemaObject = schemaNode.getAsJsonObject();
        JsonElement properties = schemaObject.get("properties");
        if (properties != null && properties.isJsonObject()) {
            properties.getAsJsonObject().entrySet().forEach(property -> {
                JsonObject propertySchema = property.getValue().getAsJsonObject();
                JsonElement items = propertySchema.get("items");
                JsonObject valueSchema = items != null && items.isJsonObject() ? items.getAsJsonObject() : propertySchema;
                Set<String> values = valuesByMemberName.computeIfAbsent(property.getKey(), key -> new HashSet<>());
                JsonElement enumValues = valueSchema.get("enum");
                if (enumValues != null) {
                    for (JsonElement value : enumValues.getAsJsonArray()) {
                        if (value.isJsonPrimitive()) {
                            values.add(value.getAsString());
                        }
                    }
                }
                JsonElement constant = valueSchema.get("const");
                if (constant != null && constant.isJsonPrimitive() && constant.getAsJsonPrimitive().isString()) {
                    values.add(constant.getAsString());
                }
            });
        }
        schemaObject.entrySet().forEach(member -> collectClosedValuesByMemberName(member.getValue(), valuesByMemberName));
    }

    private static void collectStringsByMemberName(JsonElement element, Map<String, Set<String>> stringsByMemberName) {
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(item -> collectStringsByMemberName(item, stringsByMemberName));
        } else if (element.isJsonObject()) {
            element.getAsJsonObject().entrySet().forEach(member -> {
                Set<String> strings = stringsByMemberName.computeIfAbsent(member.getKey(), name -> new HashSet<>());
                JsonElement value = member.getValue();
                if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()) {
                    strings.add(value.getAsString());
                } else if (value.isJsonArray()) {
                    value.getAsJsonArray().forEach(item -> {
                        if (item.isJsonPrimitive() && item.getAsJsonPrimitive().isString()) {
                            strings.add(item.getAsString());
                        }
                    });
                }
                collectStringsByMemberName(value, stringsByMemberName);
            });
        }
    }

    private static Path corpusRoot(String capabilityFolder) {
        String resource = CONTRACTS_RESOURCE_DIRECTORY + "/" + capabilityFolder + "/fixtures";
        URL directory = InferenceContractTestSupport.class.getClassLoader().getResource(resource);
        assertNotNull(directory, "The corpus directory " + resource + " is not on the test classpath");
        try {
            return Path.of(directory.toURI());
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

}
