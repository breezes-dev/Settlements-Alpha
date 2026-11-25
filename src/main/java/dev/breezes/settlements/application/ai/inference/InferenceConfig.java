package dev.breezes.settlements.application.ai.inference;

import dev.breezes.settlements.infrastructure.config.annotations.BehaviorConfig;
import dev.breezes.settlements.infrastructure.config.annotations.ConfigurationType;
import dev.breezes.settlements.infrastructure.config.annotations.booleans.BooleanConfig;
import dev.breezes.settlements.infrastructure.config.annotations.strings.StringConfig;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

/**
 * Configuration shared by every SIS capability.
 * <p>
 * {@code enabled} is the master switch. Each capability also has its own switch in its own section, and a capability
 * is active only when both are on and an endpoint is set; see {@link InferenceGate}.
 */
@BehaviorConfig(name = "inference", type = ConfigurationType.INFERENCE)
public record InferenceConfig(
        @BooleanConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "enabled",
                description = "Master switch for the Settlements Inference Service (SIS). Nothing is sent to SIS unless "
                        + "this is on, an endpoint_base_url is set, and at least one capability section also has enabled on",
                defaultValue = false)
        boolean enabled,

        @StringConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "endpoint_base_url",
                description = "Base URL of SIS, e.g. http://127.0.0.1:12345",
                defaultValue = "")
        String endpointBaseUrl,

        @StringConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "api_key",
                description = "Pre-shared bearer token for SIS. Empty disables authentication",
                defaultValue = "")
        String apiKey,

        @StringConfig(
                type = ConfigurationType.INFERENCE,
                identifier = "locale",
                description = "Server locale for the text SIS generates",
                defaultValue = "en_us")
        String locale
) {

    private static final Pattern ACCEPTED_LOCALE_SHAPE = Pattern.compile("[a-z][a-z0-9_]{0,15}");

    /**
     * Whether the locale has the shape SIS accepts: 1 to 16 lowercase ASCII letters, digits, or underscores, starting
     * with a letter. SIS refuses every request whose locale does not.
     */
    public boolean hasAcceptedLocaleShape() {
        return ACCEPTED_LOCALE_SHAPE.matcher(this.locale).matches();
    }

    public boolean hasEndpoint() {
        return StringUtils.isNotBlank(this.endpointBaseUrl);
    }

    public boolean hasApiKey() {
        return StringUtils.isNotBlank(this.apiKey);
    }

    public String normalizedBaseUrl() {
        return this.endpointBaseUrl.stripTrailing().replaceAll("/+$", "");
    }

}
