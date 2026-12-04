package com.devforge.ai.prompt;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;

/**
 * Versioned prompt templates loaded from {@code classpath:prompts/<family>/v<N>.<part>.md}.
 *
 * <p>Templates use {@code {{name}}} placeholders without any logic. Rendering fails if a
 * placeholder has no value, so a template/code mismatch surfaces in tests rather than as a
 * silently broken prompt. The family + version is recorded with every AI output.
 */
@Component
public class PromptRegistry {

    private static final Pattern FILE = Pattern.compile(".*/prompts/([a-z0-9-]+)/v(\\d+)\\.([a-z0-9-]+)\\.md$");
    private static final Pattern PLACEHOLDER = Pattern.compile("\\{\\{\\s*([a-zA-Z0-9_]+)\\s*}}");

    private final Map<String, String> templates = new HashMap<>();

    public PromptRegistry() {
        try {
            Resource[] resources = new PathMatchingResourcePatternResolver()
                    .getResources("classpath*:prompts/**/*.md");
            for (Resource resource : resources) {
                Matcher matcher = FILE.matcher(resource.getURL().toString().replace('\\', '/'));
                if (matcher.matches()) {
                    String key = key(matcher.group(1), Integer.parseInt(matcher.group(2)), matcher.group(3));
                    templates.put(key, resource.getContentAsString(StandardCharsets.UTF_8));
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Could not load prompt templates", e);
        }
    }

    public boolean has(String family, int version, String part) {
        return templates.containsKey(key(family, version, part));
    }

    /**
     * @throws IllegalStateException if the template does not exist or a placeholder has no value
     */
    public String render(String family, int version, String part, Map<String, String> variables) {
        String template = templates.get(key(family, version, part));
        if (template == null) {
            throw new IllegalStateException("Missing prompt template " + key(family, version, part));
        }
        Matcher matcher = PLACEHOLDER.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            String name = matcher.group(1);
            String value = variables.get(name);
            if (value == null) {
                throw new IllegalStateException(
                        "Prompt " + key(family, version, part) + " needs a value for {{" + name + "}}");
            }
            matcher.appendReplacement(out, Matcher.quoteReplacement(value));
        }
        matcher.appendTail(out);
        return out.toString().strip();
    }

    private static String key(String family, int version, String part) {
        return family + "/v" + version + "." + part;
    }
}
