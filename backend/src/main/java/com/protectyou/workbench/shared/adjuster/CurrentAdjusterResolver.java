package com.protectyou.workbench.shared.adjuster;

import org.springframework.core.MethodParameter;
import org.springframework.stereotype.Component;
import org.springframework.web.bind.support.WebDataBinderFactory;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.method.support.ModelAndViewContainer;

/** Turns the X-Adjuster-Id header into a CurrentAdjuster, or rejects the request with 401 UNKNOWN_ADJUSTER. */
@Component
public class CurrentAdjusterResolver implements HandlerMethodArgumentResolver {

	static final String HEADER = "X-Adjuster-Id";

	private final AdjusterRepository adjusters;

	CurrentAdjusterResolver(AdjusterRepository adjusters) {
		this.adjusters = adjusters;
	}

	@Override
	public boolean supportsParameter(MethodParameter parameter) {
		return parameter.getParameterType().equals(CurrentAdjuster.class);
	}

	@Override
	public CurrentAdjuster resolveArgument(MethodParameter parameter, ModelAndViewContainer mavContainer,
			NativeWebRequest request, WebDataBinderFactory binderFactory) {
		String header = request.getHeader(HEADER);
		if (header == null || header.isBlank()) {
			throw new UnknownAdjusterException("Missing " + HEADER + " header");
		}
		long id;
		try {
			id = Long.parseLong(header.trim());
		}
		catch (NumberFormatException notANumber) {
			throw new UnknownAdjusterException(HEADER + " must be a number");
		}
		return adjusters.findById(id)
				.map(adjuster -> new CurrentAdjuster(adjuster.getId(), adjuster.getName()))
				.orElseThrow(() -> new UnknownAdjusterException("No adjuster with id " + id));
	}
}
