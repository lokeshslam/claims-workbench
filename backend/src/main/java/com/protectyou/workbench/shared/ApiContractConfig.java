package com.protectyou.workbench.shared;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.HeaderParameter;
import io.swagger.v3.oas.models.servers.Server;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springdoc.core.utils.SpringDocUtils;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.protectyou.workbench.shared.adjuster.CurrentAdjuster;

/** Shapes the generated OpenAPI contract, committed as contract/openapi.json (ADR 0013). */
@Configuration
class ApiContractConfig {

	static {
		// CurrentAdjuster comes from the X-Adjuster-Id header (documented below), not from the query or body.
		SpringDocUtils.getConfig().addRequestWrapperToIgnore(CurrentAdjuster.class);
	}

	@Bean
	OpenAPI claimsWorkbenchApi() {
		return new OpenAPI()
				.info(new Info()
						.title("Claims Workbench API")
						.version("v1")
						.description("API for the ProtectYou Claims Workbench. "
								+ "Errors are RFC 9457 problem details with a \"code\" property."))
				.servers(List.of(new Server().url("/").description("Same origin as the frontend")));
	}

	/** Documents X-Adjuster-Id on every operation whose handler takes a CurrentAdjuster. */
	@Bean
	OperationCustomizer adjusterHeader() {
		return (operation, handlerMethod) -> {
			boolean actsAsAdjuster = Arrays.stream(handlerMethod.getMethodParameters())
					.anyMatch(parameter -> parameter.getParameterType().equals(CurrentAdjuster.class));
			if (actsAsAdjuster) {
				operation.addParametersItem(new HeaderParameter()
						.name("X-Adjuster-Id")
						.required(true)
						.description("The adjuster making the request (ADR 0008)")
						.schema(new IntegerSchema().format("int64")));
			}
			return operation;
		};
	}

	/**
	 * Records always serialise every field, so every property is required. Fields that may be null carry
	 * {@code @Schema(nullable = true)}. For object fields swagger-core then writes {"type": "null", "$ref": ...},
	 * which no value can satisfy; this rewrites it to the OpenAPI 3.1 form oneOf [$ref, null].
	 */
	@Bean
	OpenApiCustomizer requiredAndNullableFields() {
		return openApi -> {
			if (openApi.getComponents() == null || openApi.getComponents().getSchemas() == null) {
				return;
			}
			openApi.getComponents().getSchemas().values().forEach(ApiContractConfig::requireAllProperties);
		};
	}

	@SuppressWarnings({ "rawtypes", "unchecked" })
	private static void requireAllProperties(Schema schema) {
		Map<String, Schema> properties = schema.getProperties();
		if (properties == null || properties.isEmpty()) {
			return;
		}
		schema.setRequired(new ArrayList<>(properties.keySet()));
		properties.replaceAll((name, property) ->
				isNullableReference(property) ? nullableReference(property.get$ref()) : property);
	}

	private static boolean isNullableReference(Schema<?> property) {
		return property.get$ref() != null && property.getTypes() != null && property.getTypes().contains("null");
	}

	private static Schema<Object> nullableReference(String ref) {
		Schema<Object> reference = new Schema<>();
		reference.set$ref(ref);
		Schema<Object> nothing = new Schema<>();
		nothing.addType("null");
		Schema<Object> either = new Schema<>();
		either.setOneOf(List.of(reference, nothing));
		return either;
	}
}
