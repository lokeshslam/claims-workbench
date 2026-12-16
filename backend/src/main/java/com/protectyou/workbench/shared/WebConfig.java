package com.protectyou.workbench.shared;

import java.util.List;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import com.protectyou.workbench.shared.adjuster.CurrentAdjusterResolver;

@Configuration
class WebConfig implements WebMvcConfigurer {

	private final CurrentAdjusterResolver currentAdjusterResolver;

	WebConfig(CurrentAdjusterResolver currentAdjusterResolver) {
		this.currentAdjusterResolver = currentAdjusterResolver;
	}

	@Override
	public void addArgumentResolvers(List<HandlerMethodArgumentResolver> resolvers) {
		resolvers.add(currentAdjusterResolver);
	}
}
